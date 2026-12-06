package org.cleanpipe.videopage.playback

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okhttp3.Request
import org.cleanpipe.ui.platform.PlatformLog

/**
 * Localhost HTTP/1.1 loopback proxy backed by [OkHttpClient] so LibVLC never hits Linux GnuTLS
 * or HTTP/2 cancellation bugs on googlevideo.com streams and always sends the required per-client
 * headers (including `User-Agent`, `Origin`, and `Referer` for Safari HLS).
 */
internal object DesktopMediaProxy {
    private const val TAG = "DesktopMediaProxy"
    private const val MAX_TOKENS = 4096
    private const val INITIAL_RANGE_CHUNK_BYTES = 512L * 1024L
    private const val NEXT_RANGE_CHUNK_BYTES = 2L * 1024L * 1024L

    val shouldBridgeHlsToMp4: Boolean by lazy { !hasVlcTsDemuxer() && hasFfmpeg() }
    private val ffmpegSupportsExtensionPicky: Boolean by lazy {
        runCatching {
            val proc = ProcessBuilder("ffmpeg", "-hide_banner", "-h", "demuxer=hls")
                .redirectErrorStream(true)
                .start()
            val out = proc.inputStream.bufferedReader().readText()
            if (!proc.waitFor(2, TimeUnit.SECONDS)) {
                proc.destroyForcibly()
                false
            } else {
                out.contains("extension_picky")
            }
        }.getOrDefault(false)
    }

    private data class RouteEntry(
        val upstreamUrl: String,
        val headers: Map<String, String>,
        val rewriteHls: Boolean,
        val createdAtMs: Long = System.currentTimeMillis()
    )

    private fun hasVlcTsDemuxer(): Boolean {
        val candidates = buildList {
            System.getenv("VLC_PLUGIN_PATH")?.takeIf { it.isNotBlank() }?.let { path ->
                path.split(File.pathSeparatorChar).forEach { dir ->
                    add(File(dir, "demux/libts_plugin.so"))
                }
            }
            add(File("/usr/lib/vlc/plugins/demux/libts_plugin.so"))
            add(File("/usr/lib64/vlc/plugins/demux/libts_plugin.so"))
            add(File("/usr/local/lib/vlc/plugins/demux/libts_plugin.so"))
        }
        return candidates.any { it.isFile }
    }

    private fun hasFfmpeg(): Boolean = runCatching {
        val proc = ProcessBuilder("ffmpeg", "-version")
            .redirectOutput(ProcessBuilder.Redirect.DISCARD)
            .redirectError(ProcessBuilder.Redirect.DISCARD)
            .start()
        val finished = proc.waitFor(2, TimeUnit.SECONDS)
        if (!finished) {
            proc.destroyForcibly()
            false
        } else {
            proc.exitValue() == 0
        }
    }.getOrDefault(false)

    private val routes = ConcurrentHashMap<String, RouteEntry>()
    private val keyByUpstream = ConcurrentHashMap<String, String>()
    private val executor = Executors.newCachedThreadPool { r ->
        Thread(r, "MediaProxyWorker").apply { isDaemon = true }
    }

    @Volatile
    private var serverSocket: ServerSocket? = null
    @Volatile
    private var port: Int = -1
    @Volatile
    private var streamingClient: OkHttpClient? = null
    private val startLock = Any()

    fun register(
        client: OkHttpClient,
        upstreamUrl: String,
        headers: Map<String, String>,
        rewriteHls: Boolean,
        extension: String? = if (rewriteHls) "m3u8" else null
    ): String {
        val token = registerRoute(client, upstreamUrl, headers, rewriteHls)
        val suffix = extension?.takeIf { it.isNotEmpty() }?.let { ".$it" }.orEmpty()
        return "http://127.0.0.1:$port/s/$token$suffix"
    }

    fun registerHlsMp4Bridge(
        client: OkHttpClient,
        upstreamUrl: String,
        headers: Map<String, String>
    ): String {
        val token = registerRoute(client, upstreamUrl, headers, rewriteHls = true)
        return "http://127.0.0.1:$port/hls-mp4/$token"
    }

    private fun registerRoute(
        client: OkHttpClient,
        upstreamUrl: String,
        headers: Map<String, String>,
        rewriteHls: Boolean
    ): String {
        ensureStarted(client)
        val dedupKey = buildString {
            append(upstreamUrl)
            append('|')
            append(rewriteHls)
            headers.entries.sortedBy { it.key }.forEach { (k, v) ->
                append('|').append(k).append('=').append(v)
            }
        }
        keyByUpstream[dedupKey]?.let { existingToken ->
            if (routes.containsKey(existingToken)) {
                return existingToken
            }
        }
        val token = UUID.randomUUID().toString().replace("-", "")
        if (routes.size >= MAX_TOKENS) {
            pruneOldest()
        }
        routes[token] = RouteEntry(upstreamUrl, headers, rewriteHls)
        keyByUpstream[dedupKey] = token
        return token
    }

    private fun pruneOldest() {
        val oldest = routes.entries.sortedBy { it.value.createdAtMs }.take(MAX_TOKENS / 4)
        for ((k, _) in oldest) {
            routes.remove(k)
        }
    }

    private fun ensureStarted(client: OkHttpClient) {
        if (port > 0 && serverSocket?.isClosed == false) return
        synchronized(startLock) {
            if (port > 0 && serverSocket?.isClosed == false) return
            val streamHttp = client.newBuilder()
                .callTimeout(0, TimeUnit.SECONDS)
                .build()
            streamingClient = streamHttp
            val ss = ServerSocket(0, 64, InetAddress.getByName("127.0.0.1"))
            serverSocket = ss
            port = ss.localPort
            Thread({
                while (!ss.isClosed) {
                    try {
                        val sock = ss.accept()
                        executor.execute { handleConnection(streamHttp, sock) }
                    } catch (e: IOException) {
                        if (!ss.isClosed) PlatformLog.w(TAG, "Proxy accept error", e)
                    }
                }
            }, "MediaProxyAccept").apply {
                isDaemon = true
                start()
            }
        }
    }

    private fun handleConnection(client: OkHttpClient, socket: Socket) {
        socket.use { sock ->
            sock.soTimeout = 30_000
            val input = BufferedInputStream(sock.getInputStream())
            val output = sock.getOutputStream()

            val requestLine = readHttpLine(input) ?: return
            val parts = requestLine.split(' ')
            if (parts.size < 2) return
            val method = parts[0].uppercase(Locale.ROOT)
            val path = parts[1]

            var rangeHeader: String? = null
            while (true) {
                val line = readHttpLine(input) ?: break
                if (line.isEmpty()) break
                val colon = line.indexOf(':')
                if (colon > 0) {
                    val name = line.substring(0, colon).trim()
                    if (name.equals("Range", ignoreCase = true)) {
                        rangeHeader = line.substring(colon + 1).trim()
                    }
                }
            }

            if (method != "GET" && method != "HEAD") {
                sendSimpleError(output, 405, "Method Not Allowed")
                return
            }

            if (path.startsWith("/hls-mp4/")) {
                handleHlsMp4Bridge(path, method, output)
                return
            }

            val token = path.substringAfter("/s/", "").substringBefore('?').substringBefore('.')
            val entry = routes[token]
            if (entry == null) {
                sendSimpleError(output, 404, "Not Found")
                return
            }

            val likelyManifest = entry.rewriteHls ||
                entry.upstreamUrl.substringBefore('?').endsWith(".m3u8", ignoreCase = true)
            val byteRange = parseSingleByteRange(rangeHeader)
            val shouldChunk = method == "GET" && !likelyManifest && (
                rangeHeader == null ||
                    (byteRange != null && (byteRange.end == null || (byteRange.end - byteRange.start + 1L) > INITIAL_RANGE_CHUNK_BYTES))
                )

            try {
                if (shouldChunk) {
                    streamChunkedRangeGet(
                        client = client,
                        entry = entry,
                        startOffset = byteRange?.start ?: 0L,
                        explicitEnd = byteRange?.end,
                        clientRequestedRange = rangeHeader != null,
                        output = output
                    )
                    return
                }

                val reqBuilder = Request.Builder().url(entry.upstreamUrl)
                if (method == "HEAD") reqBuilder.head() else reqBuilder.get()
                entry.headers.forEach { (k, v) -> reqBuilder.header(k, v) }
                if (rangeHeader != null && !entry.rewriteHls) {
                    reqBuilder.header("Range", rangeHeader)
                }

                client.newCall(reqBuilder.build()).execute().use { resp ->
                    val statusCode = resp.code
                    if (statusCode >= 400) {
                        PlatformLog.w(TAG, "Upstream HTTP $statusCode for ${entry.upstreamUrl}")
                    }
                    val statusMsg = resp.message.ifBlank { if (statusCode == 206) "Partial Content" else "OK" }
                    val contentType = resp.header("Content-Type") ?: "application/octet-stream"
                    val isManifest = likelyManifest ||
                        contentType.contains("mpegurl", ignoreCase = true)

                    if (isManifest && resp.isSuccessful && method == "GET") {
                        writeRewrittenManifest(client, entry, resp.request.url.toString(), resp.body.string(), output)
                        return
                    }

                    writePassthroughResponse(
                        statusCode = statusCode,
                        statusMsg = statusMsg,
                        contentType = contentType,
                        contentLength = resp.header("Content-Length"),
                        contentRange = resp.header("Content-Range"),
                        acceptRanges = resp.header("Accept-Ranges"),
                        bodyStream = if (method == "GET") resp.body.byteStream() else null,
                        output = output
                    )
                }
            } catch (e: IOException) {
                val msg = e.message.orEmpty()
                if (!msg.contains("Broken pipe", ignoreCase = true) &&
                    !msg.contains("Connection reset", ignoreCase = true)
                ) {
                    PlatformLog.w(TAG, "Upstream proxy fetch failed for ${entry.upstreamUrl}", e)
                }
                runCatching { sendSimpleError(output, 502, "Bad Gateway") }
            }
        }
    }

    private data class ByteRange(val start: Long, val end: Long?)
    private data class ContentRangeHeader(val start: Long, val end: Long, val total: Long?)

    private fun parseSingleByteRange(header: String?): ByteRange? {
        val raw = header?.trim() ?: return null
        if (!raw.startsWith("bytes=", ignoreCase = true)) return null
        val spec = raw.substring(6).trim()
        if (spec.isEmpty() || spec.contains(',')) return null
        val dash = spec.indexOf('-')
        if (dash <= 0) return null
        val start = spec.substring(0, dash).trim().toLongOrNull() ?: return null
        if (start < 0L) return null
        val endPart = spec.substring(dash + 1).trim()
        val end = if (endPart.isEmpty()) null else endPart.toLongOrNull() ?: return null
        if (end != null && end < start) return null
        return ByteRange(start, end)
    }

    private fun parseContentRange(header: String?): ContentRangeHeader? {
        val raw = header?.trim() ?: return null
        if (!raw.startsWith("bytes ", ignoreCase = true)) return null
        val body = raw.substring(6).trim()
        val slash = body.indexOf('/')
        if (slash <= 0) return null
        val span = body.substring(0, slash).trim()
        val dash = span.indexOf('-')
        if (dash <= 0) return null
        val start = span.substring(0, dash).trim().toLongOrNull() ?: return null
        val end = span.substring(dash + 1).trim().toLongOrNull() ?: return null
        if (end < start) return null
        val totalStr = body.substring(slash + 1).trim()
        val total = if (totalStr == "*") null else totalStr.toLongOrNull()
        return ContentRangeHeader(start, end, total)
    }

    private fun writeRewrittenManifest(
        client: OkHttpClient,
        entry: RouteEntry,
        resolvedUrl: String,
        rawManifest: String,
        output: OutputStream
    ) {
        val rewritten = rewriteM3u8(client, resolvedUrl, rawManifest, entry.headers)
        val bytes = rewritten.toByteArray(StandardCharsets.UTF_8)
        val hdr = buildString {
            append("HTTP/1.1 200 OK\r\n")
            append("Content-Type: application/vnd.apple.mpegurl\r\n")
            append("Content-Length: ").append(bytes.size).append("\r\n")
            append("Connection: close\r\n\r\n")
        }
        output.write(hdr.toByteArray(StandardCharsets.US_ASCII))
        output.write(bytes)
        output.flush()
    }

    private fun writePassthroughResponse(
        statusCode: Int,
        statusMsg: String,
        contentType: String,
        contentLength: String?,
        contentRange: String?,
        acceptRanges: String?,
        bodyStream: InputStream?,
        output: OutputStream
    ) {
        val hdr = buildString {
            append("HTTP/1.1 ").append(statusCode).append(' ').append(statusMsg).append("\r\n")
            append("Content-Type: ").append(contentType).append("\r\n")
            contentLength?.let { append("Content-Length: ").append(it).append("\r\n") }
            contentRange?.let { append("Content-Range: ").append(it).append("\r\n") }
            acceptRanges?.let { append("Accept-Ranges: ").append(it).append("\r\n") }
                ?: append("Accept-Ranges: bytes\r\n")
            append("Connection: close\r\n\r\n")
        }
        output.write(hdr.toByteArray(StandardCharsets.US_ASCII))
        if (bodyStream != null) {
            bodyStream.use { stream ->
                val buf = ByteArray(16 * 1024)
                while (true) {
                    val read = stream.read(buf)
                    if (read < 0) break
                    output.write(buf, 0, read)
                }
            }
        }
        output.flush()
    }

    /**
     * Fetches media from YouTube/CDNs in bounded byte ranges rather than forwarding open-ended
     * `Range: bytes=0-` requests, which avoids googlevideo's ~1x realtime stream pacing on audio
     * and video startup.
     */
    private fun streamChunkedRangeGet(
        client: OkHttpClient,
        entry: RouteEntry,
        startOffset: Long,
        explicitEnd: Long?,
        clientRequestedRange: Boolean,
        output: OutputStream
    ) {
        val firstEnd = explicitEnd?.let { minOf(it, startOffset + INITIAL_RANGE_CHUNK_BYTES - 1L) }
            ?: (startOffset + INITIAL_RANGE_CHUNK_BYTES - 1L)
        val firstReq = Request.Builder()
            .url(entry.upstreamUrl)
            .get()
            .apply { entry.headers.forEach { (k, v) -> header(k, v) } }
            .header("Range", "bytes=$startOffset-$firstEnd")
            .build()

        var bytesSent = 0L
        var finalEnd: Long? = explicitEnd
        val buf = ByteArray(16 * 1024)

        client.newCall(firstReq).execute().use { resp ->
            val statusCode = resp.code
            if (statusCode >= 400) {
                PlatformLog.w(TAG, "Upstream HTTP $statusCode for ${entry.upstreamUrl}")
            }
            val statusMsg = resp.message.ifBlank { if (statusCode == 206) "Partial Content" else "OK" }
            val contentType = resp.header("Content-Type") ?: "application/octet-stream"
            if (resp.isSuccessful && startOffset == 0L && contentType.contains("mpegurl", ignoreCase = true)) {
                writeRewrittenManifest(client, entry, resp.request.url.toString(), resp.body.string(), output)
                return
            }

            val parsedRange = if (statusCode == 206) parseContentRange(resp.header("Content-Range")) else null
            if (!resp.isSuccessful || parsedRange == null || parsedRange.start != startOffset) {
                writePassthroughResponse(
                    statusCode = statusCode,
                    statusMsg = statusMsg,
                    contentType = contentType,
                    contentLength = resp.header("Content-Length"),
                    contentRange = resp.header("Content-Range"),
                    acceptRanges = resp.header("Accept-Ranges"),
                    bodyStream = resp.body.byteStream(),
                    output = output
                )
                return
            }

            val total = parsedRange.total
            finalEnd = when {
                explicitEnd != null && total != null -> minOf(explicitEnd, total - 1L)
                explicitEnd != null -> explicitEnd
                total != null -> total - 1L
                else -> null
            }
            val totalResponseLength = finalEnd?.let { (it - startOffset + 1L).coerceAtLeast(0L) }
            val hdr = buildString {
                if (clientRequestedRange) {
                    append("HTTP/1.1 206 Partial Content\r\n")
                } else {
                    append("HTTP/1.1 200 OK\r\n")
                }
                append("Content-Type: ").append(contentType).append("\r\n")
                totalResponseLength?.let { append("Content-Length: ").append(it).append("\r\n") }
                if (clientRequestedRange) {
                    append("Content-Range: bytes ")
                        .append(startOffset)
                        .append('-')
                        .append(finalEnd?.toString() ?: "*")
                        .append('/')
                        .append(total?.toString() ?: "*")
                        .append("\r\n")
                }
                append("Accept-Ranges: bytes\r\n")
                append("Connection: close\r\n\r\n")
            }
            output.write(hdr.toByteArray(StandardCharsets.US_ASCII))

            resp.body.byteStream().use { stream ->
                while (true) {
                    val read = stream.read(buf)
                    if (read < 0) break
                    output.write(buf, 0, read)
                    bytesSent += read
                }
            }
            output.flush()
            if (bytesSent == 0L || (finalEnd != null && startOffset + bytesSent > finalEnd)) {
                return
            }
        }

        while (true) {
            val nextOffset = startOffset + bytesSent
            val knownEnd = finalEnd
            if (knownEnd != null && nextOffset > knownEnd) break
            val chunkEnd = knownEnd?.let { minOf(it, nextOffset + NEXT_RANGE_CHUNK_BYTES - 1L) }
                ?: (nextOffset + NEXT_RANGE_CHUNK_BYTES - 1L)
            val chunkReq = Request.Builder()
                .url(entry.upstreamUrl)
                .get()
                .apply { entry.headers.forEach { (k, v) -> header(k, v) } }
                .header("Range", "bytes=$nextOffset-$chunkEnd")
                .build()
            var chunkCopied = 0L
            client.newCall(chunkReq).execute().use { resp ->
                if (resp.code == 416 || !resp.isSuccessful || resp.code != 206) return
                resp.body.byteStream().use { stream ->
                    while (true) {
                        val read = stream.read(buf)
                        if (read < 0) break
                        output.write(buf, 0, read)
                        chunkCopied += read
                    }
                }
            }
            if (chunkCopied == 0L) break
            bytesSent += chunkCopied
        }
        output.flush()
    }

    internal fun rewriteM3u8(
        client: OkHttpClient,
        baseUrl: String,
        manifest: String,
        headers: Map<String, String>
    ): String {
        val baseUri = runCatching { URI(baseUrl) }.getOrNull()
        val uriAttr = Regex("URI=\"([^\"]+)\"")
        return manifest.lineSequence().joinToString("\n") { rawLine ->
            val trimmed = rawLine.trim()
            when {
                trimmed.isEmpty() -> rawLine
                trimmed.startsWith("#") -> uriAttr.replace(rawLine) { m ->
                    val resolved = resolveUrl(baseUri, m.groupValues[1]) ?: m.groupValues[1]
                    val childIsHls = resolved.substringBefore('?').endsWith(".m3u8", ignoreCase = true) ||
                        resolved.contains("/hls_playlist/", ignoreCase = true)
                    val ext = if (childIsHls) "m3u8" else null
                    val proxied = register(client, resolved, headers, rewriteHls = childIsHls, extension = ext)
                    "URI=\"$proxied\""
                }
                else -> {
                    val resolved = resolveUrl(baseUri, trimmed) ?: trimmed
                    val childIsHls = resolved.substringBefore('?').endsWith(".m3u8", ignoreCase = true) ||
                        resolved.contains("/hls_playlist/", ignoreCase = true)
                    val ext = if (childIsHls) "m3u8" else null
                    register(client, resolved, headers, rewriteHls = childIsHls, extension = ext)
                }
            }
        }
    }

    private fun handleHlsMp4Bridge(path: String, method: String, output: OutputStream) {
        val pathAndQuery = path.substringAfter("/hls-mp4/")
        val token = pathAndQuery.substringBefore('?').substringBefore('.')
        if (routes[token] == null) {
            sendSimpleError(output, 404, "Not Found")
            return
        }
        val query = pathAndQuery.substringAfter('?', "")
        val startMs = query.split('&')
            .firstOrNull { it.startsWith("startMs=") }
            ?.substringAfter("startMs=")
            ?.toLongOrNull()
            ?.coerceAtLeast(0L)
            ?: 0L

        val hdr = "HTTP/1.1 200 OK\r\nContent-Type: video/x-matroska\r\nConnection: close\r\n\r\n"
        output.write(hdr.toByteArray(StandardCharsets.US_ASCII))
        output.flush()
        if (method == "HEAD") return

        val manifestUrl = "http://127.0.0.1:$port/s/$token.m3u8"
        val cmd = buildList {
            add("ffmpeg")
            add("-hide_banner")
            add("-loglevel")
            add("error")
            add("-allowed_extensions")
            add("ALL")
            add("-allowed_segment_extensions")
            add("ALL")
            if (ffmpegSupportsExtensionPicky) {
                add("-extension_picky")
                add("0")
            }
            add("-f")
            add("hls")
            if (startMs > 0L) {
                add("-noaccurate_seek")
                add("-ss")
                add(String.format(Locale.US, "%.3f", startMs / 1000.0))
            }
            add("-i")
            add(manifestUrl)
            add("-sn")
            add("-c:v")
            add("copy")
            add("-c:a")
            add("pcm_s16le")
            add("-f")
            add("matroska")
            add("-live")
            add("1")
            add("-cluster_time_limit")
            add("500")
            add("pipe:1")
        }

        var proc: Process? = null
        val errBuf = ByteArrayOutputStream()
        try {
            val pb = ProcessBuilder(cmd)
            pb.environment().keys.removeAll {
                it.equals("http_proxy", ignoreCase = true) ||
                    it.equals("https_proxy", ignoreCase = true) ||
                    it.equals("all_proxy", ignoreCase = true)
            }
            val started = pb.start()
            proc = started
            executor.execute {
                runCatching { started.errorStream.copyTo(errBuf) }
            }
            val buf = ByteArray(16 * 1024)
            started.inputStream.use { stream ->
                while (true) {
                    val read = stream.read(buf)
                    if (read < 0) break
                    output.write(buf, 0, read)
                }
            }
            output.flush()
            val code = started.waitFor()
            if (code != 0) {
                val msg = errBuf.toString(StandardCharsets.UTF_8).trim()
                if (msg.isNotEmpty()) PlatformLog.w(TAG, "ffmpeg HLS bridge exited $code: $msg")
            }
        } catch (e: IOException) {
            val msg = e.message.orEmpty()
            if (!msg.contains("Broken pipe", ignoreCase = true) &&
                !msg.contains("Connection reset", ignoreCase = true)
            ) {
                PlatformLog.w(TAG, "HLS bridge write failed", e)
            }
        } finally {
            proc?.destroyForcibly()
            runCatching { proc?.waitFor(500, TimeUnit.MILLISECONDS) }
        }
    }

    private fun resolveUrl(base: URI?, target: String): String? {
        if (target.startsWith("http://", ignoreCase = true) || target.startsWith("https://", ignoreCase = true)) {
            return target
        }
        return runCatching { base?.resolve(target)?.toString() }.getOrNull()
    }

    private fun readHttpLine(input: InputStream): String? {
        val buf = ByteArrayOutputStream()
        var sawAny = false
        while (true) {
            val b = input.read()
            if (b == -1) return if (sawAny) buf.toString(StandardCharsets.US_ASCII) else null
            sawAny = true
            if (b == '\n'.code) break
            if (b != '\r'.code) buf.write(b)
        }
        return buf.toString(StandardCharsets.US_ASCII)
    }

    private fun sendSimpleError(output: OutputStream, code: Int, message: String) {
        val body = message.toByteArray(StandardCharsets.UTF_8)
        val hdr = "HTTP/1.1 $code $message\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n"
        output.write(hdr.toByteArray(StandardCharsets.US_ASCII))
        output.write(body)
        output.flush()
    }
}
