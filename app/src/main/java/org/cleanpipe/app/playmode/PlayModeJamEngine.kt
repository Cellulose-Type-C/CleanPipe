package org.cleanpipe.app.playmode

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import java.util.concurrent.TimeUnit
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
 * Connects over WebSockets to a CleanPipe Live Jam server (`jam-server/`), computes server clock
 * offset via `ping`/`pong`, synchronizes queue/track/play/pause/seek/speed across connected
 * listeners with drift tolerance and sync-loop guards, and supports automatic reconnection with
 * seamless host reclaim.
 */
object PlayModeJamEngine {
    enum class Status { IDLE, CONNECTING, CONNECTED, RECONNECTING }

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
        val displayName: String = "",
        val isHost: Boolean = false,
        val guestsCanControl: Boolean = false,
        val participants: List<Participant> = emptyList(),
        val inviteLink: String = "",
        val errorMessage: String? = null
    ) {
        val active: Boolean get() = status == Status.CONNECTED || status == Status.RECONNECTING
        val connecting: Boolean get() = status == Status.CONNECTING
        val reconnecting: Boolean get() = status == Status.RECONNECTING
    }

    data class ParsedInvite(
        val roomCode: String,
        val serverUrl: String?
    )

    private const val TAG = "PlayModeJamEngine"
    private const val PREFS_NAME = "play_mode_jam_prefs"
    private const val KEY_SERVER_URL = "server_url"
    private const val KEY_DISPLAY_NAME = "display_name"
    private const val DRIFT_THRESHOLD_MS = 1_500L
    private const val APPLY_GUARD_MS = 1_200L
    private const val PUSH_DEBOUNCE_MS = 160L
    private const val PING_INTERVAL_MS = 30_000L
    private const val MAX_RECONNECT_ATTEMPTS = 5
    private val ROOM_CODE_REGEX = Regex("^[A-Z0-9]{4,10}$")

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .pingInterval(20, TimeUnit.SECONDS)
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
    private var intentionalDisconnect = false

    private var clockOffsetMs = 0L
    private var lastAppliedVersion = 0
    private var applyingRemoteUntilMs = 0L
    private var lastPushedSignature = ""
    private var reconnectAttempts = 0

    private var pushJob: Job? = null
    private var pingJob: Job? = null
    private var reconnectJob: Job? = null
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
            scheduleOutboundSync()
        }
    }

    /** Loads saved server URL & display name defaults and attaches playback observers. */
    fun initialize(context: Context) {
        val app = context.applicationContext
        appContext = app
        if (!prefsLoaded) {
            prefsLoaded = true
            val prefs = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val savedServer = prefs.getString(KEY_SERVER_URL, null)
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: BuildConfig.JAM_SERVER_URL.trim()
            val savedName = prefs.getString(KEY_DISPLAY_NAME, null)
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: defaultDisplayName()
            _state.value = _state.value.copy(
                serverUrl = savedServer,
                displayName = savedName
            )
        }
        ensureObserving()
    }

    /** Starts a new Live Jam room hosted from the current Play Mode session. */
    fun startJam(
        context: Context,
        serverUrlInput: String,
        displayNameInput: String,
        guestsCanControl: Boolean
    ) {
        initialize(context)
        val normalized = normalizeServerEndpoints(serverUrlInput)
        if (normalized == null) {
            _state.value = _state.value.copy(
                errorMessage = "Enter a valid Jam server URL (for example https://jam.yourdomain.com)"
            )
            return
        }
        val cleanName = sanitizeDisplayName(displayNameInput, fallback = defaultDisplayName())
        savePreferences(normalized.httpBase, cleanName)

        pendingCreate = true
        pendingRoomCode = null
        pendingGuestsCanControl = guestsCanControl
        hostToken = null
        clientId = null
        lastAppliedVersion = 0
        reconnectAttempts = 0
        intentionalDisconnect = false

        _state.value = _state.value.copy(
            status = Status.CONNECTING,
            roomCode = "",
            serverUrl = normalized.httpBase,
            displayName = cleanName,
            isHost = true,
            guestsCanControl = guestsCanControl,
            participants = emptyList(),
            inviteLink = "",
            errorMessage = null
        )
        openSocket(normalized.wsUrl)
    }

    /** Joins an existing Live Jam room by 6-character code or pasted invite link. */
    fun joinJam(
        context: Context,
        serverUrlInput: String,
        roomCodeOrLink: String,
        displayNameInput: String
    ) {
        initialize(context)
        val parsed = parseInviteInput(roomCodeOrLink)
        val effectiveCode = parsed?.roomCode ?: roomCodeOrLink.trim().uppercase()
        if (!ROOM_CODE_REGEX.matches(effectiveCode)) {
            _state.value = _state.value.copy(
                errorMessage = "Enter a valid Live Jam room code"
            )
            return
        }
        val effectiveServer = parsed?.serverUrl?.takeIf { it.isNotBlank() } ?: serverUrlInput
        val normalized = normalizeServerEndpoints(effectiveServer)
        if (normalized == null) {
            _state.value = _state.value.copy(
                errorMessage = "Enter a valid Jam server URL (for example https://jam.yourdomain.com)"
            )
            return
        }
        val cleanName = sanitizeDisplayName(displayNameInput, fallback = defaultDisplayName())
        savePreferences(normalized.httpBase, cleanName)

        // Guests follow the Jam room's queue rather than local Radio auto-refill.
        PlayModeRadioEngine.stop()

        pendingCreate = false
        pendingRoomCode = effectiveCode
        hostToken = null
        clientId = null
        lastAppliedVersion = 0
        reconnectAttempts = 0
        intentionalDisconnect = false

        _state.value = _state.value.copy(
            status = Status.CONNECTING,
            roomCode = effectiveCode,
            serverUrl = normalized.httpBase,
            displayName = cleanName,
            isHost = false,
            participants = emptyList(),
            inviteLink = buildInviteLink(normalized.httpBase, effectiveCode),
            errorMessage = null
        )
        openSocket(normalized.wsUrl)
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

    /** Leaves the current Jam room cleanly (for guests or host stepping away). */
    fun leaveJam() {
        val current = _state.value
        if (current.status == Status.IDLE) return
        intentionalDisconnect = true
        sendJson(JSONObject().put("type", "leave"))
        closeSocketAndReset(error = null)
    }

    /** Ends the Jam room for all connected listeners (host action). */
    fun endJam() {
        val current = _state.value
        if (current.status == Status.IDLE) return
        intentionalDisconnect = true
        sendJson(JSONObject().put("type", if (current.isHost) "end" else "leave"))
        closeSocketAndReset(error = null)
    }

    fun clearError() {
        if (_state.value.errorMessage != null) {
            _state.value = _state.value.copy(errorMessage = null)
        }
    }

    /** Parses a raw room code, `cleanpipe://jam?...` URI, or `https://.../join/CODE` invite link. */
    fun parseInviteInput(raw: String): ParsedInvite? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val upper = trimmed.uppercase()
        if (ROOM_CODE_REGEX.matches(upper)) {
            return ParsedInvite(roomCode = upper, serverUrl = null)
        }
        return runCatching {
            val uri = Uri.parse(trimmed)
            when {
                uri.scheme.equals("cleanpipe", ignoreCase = true) &&
                    uri.host.equals("jam", ignoreCase = true) -> {
                    val code = uri.getQueryParameter("code")?.trim()?.uppercase().orEmpty()
                    val server = uri.getQueryParameter("server")?.trim()
                    if (ROOM_CODE_REGEX.matches(code)) {
                        ParsedInvite(code, server?.takeIf { it.isNotBlank() })
                    } else {
                        null
                    }
                }

                uri.scheme.equals("https", ignoreCase = true) ||
                    uri.scheme.equals("http", ignoreCase = true) -> {
                    val segments = uri.pathSegments
                    val codeFromPath = if (segments.size >= 2 && segments[0].equals("join", ignoreCase = true)) {
                        segments[1].trim().uppercase()
                    } else {
                        uri.getQueryParameter("code")?.trim()?.uppercase().orEmpty()
                    }
                    if (!ROOM_CODE_REGEX.matches(codeFromPath)) return@runCatching null
                    val host = uri.host ?: return@runCatching null
                    val portPart = if (uri.port != -1) ":${uri.port}" else ""
                    val origin = "${uri.scheme}://$host$portPart"
                    ParsedInvite(codeFromPath, origin)
                }

                else -> null
            }
        }.getOrNull()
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

    private fun openSocket(wsUrl: String) {
        reconnectJob?.cancel()
        pingJob?.cancel()
        socket?.close(1000, "reconnecting")
        socket = null

        val gen = ++socketGeneration
        val request = Request.Builder().url(wsUrl).build()
        socket = client.newWebSocket(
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
                                .put("displayName", current.displayName)
                                .put("guestsCanControl", pendingGuestsCanControl)
                                .put("state", captureLocalStateJson())
                            webSocket.send(payload.toString())
                        } else {
                            val code = pendingRoomCode ?: current.roomCode
                            val payload = JSONObject()
                                .put("type", "join")
                                .put("roomCode", code)
                                .put("displayName", current.displayName)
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
                        Log.w(TAG, "Live Jam socket failure: ${t.message}")
                        handleSocketDropped(
                            message = response?.message?.takeIf { it.isNotBlank() }
                                ?: t.message
                                ?: "Could not reach Jam server"
                        )
                    }
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    scope.launch {
                        if (gen != socketGeneration) return@launch
                        if (!intentionalDisconnect) {
                            handleSocketDropped(reason.takeIf { it.isNotBlank() } ?: "Disconnected from Jam")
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
                    val rttHalf = ((now - clientTime).coerceAtLeast(0L)) / 2L
                    clockOffsetMs = (serverTime + rttHalf) - now
                }
            }

            "joined" -> {
                val myId = msg.optString("clientId")
                val amHost = msg.optBoolean("isHost", false)
                val token = msg.optString("hostToken", "").takeIf { it.isNotBlank() }
                val room = msg.optJSONObject("room") ?: return
                val code = room.optString("code").uppercase()
                val guestsAllowed = room.optBoolean("guestsCanControl", false)
                val participants = parseParticipants(room.optJSONArray("participants"), myId)
                val roomState = room.optJSONObject("state")

                clientId = myId
                if (token != null) hostToken = token
                pendingCreate = false
                pendingRoomCode = code

                val current = _state.value
                _state.value = current.copy(
                    status = Status.CONNECTED,
                    roomCode = code,
                    isHost = amHost,
                    guestsCanControl = guestsAllowed,
                    participants = participants,
                    inviteLink = buildInviteLink(current.serverUrl, code),
                    errorMessage = null
                )

                // Sync guest playback immediately to the authoritative room state.
                if (!amHost && roomState != null) {
                    applyRemoteState(roomState, forceSync = true)
                }
            }

            "presence" -> {
                val list = parseParticipants(msg.optJSONArray("participants"), clientId)
                val amHost = list.firstOrNull { it.isSelf }?.isHost ?: _state.value.isHost
                _state.value = _state.value.copy(
                    participants = list,
                    isHost = amHost
                )
            }

            "host_promoted" -> {
                val token = msg.optString("hostToken", "").takeIf { it.isNotBlank() }
                if (token != null) hostToken = token
                _state.value = _state.value.copy(isHost = true)
            }

            "settings" -> {
                val allowed = msg.optBoolean("guestsCanControl", false)
                _state.value = _state.value.copy(guestsCanControl = allowed)
            }

            "state" -> {
                val remoteState = msg.optJSONObject("state") ?: return
                applyRemoteState(remoteState, forceSync = false)
            }

            "room_ended" -> {
                intentionalDisconnect = true
                closeSocketAndReset(error = "The host ended the Live Jam")
            }

            "error" -> {
                val code = msg.optString("code")
                val message = msg.optString("message").ifBlank { "Live Jam error" }
                if (code == "room_not_found" || code == "room_full" || code == "invalid_code" || code == "server_full") {
                    intentionalDisconnect = true
                    closeSocketAndReset(error = message)
                } else {
                    _state.value = _state.value.copy(errorMessage = message)
                }
            }
        }
    }

    private fun handleSocketDropped(message: String) {
        pingJob?.cancel()
        val current = _state.value
        val canReconnect = !intentionalDisconnect &&
            current.roomCode.isNotBlank() &&
            !pendingCreate &&
            reconnectAttempts < MAX_RECONNECT_ATTEMPTS

        if (!canReconnect) {
            closeSocketAndReset(error = message)
            return
        }

        val endpoints = normalizeServerEndpoints(current.serverUrl)
        if (endpoints == null) {
            closeSocketAndReset(error = message)
            return
        }

        reconnectAttempts++
        val delayMs = (1_500L shl (reconnectAttempts - 1).coerceAtMost(4)).coerceAtMost(20_000L)
        _state.value = current.copy(
            status = Status.RECONNECTING,
            errorMessage = null
        )
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            delay(delayMs)
            if (!intentionalDisconnect) {
                openSocket(endpoints.wsUrl)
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
        val queueArray = JSONArray()
        snapshot.items.take(100).forEach { item ->
            queueArray.put(
                JSONObject()
                    .put("serviceId", item.serviceId)
                    .put("url", item.url)
                    .put("title", item.title)
                    .put("uploader", item.uploader)
                    .put("uploaderUrl", item.uploaderUrl ?: JSONObject.NULL)
                    .put("thumbnailUrl", item.thumbnailUrl ?: JSONObject.NULL)
                    .put("durationSeconds", item.durationSeconds)
            )
        }
        val positionMs = player?.currentPosition?.coerceAtLeast(0L) ?: 0L
        val playing = player?.playWhenReady == true && player.playbackState != Player.STATE_ENDED
        val speed = player?.playbackParameters?.speed ?: 1f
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
                if (abs(player.playbackParameters.speed - speed) > 0.02f) {
                    Media3Playback.setSpeed(speed)
                }
                val currentPos = player.currentPosition.coerceAtLeast(0L)
                if (abs(currentPos - targetPosMs) > DRIFT_THRESHOLD_MS) {
                    player.seekTo(targetPosMs)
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

    private fun sendJson(payload: JSONObject) {
        socket?.send(payload.toString())
    }

    private fun closeSocketAndReset(error: String?) {
        socketGeneration++
        pushJob?.cancel()
        pingJob?.cancel()
        reconnectJob?.cancel()
        socket?.close(1000, "closed")
        socket = null
        clientId = null
        hostToken = null
        pendingCreate = false
        pendingRoomCode = null
        lastAppliedVersion = 0
        lastPushedSignature = ""
        reconnectAttempts = 0

        val prev = _state.value
        _state.value = State(
            status = Status.IDLE,
            serverUrl = prev.serverUrl,
            displayName = prev.displayName,
            errorMessage = error
        )
    }

    private fun savePreferences(serverUrl: String, displayName: String) {
        appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            ?.edit()
            ?.putString(KEY_SERVER_URL, serverUrl)
            ?.putString(KEY_DISPLAY_NAME, displayName)
            ?.apply()
    }

    private data class ServerEndpoints(val httpBase: String, val wsUrl: String)

    private fun normalizeServerEndpoints(rawInput: String): ServerEndpoints? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty() || trimmed.length > 512) return null
        val withScheme = if ("://" in trimmed) trimmed else "https://$trimmed"
        val uri = runCatching { Uri.parse(withScheme) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase() ?: return null
        val host = uri.host?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (scheme !in setOf("https", "http", "wss", "ws")) return null

        val secure = scheme == "https" || scheme == "wss"
        val httpScheme = if (secure) "https" else "http"
        val wsScheme = if (secure) "wss" else "ws"
        val portPart = if (uri.port != -1) ":${uri.port}" else ""
        val cleanPath = (uri.encodedPath ?: "")
            .removeSuffix("/")
            .removeSuffix("/ws")
        val httpBase = "$httpScheme://$host$portPart$cleanPath"
        val wsUrl = "$wsScheme://$host$portPart$cleanPath/ws"
        return ServerEndpoints(httpBase = httpBase, wsUrl = wsUrl)
    }

    private fun buildInviteLink(httpBase: String, roomCode: String): String =
        "${httpBase.removeSuffix("/")}/join/$roomCode"

    private fun sanitizeHttpUrl(raw: String?): String? {
        val trimmed = raw?.trim()?.takeIf { it.isNotEmpty() && it.length <= 1024 } ?: return null
        val uri = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase()
        return if (scheme == "https" || scheme == "http") trimmed else null
    }

    private fun sanitizeDisplayName(raw: String, fallback: String): String =
        raw.trim().take(32).ifBlank { fallback }

    private fun defaultDisplayName(): String =
        Build.MODEL?.trim()?.take(24)?.takeIf { it.isNotBlank() } ?: "Listener"
}
