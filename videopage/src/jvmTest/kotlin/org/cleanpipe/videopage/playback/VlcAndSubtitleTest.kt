package org.cleanpipe.videopage.playback

import java.net.InetAddress
import java.net.ServerSocket
import java.net.URI
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import okhttp3.OkHttpClient

class VlcAndSubtitleTest {

    @Test
    fun `webvtt parser extracts timed cues and strips markup`() {
        val sample = """
            WEBVTT

            00:00:01.000 --> 00:00:04.500
            <i>Hello</i> &amp; welcome

            00:01:05.200 --> 00:01:08.000
            Second &nbsp;line
        """.trimIndent()

        val cues = SubtitleParser.parse(sample)
        assertEquals(2, cues.size)
        assertEquals(listOf("Hello & welcome"), SubtitleParser.cuesAt(cues, 2_000L))
        assertEquals(listOf("Second  line"), SubtitleParser.cuesAt(cues, 66_000L))
        assertTrue(SubtitleParser.cuesAt(cues, 10_000L).isEmpty())
    }

    @Test
    fun `libvlc native factory initializes on linux`() {
        val session = VlcVideoPlaybackSession(
            seekStepProvider = { 10_000L },
            onStateChanged = {},
            onEnded = {},
            onError = {}
        )
        try {
            assertTrue(session.ensureInitialized(), "Expected libvlc/vlcj to initialize on Linux")
        } finally {
            session.release()
        }
    }

    @Test
    fun `desktop media proxy rewrites hls playlist and forwards custom headers`() {
        val seenUserAgent = java.util.concurrent.atomic.AtomicReference<String?>()
        val seenOrigin = java.util.concurrent.atomic.AtomicReference<String?>()
        val ss = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
        val upstreamThread = Thread {
            try {
                for (i in 0 until 2) {
                    ss.accept().use { sock ->
                        val lines = mutableListOf<String>()
                        val reader = sock.getInputStream().bufferedReader()
                        while (true) {
                            val line = reader.readLine() ?: break
                            if (line.isEmpty()) break
                            lines += line
                        }
                        val reqPath = lines.firstOrNull()?.split(' ')?.getOrNull(1).orEmpty()
                        lines.forEach { l ->
                            if (l.startsWith("User-Agent:", true)) seenUserAgent.set(l.substringAfter(':').trim())
                            if (l.startsWith("Origin:", true)) seenOrigin.set(l.substringAfter(':').trim())
                        }
                        val out = sock.getOutputStream()
                        if (reqPath == "/index.m3u8") {
                            val body = "#EXTM3U\n#EXTINF:2.0,\n/seg0.ts\n".toByteArray()
                            out.write("HTTP/1.1 200 OK\r\nContent-Type: application/vnd.apple.mpegurl\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray())
                            out.write(body)
                        } else {
                            val body = "SEG_OK".toByteArray()
                            out.write("HTTP/1.1 200 OK\r\nContent-Type: video/mp2t\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray())
                            out.write(body)
                        }
                        out.flush()
                    }
                }
            } catch (_: Exception) {
            }
        }.apply { isDaemon = true; start() }

        try {
            val client = OkHttpClient()
            val proxiedPlaylist = DesktopMediaProxy.register(
                client = client,
                upstreamUrl = "http://127.0.0.1:${ss.localPort}/index.m3u8",
                headers = mapOf("User-Agent" to "SafariTest/1.0", "Origin" to "https://www.youtube.com"),
                rewriteHls = true
            )
            val m3u8Body = URI.create(proxiedPlaylist).toURL().readText()
            val segmentUrl = m3u8Body.lines().last { it.isNotBlank() }
            assertTrue(segmentUrl.startsWith("http://127.0.0.1:"), "Expected proxied segment URL, got $segmentUrl")
            val segPayload = URI.create(segmentUrl).toURL().readText()
            assertEquals("SEG_OK", segPayload)
            assertEquals("SafariTest/1.0", seenUserAgent.get())
            assertEquals("https://www.youtube.com", seenOrigin.get())

            val bridgeUrl = DesktopMediaProxy.registerHlsMp4Bridge(
                client = client,
                upstreamUrl = "http://127.0.0.1:${ss.localPort}/index.m3u8",
                headers = mapOf("User-Agent" to "SafariTest/1.0")
            )
            assertTrue(bridgeUrl.contains("/hls-mp4/"), "Expected bridge URL, got $bridgeUrl")
            val conn = URI.create("$bridgeUrl?startMs=1500").toURL().openConnection() as java.net.HttpURLConnection
            conn.requestMethod = "HEAD"
            assertEquals(200, conn.responseCode)
            assertEquals("video/x-matroska", conn.contentType)
            conn.disconnect()
        } finally {
            ss.close()
            upstreamThread.join(1000)
        }
    }

    @Test
    fun `proxy splits open-ended range requests into bounded upstream chunks`() {
        val totalSize = 700_000
        val payload = ByteArray(totalSize) { i -> (i * 31 + 7).toByte() }
        val seenRanges = java.util.Collections.synchronizedList(mutableListOf<String>())
        val ss = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        val upstreamThread = Thread {
            try {
                while (!ss.isClosed) {
                    val sock = try {
                        ss.accept()
                    } catch (_: Exception) {
                        break
                    }
                    sock.use {
                        val reader = it.getInputStream().bufferedReader()
                        var rangeHeader = ""
                        while (true) {
                            val line = reader.readLine() ?: break
                            if (line.isEmpty()) break
                            if (line.startsWith("Range:", ignoreCase = true)) {
                                rangeHeader = line.substringAfter(':').trim()
                            }
                        }
                        seenRanges.add(rangeHeader)
                        val span = rangeHeader.removePrefix("bytes=").split('-')
                        val start = span[0].toInt()
                        val end = span.getOrNull(1)?.toIntOrNull()?.coerceAtMost(totalSize - 1) ?: (totalSize - 1)
                        val len = (end - start + 1).coerceAtLeast(0)
                        val out = it.getOutputStream()
                        out.write(
                            (
                                "HTTP/1.1 206 Partial Content\r\n" +
                                    "Content-Type: audio/mp4\r\n" +
                                    "Content-Range: bytes $start-$end/$totalSize\r\n" +
                                    "Content-Length: $len\r\n" +
                                    "Accept-Ranges: bytes\r\n" +
                                    "Connection: close\r\n\r\n"
                                ).toByteArray()
                        )
                        out.write(payload, start, len)
                        out.flush()
                    }
                }
            } catch (_: Exception) {
            }
        }.apply { isDaemon = true; start() }

        try {
            val client = OkHttpClient()
            val proxiedUrl = DesktopMediaProxy.register(
                client = client,
                upstreamUrl = "http://127.0.0.1:${ss.localPort}/audio",
                headers = mapOf("User-Agent" to "RangeTest/1.0"),
                rewriteHls = false
            )
            val conn = URI.create(proxiedUrl).toURL().openConnection() as java.net.HttpURLConnection
            conn.setRequestProperty("Range", "bytes=0-")
            assertEquals(206, conn.responseCode)
            assertEquals("bytes 0-${totalSize - 1}/$totalSize", conn.getHeaderField("Content-Range"))
            val received = conn.inputStream.readBytes()
            conn.disconnect()

            assertEquals(totalSize, received.size)
            assertTrue(received.contentEquals(payload), "Reassembled payload must match upstream")
            assertEquals(listOf("bytes=0-524287", "bytes=524288-699999"), seenRanges.toList())
        } finally {
            ss.close()
            upstreamThread.join(1000)
        }
    }

    @Test
    fun `rewriteM3u8 handles hls_playlist URI attributes and avoids forcing ts extension`() {
        val client = OkHttpClient()
        val manifest = """
            #EXTM3U
            #EXT-X-MEDIA:TYPE=SUBTITLES,GROUP-ID="vtt",NAME="English",URI="https://manifest.googlevideo.com/api/manifest/hls_playlist/expire/123/file/index"
            #EXT-X-STREAM-INF:BANDWIDTH=1000000,SUBTITLES="vtt"
            https://manifest.googlevideo.com/api/manifest/hls_playlist/expire/123/itag/137
            https://rr1.googlevideo.com/videoplayback?expire=123&mime=audio%2Fmp4
        """.trimIndent()

        val rewritten = DesktopMediaProxy.rewriteM3u8(
            client = client,
            baseUrl = "https://manifest.googlevideo.com/api/manifest/hls_variant/file/index.m3u8",
            manifest = manifest,
            headers = mapOf("User-Agent" to "SafariTest/1.0")
        )
        val lines = rewritten.lines()
        val subUri = Regex("URI=\"([^\"]+)\"").find(lines[1])!!.groupValues[1]
        assertTrue(subUri.endsWith(".m3u8"), "Expected /hls_playlist/ URI attribute to rewrite as .m3u8, got $subUri")
        assertTrue(lines[3].endsWith(".m3u8"), "Expected /hls_playlist/ variant line to rewrite as .m3u8, got ${lines[3]}")
        assertTrue(!lines[4].endsWith(".ts"), "Expected non-TS segment not to force .ts extension, got ${lines[4]}")
    }
}
