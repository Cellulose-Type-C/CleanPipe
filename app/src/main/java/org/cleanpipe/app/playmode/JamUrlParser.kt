package org.cleanpipe.app.playmode

import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

/**
 * Pure JVM URL & invite-link parser for CleanPipe Live Jam.
 *
 * Handles:
 * - Bare hostnames (`jam.example.com` -> `https://jam.example.com` + `wss://jam.example.com/ws`)
 * - Explicit `https://`, `http://`, `wss://`, `ws://` schemes with cleartext enforcement for release
 * - Trailing slashes, `/ws`, `/healthz`, `/stats`, and reverse-proxy path prefixes (`/jam`)
 * - Pasted invite links in the server URL field (`https://host/join/ABC234` or `cleanpipe://jam?...`)
 *   which split cleanly into server base URL + extracted room code instead of 404ing on `/join/.../ws`.
 */
object JamUrlParser {
    const val MAX_INPUT_LENGTH = 512
    val ROOM_CODE_REGEX = Regex("^[A-Z0-9]{4,10}$")

    private val JOIN_PATH_REGEX = Regex("^(.*?)/join/([A-Za-z0-9]{4,10})$", RegexOption.IGNORE_CASE)
    private val TRAILING_ENDPOINT_REGEX = Regex("/(ws|healthz|stats)$", RegexOption.IGNORE_CASE)
    private val VALID_HOST_REGEX = Regex("^[A-Za-z0-9.\\-:\\[\\]]+$")

    data class ServerEndpoints(
        val httpBase: String,
        val wsUrl: String,
        val healthUrl: String,
        val displayHost: String,
        val isSecure: Boolean,
        val extractedRoomCode: String? = null
    )

    sealed interface NormalizeResult {
        data class Success(val endpoints: ServerEndpoints) : NormalizeResult
        data class CleartextNotAllowed(val host: String) : NormalizeResult
        data class Invalid(val reason: String) : NormalizeResult
    }

    data class ParsedInvite(
        val roomCode: String,
        val serverUrl: String?
    )

    fun normalizeServerEndpoints(
        rawInput: String,
        allowCleartext: Boolean = true
    ): NormalizeResult {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return NormalizeResult.Invalid(
                "Enter a valid Jam server URL (for example https://jam.yourdomain.com)"
            )
        }
        if (trimmed.length > MAX_INPUT_LENGTH) {
            return NormalizeResult.Invalid("Server URL is too long (max $MAX_INPUT_LENGTH characters)")
        }
        if (trimmed.any { it.isWhitespace() || it.isISOControl() }) {
            return NormalizeResult.Invalid("Server URL cannot contain spaces")
        }

        // Handle someone pasting a cleanpipe://jam?... deep link into the server URL field.
        if (trimmed.startsWith("cleanpipe://", ignoreCase = true)) {
            val invite = parseInviteInput(trimmed)
                ?: return NormalizeResult.Invalid("Couldn't read that CleanPipe Jam link")
            val embeddedServer = invite.serverUrl
                ?: return NormalizeResult.Invalid("That invite link doesn't include a server URL")
            return when (val inner = normalizeServerEndpoints(embeddedServer, allowCleartext)) {
                is NormalizeResult.Success -> NormalizeResult.Success(
                    inner.endpoints.copy(extractedRoomCode = invite.roomCode)
                )

                else -> inner
            }
        }

        val withScheme = if ("://" in trimmed) trimmed else "https://$trimmed"
        val uri = runCatching { URI(withScheme) }.getOrNull()
            ?: return NormalizeResult.Invalid("Check the Jam server URL format")

        val scheme = uri.scheme?.lowercase()
            ?: return NormalizeResult.Invalid("Check the Jam server URL format")
        if (scheme !in setOf("https", "http", "wss", "ws")) {
            return NormalizeResult.Invalid("Unsupported URL scheme ($scheme) — use https://")
        }

        val host = uri.host?.trim()?.takeIf { it.isNotEmpty() && VALID_HOST_REGEX.matches(it) }
            ?: return NormalizeResult.Invalid("Couldn't read a valid server host from that URL")

        val secure = scheme == "https" || scheme == "wss"
        if (!secure && !allowCleartext) {
            return NormalizeResult.CleartextNotAllowed(host)
        }

        val httpScheme = if (secure) "https" else "http"
        val wsScheme = if (secure) "wss" else "ws"
        val portPart = if (uri.port != -1) ":${uri.port}" else ""
        val displayHost = "$host$portPart"

        var rawPath = (uri.rawPath ?: "").trimEnd('/')
        var extractedCode: String? = null

        // Split pasted invite links like https://host/join/ABC234 or https://host/jam/join/ABC234
        val joinMatch = JOIN_PATH_REGEX.matchEntire(rawPath)
        if (joinMatch != null) {
            val candidateCode = joinMatch.groupValues[2].uppercase()
            if (ROOM_CODE_REGEX.matches(candidateCode)) {
                extractedCode = candidateCode
                rawPath = joinMatch.groupValues[1].trimEnd('/')
            }
        }

        // Also check ?code=ABC234 on a pasted URL
        if (extractedCode == null) {
            val queryCode = parseQueryParams(uri.rawQuery)["code"]?.trim()?.uppercase()
            if (queryCode != null && ROOM_CODE_REGEX.matches(queryCode)) {
                extractedCode = queryCode
            }
        }

        // Strip trailing /ws, /healthz, or /stats if pasted directly
        val cleanPath = rawPath
            .replace(TRAILING_ENDPOINT_REGEX, "")
            .trimEnd('/')

        val httpBase = "$httpScheme://$displayHost$cleanPath"
        val wsUrl = "$wsScheme://$displayHost$cleanPath/ws"
        val healthUrl = "$httpScheme://$displayHost$cleanPath/healthz"

        return NormalizeResult.Success(
            ServerEndpoints(
                httpBase = httpBase,
                wsUrl = wsUrl,
                healthUrl = healthUrl,
                displayHost = displayHost,
                isSecure = secure,
                extractedRoomCode = extractedCode
            )
        )
    }

    /**
     * Parses a raw room code, `cleanpipe://jam?...` URI, or `https://.../join/CODE` invite link.
     */
    fun parseInviteInput(raw: String): ParsedInvite? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.length > MAX_INPUT_LENGTH) return null

        val upper = trimmed.uppercase()
        if (ROOM_CODE_REGEX.matches(upper)) {
            return ParsedInvite(roomCode = upper, serverUrl = null)
        }

        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase() ?: return null

        return when (scheme) {
            "cleanpipe" -> {
                if (!uri.host.equals("jam", ignoreCase = true)) return null
                val params = parseQueryParams(uri.rawQuery)
                val code = params["code"]?.trim()?.uppercase().orEmpty()
                val server = params["server"]?.trim()?.takeIf { it.isNotBlank() }
                if (ROOM_CODE_REGEX.matches(code)) {
                    ParsedInvite(roomCode = code, serverUrl = server)
                } else {
                    null
                }
            }

            "https", "http", "wss", "ws" -> {
                val host = uri.host?.trim()?.takeIf { it.isNotEmpty() && VALID_HOST_REGEX.matches(it) }
                    ?: return null
                val rawPath = (uri.rawPath ?: "").trimEnd('/')
                val joinMatch = JOIN_PATH_REGEX.matchEntire(rawPath)
                val codeFromPath = joinMatch?.groupValues?.get(2)?.uppercase()
                val prefixPath = joinMatch?.groupValues?.get(1)?.trimEnd('/').orEmpty()
                val code = codeFromPath ?: parseQueryParams(uri.rawQuery)["code"]?.trim()?.uppercase().orEmpty()
                if (!ROOM_CODE_REGEX.matches(code)) return null

                val httpScheme = if (scheme == "https" || scheme == "wss") "https" else "http"
                val portPart = if (uri.port != -1) ":${uri.port}" else ""
                val effectivePrefix = if (codeFromPath != null) {
                    prefixPath
                } else {
                    rawPath.replace(TRAILING_ENDPOINT_REGEX, "").trimEnd('/')
                }
                val origin = "$httpScheme://$host$portPart$effectivePrefix"
                ParsedInvite(roomCode = code, serverUrl = origin)
            }

            else -> null
        }
    }

    fun extractDisplayHost(rawUrl: String): String {
        return when (val res = normalizeServerEndpoints(rawUrl, allowCleartext = true)) {
            is NormalizeResult.Success -> res.endpoints.displayHost
            is NormalizeResult.CleartextNotAllowed -> res.host
            is NormalizeResult.Invalid -> rawUrl.trim().removePrefix("https://").removePrefix("http://").substringBefore("/")
        }
    }

    private fun parseQueryParams(rawQuery: String?): Map<String, String> {
        if (rawQuery.isNullOrBlank()) return emptyMap()
        val result = LinkedHashMap<String, String>()
        for (pair in rawQuery.split('&')) {
            if (pair.isEmpty()) continue
            val idx = pair.indexOf('=')
            val key = if (idx >= 0) decodeUrlComponent(pair.substring(0, idx)) else decodeUrlComponent(pair)
            val value = if (idx >= 0) decodeUrlComponent(pair.substring(idx + 1)) else ""
            if (key.isNotEmpty()) {
                result[key.lowercase()] = value
            }
        }
        return result
    }

    private fun decodeUrlComponent(raw: String): String = runCatching { URLDecoder.decode(raw, StandardCharsets.UTF_8.name()) }.getOrDefault(raw)
}
