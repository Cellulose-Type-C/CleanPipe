package org.cleanpipe.app

import com.grack.nanojson.JsonParser
import java.io.IOException
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.cleanpipe.extractor.exceptions.ParsingException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class YoutubeRemoteConfigUpdaterTest {

    private class FakeStorage(
        var document: String? = null,
        var checkedAt: Long = 0
    ) : YoutubeRemoteConfigUpdater.Storage {
        override fun loadDocument() = document
        override fun saveDocument(document: String) {
            this.document = document
        }
        override fun clearDocument() {
            document = null
        }
        override fun loadCheckedAt() = checkedAt
        override fun saveCheckedAt(millis: Long) {
            checkedAt = millis
        }
    }

    private val interval = 6 * 60 * 60 * 1000L
    private var time = 10 * interval
    private val storage = FakeStorage()
    private val fetched = mutableListOf<String>()
    private val applied = mutableListOf<String>()
    private val signatures = mutableListOf<String>()
    private val problems = mutableListOf<Throwable>()

    private var fetchResult: () -> String = { "fetched" }
    private var applyResult: (String, String) -> Boolean = { _, _ -> true }

    private fun envelope(document: String, signature: String = "signature") =
        "{\"document\":\"$document\",\"signature\":\"$signature\"}"

    private fun updater(url: String = "https://example.org/youtube.json") = YoutubeRemoteConfigUpdater(
        storage,
        url,
        interval,
        { time },
        { address ->
            fetched += address
            envelope(fetchResult())
        },
        { document, signature ->
            applied += document
            signatures += signature
            applyResult(document, signature)
        },
        { _, problem -> problems += problem }
    )

    // The kept document

    @Test
    fun `the kept document is given to the extractor`() {
        storage.document = envelope("kept")

        updater().applyKept()

        assertEquals(listOf("kept"), applied)
        assertEquals(listOf("signature"), signatures)
        assertTrue(fetched.isEmpty())
    }

    @Test
    fun `nothing is applied when no document was kept`() {
        updater().applyKept()

        assertTrue(applied.isEmpty())
    }

    @Test
    fun `a kept document which is not valid any more is dropped`() {
        storage.document = envelope("kept")
        applyResult = { _, _ -> throw ParsingException("not valid") }

        updater().applyKept()

        assertNull(storage.document)
        assertEquals(1, problems.size)
    }

    @Test
    fun `a kept document which is not newer is kept`() {
        storage.document = envelope("kept")
        applyResult = { _, _ -> false }

        updater().applyKept()

        assertEquals(envelope("kept"), storage.document)
    }

    // Looking for a newer one

    @Test
    fun `nothing is downloaded without an address`() {
        updater(url = "").fetchNewer()
        updater(url = "  ").fetchNewer()

        assertTrue(fetched.isEmpty())
        assertTrue(applied.isEmpty())
    }

    @Test
    fun `a newer document is applied and kept`() {
        fetchResult = { "newer" }

        updater().fetchNewer()

        assertEquals(listOf("https://example.org/youtube.json"), fetched)
        assertEquals(listOf("newer"), applied)
        assertEquals(envelope("newer"), storage.document)
        assertEquals(time, storage.checkedAt)
    }

    @Test
    fun `a document which is not newer is not kept but counts as a look`() {
        storage.document = envelope("kept")
        fetchResult = { "older" }
        applyResult = { _, _ -> false }

        updater().fetchNewer()

        assertEquals(envelope("kept"), storage.document)
        assertEquals(time, storage.checkedAt)
    }

    @Test
    fun `a document which is not valid is not kept and is looked for again at the next start`() {
        storage.document = envelope("kept")
        storage.checkedAt = 1
        fetchResult = { "broken" }
        applyResult = { _, _ -> throw ParsingException("not valid") }

        updater().fetchNewer()

        assertEquals(envelope("kept"), storage.document)
        assertEquals(1L, storage.checkedAt)
        assertEquals(1, problems.size)
    }

    @Test
    fun `a failed download changes nothing`() {
        storage.document = envelope("kept")
        storage.checkedAt = 1
        fetchResult = { throw IOException("offline") }

        updater().fetchNewer()

        assertEquals(envelope("kept"), storage.document)
        assertEquals(1L, storage.checkedAt)
        assertTrue(applied.isEmpty())
        assertEquals(1, problems.size)
    }

    // When

    @Test
    fun `it does not look again before the interval is over`() {
        storage.checkedAt = time - interval + 1

        updater().fetchNewer()

        assertTrue(fetched.isEmpty())
    }

    @Test
    fun `it looks again when the interval is over`() {
        storage.checkedAt = time - interval

        updater().fetchNewer()

        assertEquals(1, fetched.size)
    }

    @Test
    fun `it looks when it never did`() {
        updater().fetchNewer()

        assertEquals(1, fetched.size)
    }

    @Test
    fun `it looks when the clock was set back`() {
        storage.checkedAt = time + 1000

        updater().fetchNewer()

        assertEquals(1, fetched.size)
        assertEquals(time, storage.checkedAt)
    }

    // Downloading

    private fun clientAnswering(code: Int, body: String, requests: MutableList<String>? = null, sigBody: String = body) = OkHttpClient.Builder()
        .addInterceptor { chain ->
            requests?.add(chain.request().url.toString())
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message("message")
                .body((if (chain.request().url.toString().endsWith(".sig")) sigBody else body).toResponseBody())
                .build()
        }
        .build()

    @Test
    fun `a document is downloaded over HTTPS`() {
        val requests = mutableListOf<String>()
        val client = clientAnswering(200, "{\"a\":1}", requests, sigBody = "signature")

        val envelope = YoutubeRemoteConfigUpdater.download(client, "https://example.org/y.json")

        val root = JsonParser.`object`().from(envelope)
        assertEquals("{\"a\":1}", root.getString("document"))
        assertEquals("signature", root.getString("signature"))
        assertEquals(listOf("https://example.org/y.json", "https://example.org/y.json.sig"), requests)
    }

    @Test
    fun `a document served without encryption is refused before any request is made`() {
        val requests = mutableListOf<String>()
        val client = clientAnswering(200, "{}", requests)

        assertThrows(IOException::class.java) {
            YoutubeRemoteConfigUpdater.download(client, "http://example.org/y.json")
        }
        assertTrue(requests.isEmpty())
    }

    @Test
    fun `something which is not an address is refused`() {
        assertThrows(IOException::class.java) {
            YoutubeRemoteConfigUpdater.download(clientAnswering(200, "{}"), "not an address")
        }
    }

    @Test
    fun `an unsuccessful answer is refused`() {
        assertThrows(IOException::class.java) {
            YoutubeRemoteConfigUpdater.download(
                clientAnswering(404, "{}"),
                "https://example.org/y.json"
            )
        }
    }

    @Test
    fun `a document which is too big is refused`() {
        val big = "x".repeat(YoutubeRemoteConfigUpdater.MAX_DOCUMENT_BYTES.toInt() + 1)

        assertThrows(IOException::class.java) {
            YoutubeRemoteConfigUpdater.download(
                clientAnswering(200, big),
                "https://example.org/y.json"
            )
        }
    }

    @Test
    fun `a document of the biggest size is accepted`() {
        val biggest = "x".repeat(YoutubeRemoteConfigUpdater.MAX_DOCUMENT_BYTES.toInt())

        val envelope = YoutubeRemoteConfigUpdater.download(
            clientAnswering(200, biggest, sigBody = "signature"),
            "https://example.org/y.json"
        )

        val root = JsonParser.`object`().from(envelope)
        assertEquals(biggest.length, root.getString("document").length)
        assertEquals("signature", root.getString("signature"))
    }
}
