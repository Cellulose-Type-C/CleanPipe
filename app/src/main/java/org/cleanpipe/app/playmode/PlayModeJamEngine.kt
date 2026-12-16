package org.cleanpipe.app.playmode

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.cert.CertPathValidatorException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException
import javax.net.ssl.SSLHandshakeException
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.cleanpipe.app.BuildConfig
import org.cleanpipe.app.core.playback.Media3Playback
import org.cleanpipe.videopage.VideoPagePlayback
import org.cleanpipe.videopage.VideoRequest
import org.json.JSONArray
import org.json.JSONObject

/**
 * Real-time server-authoritative Live Jam sync engine for CleanPipe Play Mode.
 *
 * Connects over WebSockets to a CleanPipe Live Jam server (`jam-server/`), verifies protocol
 * version compatibility, computes server clock offset & RTT via `ping`/`pong`, applies smooth
 * two-tier drift correction (speed nudge for 100-400 ms, hard-seek for >400 ms), tracks queue
 * provenance, supports host kick/reorder and optional room passwords, and handles fast-fail
 * diagnostics plus transparent countdown reconnection.
 */
object PlayModeJamEngine {
    enum class Status { IDLE, CONNECTING, CONNECTED, RECONNECTING }

    enum class HealthStatus { IDLE, CHECKING, REACHABLE, FAILED }

    data class HealthCheck(
        val status: HealthStatus = HealthStatus.IDLE,
        val message: String? = null,
        val latencyMs: Long = -1L,
        val normalizedUrl: String? = null,
        val extractedRoomCode: String? = null
    )

    data class Participant(
        val id: String,
        val name: String,
        val isHost: Boolean,
        val isSelf: Boolean
    )

    data class State(
        val status: Status = Status.IDLE,
        val roomCode: String = "",
        val serverUrl: String = "",
        val serverHost: String = "",
        val defaultServerUrl: String = "",
        val displayName: String = "",
        val lastRoomCode: String = "",
        val isHost: Boolean = false,
        val guestsCanControl: Boolean = false,
        val passwordProtected: Boolean = false,
        val participants: List<Participant> = emptyList(),
        val inviteLink: String = "",
        val errorMessage: String? = null,
        val errorCode: String? = null,
        val reconnectCountdownSec: Int = 0,
        val reconnectAttempt: Int = 0,
        val maxReconnectAttempts: Int = MAX_RECONNECT_ATTEMPTS,
        val syncRttMs: Long = -1L,
        val syncOffsetMs: Long = 0L,
        val lastSyncAtMs: Long = 0L,
        val serverVersion: String = "",
        val protocolVersion: Int = PROTOCOL_VERSION,
        val healthCheck: HealthCheck = HealthCheck(),
        val trackAddedBy: Map<String, String> = emptyMap(),
        val eventToast: Pair<Long, String>? = null
    ) {
        val active: Boolean get() = status == Status.CONNECTED || status == Status.RECONNECTING
        val connecting: Boolean get() = status == Status.CONNECTING
        val reconnecting: Boolean get() = status == Status.RECONNECTING
    }

    private const val TAG = "PlayModeJamEngine"
    const val PROTOCOL_VERSION = 2

    private const val PREFS_NAME = "play_mode_jam_prefs"
    private const val KEY_SERVER_URL = "server_url"
    private const val KEY_DISPLAY_NAME = "display_name"
    private const val KEY_LAST_ROOM_CODE = "last_room_code"

    // Two-tier drift policy: invisible speed nudge 100..400ms, hard-seek >400ms
    private const val DRIFT_SOFT_MIN_MS = 100L
    private const val DRIFT_HARD_SEEK_MS = 400L
    private const val DRIFT_NUDGE_FACTOR = 0.02f
    private const val DRIFT_NUDGE_DURATION_MS = 1_000L

    private const val HANDSHAKE_TIMEOUT_MS = 15_000L
    private const val APPLY_GUARD_MS = 1_200L
    private const val PUSH_DEBOUNCE_MS = 160L
    private const val PING_INTERVAL_MS = 20_000L
    const val MAX_RECONNECT_ATTEMPTS = 5

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private val wsClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .pingInterval(20, TimeUnit.SECONDS)
            .build()
    }

    private val healthClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .callTimeout(10, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .build()
    }

    private var appContext: Context? = null
    private var prefsLoaded = false
    private var observerStarted = false

    private var socket: WebSocket? = null
    private var socketGeneration = 0
    private var clientId: String? = null
    private var hostToken: String? = null
    private var pendingCreate = false
    private var pendingRoomCode: String? = null
    private var pendingGuestsCanControl = false
    private var pendingPassword: String = ""
    private var activeWsHost: String = ""
    private var intentionalDisconnect = false

    private var clockOffsetMs = 0L
    private var lastAppliedVersion = 0
    private var applyingRemoteUntilMs = 0L
    private var lastPushedSignature = ""
    private var reconnectAttempts = 0
    private var basePlaybackSpeed = 1f
    private var toastSequence = 0L

    private var pushJob: Job? = null
    private var pingJob: Job? = null
    private var reconnectJob: Job? = null
    private var handshakeTimeoutJob: Job? = null
    private var healthCheckJob: Job? = null
    private var driftNudgeJob: Job? = null
    private var observedPlayer: Player? = null

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            scheduleOutboundSync()
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int
        ) {
            if (reason == Player.DISCONTINUITY_REASON_SEEK ||
                reason == Player.DISCONTINUITY_REASON_SEEK_ADJUSTMENT
            ) {
                scheduleOutboundSync()
            }
        }

        override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
            // Ignore our own temporary ±2% drift-nudge speed tweaks
            if (SystemClock.elapsedRealtime() < applyingRemoteUntilMs) return
            basePlaybackSpeed = playbackParameters.speed
            scheduleOutboundSync()
        }
    }

    /** Loads saved server URL, last room code & display name defaults and attaches playback observers. */
    fun initialize(context: Context) {
        val app = context.applicationContext
        appContext = app
        if (!prefsLoaded) {
            prefsLoaded = true
            val prefs = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val defaultServer = BuildConfig.JAM_SERVER_URL.trim()
            val savedServer = prefs.getString(KEY_SERVER_URL, null)
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: defaultServer
            val savedName = prefs.getString(KEY_DISPLAY_NAME, null)
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: defaultDisplayName()
            val savedRoom = prefs.getString(KEY_LAST_ROOM_CODE, null)
                ?.trim()
                ?.uppercase()
                ?.takeIf { JamUrlParser.ROOM_CODE_REGEX.matches(it) }
                .orEmpty()
            _state.value = _state.value.copy(
                serverUrl = savedServer,
                serverHost = if (savedServer.isNotBlank()) JamUrlParser.extractDisplayHost(savedServer) else "",
                defaultServerUrl = defaultServer,
                displayName = savedName,
                lastRoomCode = savedRoom
            )
        }
        ensureObserving()
    }

    /** Starts a new Live Jam room hosted from the current Play Mode session. */
    fun startJam(
        context: Context,
        serverUrlInput: String,
        displayNameInput: String,
        guestsCanControl: Boolean,
        password: String = ""
    ) {
        initialize(context)
        val endpoints = resolveEndpointsOrSetError(serverUrlInput) ?: return
        val cleanName = sanitizeDisplayName(displayNameInput, fallback = defaultDisplayName())
        savePreferences(endpoints.httpBase, cleanName)

        pendingCreate = true
        pendingRoomCode = null
        pendingGuestsCanControl = guestsCanControl
        pendingPassword = password.trim().take(64)
        hostToken = null
        clientId = null
        lastAppliedVersion = 0
        reconnectAttempts = 0
        intentionalDisconnect = false
        activeWsHost = endpoints.displayHost

        // Stamp local tracks with host display name as initial provenance
        val initialProvenance = VideoPagePlayback.snapshot.value.items.associate { it.url to cleanName }

        _state.value = _state.value.copy(
            status = Status.CONNECTING,
            roomCode = "",
            serverUrl = endpoints.httpBase,
            serverHost = endpoints.displayHost,
            displayName = cleanName,
            isHost = true,
            guestsCanControl = guestsCanControl,
            passwordProtected = pendingPassword.isNotEmpty(),
            participants = emptyList(),
            inviteLink = "",
            errorMessage = null,
            errorCode = null,
            reconnectCountdownSec = 0,
            reconnectAttempt = 0,
            trackAddedBy = initialProvenance
        )
        openSocket(endpoints.wsUrl, endpoints.displayHost)
    }

    /** Joins an existing Live Jam room by code or pasted invite link (or link pasted into server field). */
    fun joinJam(
        context: Context,
        serverUrlInput: String,
        roomCodeOrLink: String,
        displayNameInput: String,
        password: String = ""
    ) {
        initialize(context)
        val parsedInvite = JamUrlParser.parseInviteInput(roomCodeOrLink)
        val rawServerEndpoints = JamUrlParser.normalizeServerEndpoints(
            serverUrlInput,
            allowCleartext = BuildConfig.DEBUG
        )
        val serverExtractedCode = (rawServerEndpoints as? JamUrlParser.NormalizeResult.Success)
            ?.endpoints
            ?.extractedRoomCode

        val effectiveCode = parsedInvite?.roomCode
            ?: serverExtractedCode
            ?: roomCodeOrLink.trim().uppercase()

        if (!JamUrlParser.ROOM_CODE_REGEX.matches(effectiveCode)) {
            _state.value = _state.value.copy(
                errorMessage = "Enter a valid Live Jam room code (4–10 letters/numbers) or invite link",
                errorCode = "invalid_code"
            )
            return
        }

        val effectiveServer = parsedInvite?.serverUrl?.takeIf { it.isNotBlank() } ?: serverUrlInput
        val endpoints = resolveEndpointsOrSetError(effectiveServer) ?: return
        val cleanName = sanitizeDisplayName(displayNameInput, fallback = defaultDisplayName())
        savePreferences(endpoints.httpBase, cleanName, lastRoomCode = effectiveCode)

        // Guests follow the Jam room's queue rather than local Radio auto-refill.
        PlayModeRadioEngine.stop()

        pendingCreate = false
        pendingRoomCode = effectiveCode
        pendingPassword = password.trim().take(64)
        hostToken = null
        clientId = null
        lastAppliedVersion = 0
        reconnectAttempts = 0
        intentionalDisconnect = false
        activeWsHost = endpoints.displayHost

        _state.value = _state.value.copy(
            status = Status.CONNECTING,
            roomCode = effectiveCode,
            serverUrl = endpoints.httpBase,
            serverHost = endpoints.displayHost,
            displayName = cleanName,
            lastRoomCode = effectiveCode,
            isHost = false,
            participants = emptyList(),
            inviteLink = buildInviteLink(endpoints.httpBase, effectiveCode),
            errorMessage = null,
            errorCode = null,
            reconnectCountdownSec = 0,
            reconnectAttempt = 0
        )
        openSocket(endpoints.wsUrl, endpoints.displayHost)
    }

    /** Cancels an in-flight connection attempt and returns cleanly to IDLE without wiping user inputs. */
    fun cancelConnect() {
        val current = _state.value
        if (current.status != Status.CONNECTING && current.status != Status.RECONNECTING) return
        intentionalDisconnect = true
        closeSocketAndReset(error = null, errorCode = null)
    }

    /** Immediately retries reconnection instead of waiting for the backoff timer. */
    fun retryReconnectNow() {
        val current = _state.value
        val code = pendingRoomCode?.takeIf { it.isNotBlank() }
            ?: current.roomCode.takeIf { it.isNotBlank() }
            ?: current.lastRoomCode.takeIf { it.isNotBlank() }
            ?: return
        val endpoints = resolveEndpointsOrSetError(current.serverUrl) ?: return
        reconnectJob?.cancel()
        intentionalDisconnect = false
        pendingCreate = false
        pendingRoomCode = code
        reconnectAttempts = 0
        activeWsHost = endpoints.displayHost
        _state.value = current.copy(
            status = Status.CONNECTING,
            roomCode = code,
            serverUrl = endpoints.httpBase,
            serverHost = endpoints.displayHost,
            reconnectCountdownSec = 0,
            reconnectAttempt = 0,
            errorMessage = null,
            errorCode = null
        )
        openSocket(endpoints.wsUrl, endpoints.displayHost)
    }

    /** Tests reachability of a Jam server's `/healthz` endpoint and surfaces a clear status. */
    fun testServerConnection(serverUrlInput: String) {
        healthCheckJob?.cancel()
        val trimmed = serverUrlInput.trim()
        if (trimmed.isEmpty()) {
            _state.value = _state.value.copy(healthCheck = HealthCheck())
            return
        }
        when (val normalized = JamUrlParser.normalizeServerEndpoints(trimmed, allowCleartext = BuildConfig.DEBUG)) {
            is JamUrlParser.NormalizeResult.CleartextNotAllowed -> {
                _state.value = _state.value.copy(
                    healthCheck = HealthCheck(
                        status = HealthStatus.FAILED,
                        message = "Plain http:// isn't allowed in release builds — use https://${normalized.host}"
                    )
                )
                return
            }

            is JamUrlParser.NormalizeResult.Invalid -> {
                _state.value = _state.value.copy(
                    healthCheck = HealthCheck(
                        status = HealthStatus.FAILED,
                        message = normalized.reason
                    )
                )
                return
            }

            is JamUrlParser.NormalizeResult.Success -> {
                val ep = normalized.endpoints
                _state.value = _state.value.copy(
                    healthCheck = HealthCheck(
                        status = HealthStatus.CHECKING,
                        message = "Testing ${ep.displayHost}…",
                        normalizedUrl = ep.httpBase,
                        extractedRoomCode = ep.extractedRoomCode
                    )
                )
                healthCheckJob = scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        val started = SystemClock.elapsedRealtime()
                        try {
                            val req = Request.Builder().url(ep.healthUrl).get().build()
                            healthClient.newCall(req).execute().use { resp ->
                                val elapsed = (SystemClock.elapsedRealtime() - started).coerceAtLeast(1L)
                                val bodyText = resp.body?.string().orEmpty()
                                if (!resp.isSuccessful) {
                                    val hint = if (resp.code == 404) {
                                        "${ep.displayHost} returned 404 — check the URL and path"
                                    } else {
                                        "${ep.displayHost} returned HTTP ${resp.code}"
                                    }
                                    HealthCheck(
                                        status = HealthStatus.FAILED,
                                        message = hint,
                                        normalizedUrl = ep.httpBase,
                                        extractedRoomCode = ep.extractedRoomCode
                                    )
                                } else {
                                    val json = runCatching { JSONObject(bodyText) }.getOrNull()
                                    if (json?.optBoolean("ok", false) == true) {
                                        val serverProto = json.optInt("protocolVersion", PROTOCOL_VERSION)
                                        if (serverProto != PROTOCOL_VERSION && json.has("protocolVersion")) {
                                            HealthCheck(
                                                status = HealthStatus.FAILED,
                                                message = "Protocol mismatch on ${ep.displayHost} (server v$serverProto) — update CleanPipe or the Jam server",
                                                latencyMs = elapsed,
                                                normalizedUrl = ep.httpBase,
                                                extractedRoomCode = ep.extractedRoomCode
                                            )
                                        } else {
                                            val roomsCount = json.optInt("rooms", 0)
                                            val suffix = if (roomsCount > 0) " · $roomsCount active" else ""
                                            HealthCheck(
                                                status = HealthStatus.REACHABLE,
                                                message = "Reachable ($elapsed ms$suffix)",
                                                latencyMs = elapsed,
                                                normalizedUrl = ep.httpBase,
                                                extractedRoomCode = ep.extractedRoomCode
                                            )
                                        }
                                    } else {
                                        HealthCheck(
                                            status = HealthStatus.FAILED,
                                            message = "${ep.displayHost} responded, but it isn't a CleanPipe Jam server",
                                            normalizedUrl = ep.httpBase,
                                            extractedRoomCode = ep.extractedRoomCode
                                        )
                                    }
                                }
                            }
                        } catch (t: Throwable) {
                            HealthCheck(
                                status = HealthStatus.FAILED,
                                message = classifyFailure(t, null, ep.displayHost),
                                normalizedUrl = ep.httpBase,
                                extractedRoomCode = ep.extractedRoomCode
                            )
                        }
                    }
                    _state.value = _state.value.copy(healthCheck = result)
                }
            }
        }
    }

    fun clearHealthCheck() {
        healthCheckJob?.cancel()
        if (_state.value.healthCheck.status != HealthStatus.IDLE) {
            _state.value = _state.value.copy(healthCheck = HealthCheck())
        }
    }

    /** Host-only toggle for allowing guests to control playback & queue. */
    fun setGuestsCanControl(allowed: Boolean) {
        val current = _state.value
        if (!current.active || !current.isHost) return
        _state.value = current.copy(guestsCanControl = allowed)
        sendJson(
            JSONObject()
                .put("type", "set_permissions")
                .put("guestsCanControl", allowed)
        )
    }

    /** Host-only: removes a guest participant from the Live Jam room. */
    fun kickParticipant(participantId: String) {
        val current = _state.value
        if (!current.active || !current.isHost) return
        if (participantId.isBlank() || participantId == clientId) return
        sendJson(
            JSONObject()
                .put("type", "kick")
                .put("targetId", participantId)
        )
    }

    /** Host (or permitted guest): reorders a track in the synchronized queue. */
    fun reorderQueueItem(fromIndex: Int, toIndex: Int) {
        val current = _state.value
        if (!current.active) return
        if (!current.isHost && !current.guestsCanControl) return
        if (fromIndex == toIndex) return
        Media3Playback.moveQueueItem(fromIndex, toIndex)
        sendJson(
            JSONObject()
                .put("type", "reorder_queue")
                .put("fromIndex", fromIndex)
                .put("toIndex", toIndex)
        )
    }

    /** Leaves the current Jam room cleanly (for guests or host stepping away). */
    fun leaveJam() {
        val current = _state.value
        if (current.status == Status.IDLE) return
        intentionalDisconnect = true
        sendJson(JSONObject().put("type", "leave"))
        closeSocketAndReset(error = null, errorCode = null)
    }

    /** Ends the Jam room for all connected listeners (host action). */
    fun endJam() {
        val current = _state.value
        if (current.status == Status.IDLE) return
        intentionalDisconnect = true
        sendJson(JSONObject().put("type", if (current.isHost) "end" else "leave"))
        closeSocketAndReset(error = null, errorCode = null)
    }

    fun clearError() {
        if (_state.value.errorMessage != null || _state.value.errorCode != null) {
            _state.value = _state.value.copy(errorMessage = null, errorCode = null)
        }
    }

    /** Parses a raw room code, `cleanpipe://jam?...` URI, or `https://.../join/CODE` invite link. */
    fun parseInviteInput(raw: String): JamUrlParser.ParsedInvite? = JamUrlParser.parseInviteInput(raw)

    private fun resolveEndpointsOrSetError(rawInput: String): JamUrlParser.ServerEndpoints? {
        return when (
            val result = JamUrlParser.normalizeServerEndpoints(
                rawInput,
                allowCleartext = BuildConfig.DEBUG
            )
        ) {
            is JamUrlParser.NormalizeResult.Success -> result.endpoints

            is JamUrlParser.NormalizeResult.CleartextNotAllowed -> {
                _state.value = _state.value.copy(
                    errorMessage = "Plain http:// servers aren't allowed in release builds — use https://${result.host} instead",
                    errorCode = "cleartext_blocked"
                )
                null
            }

            is JamUrlParser.NormalizeResult.Invalid -> {
                _state.value = _state.value.copy(
                    errorMessage = result.reason,
                    errorCode = "invalid_url"
                )
                null
            }
        }
    }

    private fun ensureObserving() {
        if (observerStarted) return
        observerStarted = true
        scope.launch {
            VideoPagePlayback.snapshot.collect {
                if (canBroadcastLocalChanges()) {
                    scheduleOutboundSync()
                }
            }
        }
        scope.launch {
            VideoPagePlayback.player.collect { player ->
                if (observedPlayer !== player) {
                    observedPlayer?.removeListener(playerListener)
                    observedPlayer = player
                    player?.addListener(playerListener)
                }
            }
        }
    }

    private fun openSocket(wsUrl: String, displayHost: String) {
        reconnectJob?.cancel()
        pingJob?.cancel()
        handshakeTimeoutJob?.cancel()
        socket?.close(1000, "reconnecting")
        socket = null

        val gen = ++socketGeneration
        activeWsHost = displayHost

        // Per-attempt 15s handshake timeout so half-open sockets never sit in CONNECTING forever.
        handshakeTimeoutJob = scope.launch {
            delay(HANDSHAKE_TIMEOUT_MS)
            if (gen == socketGeneration && _state.value.status == Status.CONNECTING) {
                Log.w(TAG, "Live Jam handshake timed out for $displayHost")
                socket?.cancel()
                socket = null
                handleSocketDropped(
                    message = "Server $displayHost didn't respond within 15 seconds — check the URL and that the server is running",
                    errorCode = "timeout"
                )
            }
        }

        val request = Request.Builder().url(wsUrl).build()
        socket = wsClient.newWebSocket(
            request,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    scope.launch {
                        if (gen != socketGeneration) return@launch
                        reconnectAttempts = 0
                        sendPing()
                        startPingLoop(gen)

                        val current = _state.value
                        if (pendingCreate) {
                            val payload = JSONObject()
                                .put("type", "create")
                                .put("protocolVersion", PROTOCOL_VERSION)
                                .put("displayName", current.displayName)
                                .put("guestsCanControl", pendingGuestsCanControl)
                                .put("state", captureLocalStateJson())
                            if (pendingPassword.isNotEmpty()) {
                                payload.put("password", pendingPassword)
                            }
                            webSocket.send(payload.toString())
                        } else {
                            val code = pendingRoomCode ?: current.roomCode
                            val payload = JSONObject()
                                .put("type", "join")
                                .put("protocolVersion", PROTOCOL_VERSION)
                                .put("roomCode", code)
                                .put("displayName", current.displayName)
                            if (pendingPassword.isNotEmpty()) {
                                payload.put("password", pendingPassword)
                            }
                            hostToken?.let { payload.put("hostToken", it) }
                            webSocket.send(payload.toString())
                        }
                    }
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    scope.launch {
                        if (gen != socketGeneration) return@launch
                        handleServerMessage(text)
                    }
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    scope.launch {
                        if (gen != socketGeneration) return@launch
                        handshakeTimeoutJob?.cancel()
                        Log.w(TAG, "Live Jam socket failure on $displayHost: ${t.message}")
                        handleSocketDropped(
                            message = classifyFailure(t, response, displayHost),
                            errorCode = if (response != null) "http_${response.code}" else "network_error"
                        )
                    }
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    scope.launch {
                        if (gen != socketGeneration) return@launch
                        handshakeTimeoutJob?.cancel()
                        if (!intentionalDisconnect) {
                            val msg = if (code == 1012 || reason == "server_restarting") {
                                "Jam server $displayHost is restarting — reconnecting…"
                            } else {
                                reason.takeIf { it.isNotBlank() }
                                    ?: "Disconnected from $displayHost"
                            }
                            handleSocketDropped(msg, errorCode = if (code == 1012) "server_restarting" else "closed")
                        }
                    }
                }
            }
        )
    }

    private fun handleServerMessage(raw: String) {
        val msg = runCatching { JSONObject(raw) }.getOrNull() ?: return
        when (msg.optString("type")) {
            "pong" -> {
                val clientTime = msg.optLong("clientTime", 0L)
                val serverTime = msg.optLong("serverTime", 0L)
                if (clientTime > 0L && serverTime > 0L) {
                    val now = System.currentTimeMillis()
                    val rtt = (now - clientTime).coerceAtLeast(0L)
                    val rttHalf = rtt / 2L
                    clockOffsetMs = (serverTime + rttHalf) - now
                    _state.value = _state.value.copy(
                        syncRttMs = rtt,
                        syncOffsetMs = clockOffsetMs,
                        lastSyncAtMs = now
                    )
                }
            }

            "joined" -> {
                handshakeTimeoutJob?.cancel()
                val serverProto = msg.optInt("protocolVersion", PROTOCOL_VERSION)
                if (msg.has("protocolVersion") && serverProto != PROTOCOL_VERSION) {
                    intentionalDisconnect = true
                    closeSocketAndReset(
                        error = "Protocol mismatch (server v$serverProto) — update CleanPipe or the Jam server",
                        errorCode = "protocol_mismatch"
                    )
                    return
                }

                val myId = msg.optString("clientId")
                val amHost = msg.optBoolean("isHost", false)
                val token = msg.optString("hostToken", "").takeIf { it.isNotBlank() }
                val serverVer = msg.optString("serverVersion", "")
                val room = msg.optJSONObject("room") ?: return
                val code = room.optString("code").uppercase()
                val guestsAllowed = room.optBoolean("guestsCanControl", false)
                val passwordProtected = room.optBoolean("passwordProtected", false)
                val serverInviteUrl = room.optString("inviteUrl", "").takeIf { it.isNotBlank() }
                val participants = parseParticipants(room.optJSONArray("participants"), myId)
                val roomState = room.optJSONObject("state")

                clientId = myId
                if (token != null) hostToken = token
                pendingCreate = false
                pendingRoomCode = code

                val current = _state.value
                savePreferences(current.serverUrl, current.displayName, lastRoomCode = code)

                val provenance = extractProvenance(roomState, current.trackAddedBy)
                _state.value = current.copy(
                    status = Status.CONNECTED,
                    roomCode = code,
                    lastRoomCode = code,
                    isHost = amHost,
                    guestsCanControl = guestsAllowed,
                    passwordProtected = passwordProtected,
                    participants = participants,
                    inviteLink = serverInviteUrl ?: buildInviteLink(current.serverUrl, code),
                    errorMessage = null,
                    errorCode = null,
                    reconnectCountdownSec = 0,
                    reconnectAttempt = 0,
                    serverVersion = serverVer,
                    protocolVersion = serverProto,
                    trackAddedBy = provenance
                )

                // Trigger a second quick ping to stabilize RTT/clock badge quickly
                scope.launch {
                    delay(1_500L)
                    if (_state.value.status == Status.CONNECTED) sendPing()
                }

                // Sync guest playback immediately to the authoritative room state.
                if (!amHost && roomState != null) {
                    applyRemoteState(roomState, forceSync = true)
                }
            }

            "presence" -> {
                val list = parseParticipants(msg.optJSONArray("participants"), clientId)
                val amHost = list.firstOrNull { it.isSelf }?.isHost ?: _state.value.isHost
                val event = msg.optString("event", "")
                val actorName = msg.optString("actorName", "").trim()
                val toast = when {
                    event == "joined" && actorName.isNotEmpty() -> "$actorName joined the Jam"
                    event == "left" && actorName.isNotEmpty() -> "$actorName left the Jam"
                    event == "kicked" && actorName.isNotEmpty() -> "$actorName was removed"
                    event == "host_promoted" && actorName.isNotEmpty() -> "$actorName is now hosting"
                    else -> null
                }
                _state.value = _state.value.copy(
                    participants = list,
                    isHost = amHost,
                    eventToast = toast?.let { (++toastSequence) to it } ?: _state.value.eventToast
                )
            }

            "host_promoted" -> {
                val token = msg.optString("hostToken", "").takeIf { it.isNotBlank() }
                if (token != null) hostToken = token
                _state.value = _state.value.copy(
                    isHost = true,
                    eventToast = (++toastSequence) to "You are now hosting this Jam"
                )
            }

            "settings" -> {
                val allowed = msg.optBoolean("guestsCanControl", false)
                _state.value = _state.value.copy(guestsCanControl = allowed)
            }

            "state" -> {
                val remoteState = msg.optJSONObject("state") ?: return
                val provenance = extractProvenance(remoteState, _state.value.trackAddedBy)
                if (provenance != _state.value.trackAddedBy) {
                    _state.value = _state.value.copy(trackAddedBy = provenance)
                }
                applyRemoteState(remoteState, forceSync = false)
            }

            "server_restarting" -> {
                val message = msg.optString("message").ifBlank {
                    "Jam server is restarting — reconnecting shortly"
                }
                _state.value = _state.value.copy(
                    eventToast = (++toastSequence) to message
                )
            }

            "kicked" -> {
                intentionalDisconnect = true
                val message = msg.optString("message").ifBlank {
                    "The host removed you from this Live Jam"
                }
                closeSocketAndReset(error = message, errorCode = "kicked")
            }

            "room_ended" -> {
                intentionalDisconnect = true
                closeSocketAndReset(error = "The host ended the Live Jam", errorCode = "room_ended")
            }

            "error" -> {
                handshakeTimeoutJob?.cancel()
                val code = msg.optString("code")
                val message = msg.optString("message").ifBlank { "Live Jam error" }
                val terminalCodes = setOf(
                    "room_not_found",
                    "room_full",
                    "invalid_code",
                    "server_full",
                    "password_required",
                    "wrong_password",
                    "protocol_mismatch",
                    "rate_limited"
                )
                if (code in terminalCodes) {
                    intentionalDisconnect = true
                    closeSocketAndReset(error = message, errorCode = code)
                } else {
                    _state.value = _state.value.copy(
                        errorMessage = message,
                        errorCode = code.ifBlank { null }
                    )
                }
            }
        }
    }

    private fun handleSocketDropped(message: String, errorCode: String? = null) {
        pingJob?.cancel()
        handshakeTimeoutJob?.cancel()
        driftNudgeJob?.cancel()

        val current = _state.value
        val wasEstablished = current.status == Status.CONNECTED || current.status == Status.RECONNECTING
        val canReconnect = !intentionalDisconnect &&
            wasEstablished &&
            current.roomCode.isNotBlank() &&
            !pendingCreate &&
            reconnectAttempts < MAX_RECONNECT_ATTEMPTS

        if (!canReconnect) {
            val finalMessage = if (wasEstablished && reconnectAttempts >= MAX_RECONNECT_ATTEMPTS) {
                "Couldn't reconnect to ${current.serverHost.ifBlank { "the Jam server" }} after $MAX_RECONNECT_ATTEMPTS attempts ($message). Tap Rejoin to try again."
            } else {
                message
            }
            closeSocketAndReset(error = finalMessage, errorCode = errorCode)
            return
        }

        val endpoints = when (
            val res = JamUrlParser.normalizeServerEndpoints(current.serverUrl, allowCleartext = BuildConfig.DEBUG)
        ) {
            is JamUrlParser.NormalizeResult.Success -> res.endpoints

            else -> {
                closeSocketAndReset(error = message, errorCode = errorCode)
                return
            }
        }

        reconnectAttempts++
        val delayMs = (1_500L shl (reconnectAttempts - 1).coerceAtMost(4)).coerceAtMost(20_000L)
        val totalSecs = ((delayMs + 999L) / 1_000L).toInt().coerceAtLeast(1)

        _state.value = current.copy(
            status = Status.RECONNECTING,
            reconnectAttempt = reconnectAttempts,
            reconnectCountdownSec = totalSecs,
            errorMessage = null
        )

        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            var remaining = totalSecs
            while (remaining > 0 && !intentionalDisconnect) {
                _state.value = _state.value.copy(reconnectCountdownSec = remaining)
                delay(1_000L)
                remaining--
            }
            if (!intentionalDisconnect) {
                _state.value = _state.value.copy(reconnectCountdownSec = 0)
                openSocket(endpoints.wsUrl, endpoints.displayHost)
            }
        }
    }

    private fun startPingLoop(gen: Int) {
        pingJob?.cancel()
        pingJob = scope.launch {
            while (gen == socketGeneration && _state.value.status == Status.CONNECTED) {
                delay(PING_INTERVAL_MS)
                sendPing()
            }
        }
    }

    private fun sendPing() {
        sendJson(
            JSONObject()
                .put("type", "ping")
                .put("clientTime", System.currentTimeMillis())
        )
    }

    private fun canBroadcastLocalChanges(): Boolean {
        val current = _state.value
        if (current.status != Status.CONNECTED) return false
        if (!current.isHost && !current.guestsCanControl) return false
        if (SystemClock.elapsedRealtime() < applyingRemoteUntilMs) return false
        return true
    }

    private fun scheduleOutboundSync() {
        if (!canBroadcastLocalChanges()) return
        pushJob?.cancel()
        pushJob = scope.launch {
            delay(PUSH_DEBOUNCE_MS)
            if (!canBroadcastLocalChanges()) return@launch
            val stateJson = captureLocalStateJson()
            val sig = buildStateSignature(stateJson)
            if (sig == lastPushedSignature) return@launch
            lastPushedSignature = sig
            sendJson(
                JSONObject()
                    .put("type", "update_state")
                    .put("state", stateJson)
            )
        }
    }

    private fun captureLocalStateJson(): JSONObject {
        val snapshot = VideoPagePlayback.snapshot.value
        val player = VideoPagePlayback.existingPlayer()
        val current = _state.value
        val knownOwners = current.trackAddedBy
        val selfName = current.displayName.ifBlank { "Host" }
        val updatedOwners = LinkedHashMap<String, String>(knownOwners)

        val queueArray = JSONArray()
        snapshot.items.take(100).forEach { item ->
            val owner = knownOwners[item.url]?.takeIf { it.isNotBlank() } ?: selfName
            updatedOwners[item.url] = owner
            queueArray.put(
                JSONObject()
                    .put("serviceId", item.serviceId)
                    .put("url", item.url)
                    .put("title", item.title)
                    .put("uploader", item.uploader)
                    .put("uploaderUrl", item.uploaderUrl ?: JSONObject.NULL)
                    .put("thumbnailUrl", item.thumbnailUrl ?: JSONObject.NULL)
                    .put("durationSeconds", item.durationSeconds)
                    .put("addedBy", owner)
            )
        }
        if (updatedOwners != knownOwners) {
            _state.value = current.copy(trackAddedBy = updatedOwners)
        }

        val positionMs = player?.currentPosition?.coerceAtLeast(0L) ?: 0L
        val playing = player?.playWhenReady == true && player.playbackState != Player.STATE_ENDED
        val speed = player?.playbackParameters?.speed ?: 1f
        basePlaybackSpeed = speed
        return JSONObject()
            .put("queue", queueArray)
            .put("queueIndex", snapshot.index.coerceAtLeast(0))
            .put("playing", playing)
            .put("positionMs", positionMs)
            .put("speed", speed.toDouble())
            .put("queueTitle", snapshot.queueTitle.orEmpty())
    }

    private fun applyRemoteState(stateJson: JSONObject, forceSync: Boolean) {
        val context = appContext ?: return
        val version = stateJson.optInt("version", 0)
        if (!forceSync && version > 0 && version <= lastAppliedVersion) return
        if (version > 0) lastAppliedVersion = version

        val queueArray = stateJson.optJSONArray("queue") ?: JSONArray()
        val remoteRequests = ArrayList<VideoRequest>(queueArray.length())
        for (i in 0 until queueArray.length()) {
            val obj = queueArray.optJSONObject(i) ?: continue
            val url = sanitizeHttpUrl(obj.optString("url")) ?: continue
            remoteRequests.add(
                VideoRequest(
                    serviceId = obj.optInt("serviceId", 0),
                    url = url,
                    title = obj.optString("title").takeIf { it.isNotBlank() },
                    uploaderName = obj.optString("uploader").takeIf { it.isNotBlank() },
                    uploaderUrl = sanitizeHttpUrl(obj.optString("uploaderUrl")),
                    thumbnailUrl = sanitizeHttpUrl(obj.optString("thumbnailUrl")),
                    durationSeconds = obj.optLong("durationSeconds", -1L)
                )
            )
        }
        if (remoteRequests.isEmpty()) return

        val targetIndex = stateJson.optInt("queueIndex", 0).coerceIn(0, remoteRequests.lastIndex)
        val remotePlaying = stateJson.optBoolean("playing", false)
        val basePosMs = stateJson.optLong("positionMs", 0L).coerceAtLeast(0L)
        val speed = stateJson.optDouble("speed", 1.0).toFloat().coerceIn(0.25f, 4.0f)
        basePlaybackSpeed = speed

        val updatedAtServerMs = stateJson.optLong("updatedAtServerMs", 0L)
        val estimatedServerNow = System.currentTimeMillis() + clockOffsetMs
        val elapsedMs = if (remotePlaying && updatedAtServerMs > 0L) {
            (estimatedServerNow - updatedAtServerMs).coerceIn(0L, 600_000L)
        } else {
            0L
        }
        val targetPosMs = (basePosMs + (elapsedMs * speed).toLong()).coerceAtLeast(0L)
        val jamTitle = stateJson.optString("queueTitle").takeIf { it.isNotBlank() }
            ?: "Live Jam · ${_state.value.roomCode}"

        applyingRemoteUntilMs = SystemClock.elapsedRealtime() + APPLY_GUARD_MS

        val localSnapshot = VideoPagePlayback.snapshot.value
        val localUrls = localSnapshot.items.map { it.url }
        val remoteUrls = remoteRequests.map { it.url }
        val sameQueue = localSnapshot.audioMode && localUrls == remoteUrls
        val sameTrack = sameQueue && localSnapshot.index == targetIndex

        if (!sameQueue || !sameTrack) {
            driftNudgeJob?.cancel()
            Media3Playback.playQueue(
                context = context,
                requests = remoteRequests,
                startIndex = targetIndex,
                startPositionMs = targetPosMs,
                playWhenReady = remotePlaying,
                queueTitle = jamTitle
            )
            if (abs(speed - 1f) > 0.01f) {
                Media3Playback.setSpeed(speed)
            }
        } else {
            val player = VideoPagePlayback.existingPlayer()
            if (player != null) {
                val currentPos = player.currentPosition.coerceAtLeast(0L)
                val signedDriftMs = targetPosMs - currentPos
                val absDriftMs = abs(signedDriftMs)

                when {
                    absDriftMs > DRIFT_HARD_SEEK_MS || forceSync -> {
                        // Large drift (>400 ms): hard-seek immediately and restore exact base speed
                        driftNudgeJob?.cancel()
                        if (abs(player.playbackParameters.speed - speed) > 0.01f) {
                            Media3Playback.setSpeed(speed)
                        }
                        if (absDriftMs > DRIFT_SOFT_MIN_MS) {
                            player.seekTo(targetPosMs)
                        }
                    }

                    absDriftMs >= DRIFT_SOFT_MIN_MS && remotePlaying -> {
                        // Medium drift (100-400 ms): invisible ±2% speed nudge for 1 second
                        val nudgeSpeed = (
                            if (signedDriftMs > 0L) {
                                speed * (1f + DRIFT_NUDGE_FACTOR)
                            } else {
                                speed * (1f - DRIFT_NUDGE_FACTOR)
                            }
                            ).coerceIn(0.25f, 4.0f)
                        applyingRemoteUntilMs = SystemClock.elapsedRealtime() + DRIFT_NUDGE_DURATION_MS + 400L
                        Media3Playback.setSpeed(nudgeSpeed)
                        driftNudgeJob?.cancel()
                        driftNudgeJob = scope.launch {
                            delay(DRIFT_NUDGE_DURATION_MS)
                            applyingRemoteUntilMs = SystemClock.elapsedRealtime() + 400L
                            Media3Playback.setSpeed(basePlaybackSpeed)
                        }
                    }

                    else -> {
                        // Tightly synced (<100 ms): ensure base speed matches without audible seek
                        if (driftNudgeJob?.isActive != true && abs(player.playbackParameters.speed - speed) > 0.02f) {
                            Media3Playback.setSpeed(speed)
                        }
                    }
                }

                if (remotePlaying && !player.playWhenReady) {
                    player.play()
                } else if (!remotePlaying && player.playWhenReady) {
                    player.pause()
                }
            }
        }

        lastPushedSignature = buildStateSignature(stateJson)
    }

    private fun extractProvenance(
        stateJson: JSONObject?,
        existing: Map<String, String>
    ): Map<String, String> {
        val q = stateJson?.optJSONArray("queue") ?: return existing
        val result = LinkedHashMap<String, String>(existing)
        for (i in 0 until q.length()) {
            val obj = q.optJSONObject(i) ?: continue
            val url = obj.optString("url").takeIf { it.isNotBlank() } ?: continue
            val addedBy = obj.optString("addedBy").trim()
            if (addedBy.isNotEmpty()) {
                result[url] = addedBy
            }
        }
        return result
    }

    private fun buildStateSignature(stateJson: JSONObject): String {
        val q = stateJson.optJSONArray("queue")
        val urls = buildString {
            if (q != null) {
                for (i in 0 until q.length()) {
                    append(q.optJSONObject(i)?.optString("url").orEmpty())
                    append('|')
                }
            }
        }
        val bucketedPos = stateJson.optLong("positionMs", 0L) / 1_000L
        return "${stateJson.optInt("queueIndex")}:${stateJson.optBoolean("playing")}:$bucketedPos:${stateJson.optDouble("speed", 1.0)}:$urls"
    }

    private fun parseParticipants(array: JSONArray?, selfId: String?): List<Participant> {
        if (array == null) return emptyList()
        val result = ArrayList<Participant>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val id = obj.optString("id")
            if (id.isBlank()) continue
            result.add(
                Participant(
                    id = id,
                    name = obj.optString("name").ifBlank { "Listener" },
                    isHost = obj.optBoolean("isHost", false),
                    isSelf = id == selfId
                )
            )
        }
        return result.sortedWith(compareByDescending<Participant> { it.isHost }.thenByDescending { it.isSelf })
    }

    private fun classifyFailure(t: Throwable, response: Response?, host: String): String {
        val safeHost = host.ifBlank { "that server" }
        if (response != null) {
            return when (response.code) {
                404, 403, 400, 405 ->
                    "Server $safeHost rejected the connection (HTTP ${response.code}) — check the URL and path"

                502, 503, 504 ->
                    "Server $safeHost is temporarily unavailable (HTTP ${response.code})"

                else ->
                    "Server $safeHost returned HTTP ${response.code}"
            }
        }
        var cause: Throwable? = t
        while (cause != null) {
            when (cause) {
                is UnknownHostException ->
                    return "Couldn't find server $safeHost — check the hostname for typos"

                is SSLHandshakeException, is SSLException, is CertPathValidatorException ->
                    return "Certificate problem connecting to $safeHost"

                is SocketTimeoutException ->
                    return "Server $safeHost didn't respond — check that it's running"

                is ConnectException ->
                    return "Couldn't connect to $safeHost — check the port or firewall"
            }
            cause = cause.cause
        }
        val msg = t.message.orEmpty()
        if (msg.contains("CLEARTEXT", ignoreCase = true)) {
            return "Plain http:// isn't allowed in release builds — use https://$safeHost"
        }
        return "Couldn't reach $safeHost${if (msg.isNotBlank()) " ($msg)" else ""}"
    }

    private fun sendJson(payload: JSONObject) {
        socket?.send(payload.toString())
    }

    private fun closeSocketAndReset(error: String?, errorCode: String?) {
        socketGeneration++
        pushJob?.cancel()
        pingJob?.cancel()
        reconnectJob?.cancel()
        handshakeTimeoutJob?.cancel()
        driftNudgeJob?.cancel()
        socket?.close(1000, "closed")
        socket = null
        clientId = null
        hostToken = null
        pendingCreate = false
        pendingRoomCode = null
        pendingPassword = ""
        lastAppliedVersion = 0
        lastPushedSignature = ""
        reconnectAttempts = 0

        val prev = _state.value
        val preservedLastRoom = prev.roomCode.ifBlank { prev.lastRoomCode }
        _state.value = State(
            status = Status.IDLE,
            serverUrl = prev.serverUrl,
            serverHost = prev.serverHost,
            defaultServerUrl = prev.defaultServerUrl,
            displayName = prev.displayName,
            lastRoomCode = preservedLastRoom,
            errorMessage = error,
            errorCode = errorCode,
            healthCheck = prev.healthCheck
        )
    }

    private fun savePreferences(
        serverUrl: String,
        displayName: String,
        lastRoomCode: String? = null
    ) {
        appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            ?.edit()
            ?.apply {
                putString(KEY_SERVER_URL, serverUrl)
                putString(KEY_DISPLAY_NAME, displayName)
                if (!lastRoomCode.isNullOrBlank()) {
                    putString(KEY_LAST_ROOM_CODE, lastRoomCode.uppercase())
                }
            }
            ?.apply()
    }

    private fun buildInviteLink(httpBase: String, roomCode: String): String = "${httpBase.removeSuffix("/")}/join/$roomCode"

    private fun sanitizeHttpUrl(raw: String?): String? {
        val trimmed = raw?.trim()?.takeIf { it.isNotEmpty() && it.length <= 1024 } ?: return null
        val uri = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase()
        return if (scheme == "https" || scheme == "http") trimmed else null
    }

    private fun sanitizeDisplayName(raw: String, fallback: String): String = raw.trim().take(32).ifBlank { fallback }

    private fun defaultDisplayName(): String = Build.MODEL?.trim()?.take(24)?.takeIf { it.isNotBlank() } ?: "Listener"
}
