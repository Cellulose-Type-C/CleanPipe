package org.cleanpipe.app.playmode

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JamUrlParserTest {

    @Test
    fun normalize_bareHostname_addsHttpsAndWss() {
        val result = JamUrlParser.normalizeServerEndpoints("jam.example.com", allowCleartext = false)
        assertTrue(result is JamUrlParser.NormalizeResult.Success)
        val ep = (result as JamUrlParser.NormalizeResult.Success).endpoints
        assertEquals("https://jam.example.com", ep.httpBase)
        assertEquals("wss://jam.example.com/ws", ep.wsUrl)
        assertEquals("https://jam.example.com/healthz", ep.healthUrl)
        assertEquals("jam.example.com", ep.displayHost)
        assertTrue(ep.isSecure)
        assertNull(ep.extractedRoomCode)
    }

    @Test
    fun normalize_pastedInviteLinkInServerField_splitsServerAndCode() {
        val result = JamUrlParser.normalizeServerEndpoints(
            "  https://jam.example.com/join/abc234/  ",
            allowCleartext = false
        )
        assertTrue(result is JamUrlParser.NormalizeResult.Success)
        val ep = (result as JamUrlParser.NormalizeResult.Success).endpoints
        assertEquals("https://jam.example.com", ep.httpBase)
        assertEquals("wss://jam.example.com/ws", ep.wsUrl)
        assertEquals("ABC234", ep.extractedRoomCode)
    }

    @Test
    fun normalize_pastedInviteLinkWithPathPrefix_preservesPrefix() {
        val result = JamUrlParser.normalizeServerEndpoints(
            "https://example.com/jam/join/ab12cd",
            allowCleartext = false
        )
        assertTrue(result is JamUrlParser.NormalizeResult.Success)
        val ep = (result as JamUrlParser.NormalizeResult.Success).endpoints
        assertEquals("https://example.com/jam", ep.httpBase)
        assertEquals("wss://example.com/jam/ws", ep.wsUrl)
        assertEquals("https://example.com/jam/healthz", ep.healthUrl)
        assertEquals("AB12CD", ep.extractedRoomCode)
    }

    @Test
    fun normalize_trailingWsAndSlash_deduplicatesWs() {
        val result = JamUrlParser.normalizeServerEndpoints(
            "https://jam.example.com/ws/",
            allowCleartext = false
        )
        assertTrue(result is JamUrlParser.NormalizeResult.Success)
        val ep = (result as JamUrlParser.NormalizeResult.Success).endpoints
        assertEquals("https://jam.example.com", ep.httpBase)
        assertEquals("wss://jam.example.com/ws", ep.wsUrl)
    }

    @Test
    fun normalize_pathPrefix_preservesPrefixForWsAndHealth() {
        val result = JamUrlParser.normalizeServerEndpoints(
            "https://example.com/jam/",
            allowCleartext = false
        )
        assertTrue(result is JamUrlParser.NormalizeResult.Success)
        val ep = (result as JamUrlParser.NormalizeResult.Success).endpoints
        assertEquals("https://example.com/jam", ep.httpBase)
        assertEquals("wss://example.com/jam/ws", ep.wsUrl)
        assertEquals("https://example.com/jam/healthz", ep.healthUrl)
    }

    @Test
    fun normalize_wsInput_allowedInDebugRejectedInRelease() {
        val debugRes = JamUrlParser.normalizeServerEndpoints(
            "ws://192.168.1.42:8787/ws",
            allowCleartext = true
        )
        assertTrue(debugRes is JamUrlParser.NormalizeResult.Success)
        val ep = (debugRes as JamUrlParser.NormalizeResult.Success).endpoints
        assertEquals("http://192.168.1.42:8787", ep.httpBase)
        assertEquals("ws://192.168.1.42:8787/ws", ep.wsUrl)
        assertEquals("http://192.168.1.42:8787/healthz", ep.healthUrl)
        assertFalse(ep.isSecure)

        val releaseRes = JamUrlParser.normalizeServerEndpoints(
            "ws://192.168.1.42:8787",
            allowCleartext = false
        )
        assertTrue(releaseRes is JamUrlParser.NormalizeResult.CleartextNotAllowed)
        assertEquals("192.168.1.42", (releaseRes as JamUrlParser.NormalizeResult.CleartextNotAllowed).host)

        val httpReleaseRes = JamUrlParser.normalizeServerEndpoints(
            "http://jam.example.com",
            allowCleartext = false
        )
        assertTrue(httpReleaseRes is JamUrlParser.NormalizeResult.CleartextNotAllowed)
    }

    @Test
    fun normalize_cleanpipeDeepLinkInServerField_extractsBoth() {
        val result = JamUrlParser.normalizeServerEndpoints(
            "cleanpipe://jam?server=https%3A%2F%2Fjam.example.com%2Fapp&code=xy98zw",
            allowCleartext = false
        )
        assertTrue(result is JamUrlParser.NormalizeResult.Success)
        val ep = (result as JamUrlParser.NormalizeResult.Success).endpoints
        assertEquals("https://jam.example.com/app", ep.httpBase)
        assertEquals("wss://jam.example.com/app/ws", ep.wsUrl)
        assertEquals("XY98ZW", ep.extractedRoomCode)
    }

    @Test
    fun normalize_whitespaceAnd512PlusChars_rejectedCleanly() {
        assertTrue(
            JamUrlParser.normalizeServerEndpoints("   ", allowCleartext = true)
                is JamUrlParser.NormalizeResult.Invalid
        )
        assertTrue(
            JamUrlParser.normalizeServerEndpoints("https://jam example.com", allowCleartext = true)
                is JamUrlParser.NormalizeResult.Invalid
        )
        val oversized = "https://jam.example.com/" + "a".repeat(520)
        assertTrue(
            JamUrlParser.normalizeServerEndpoints(oversized, allowCleartext = true)
                is JamUrlParser.NormalizeResult.Invalid
        )
    }

    @Test
    fun parseInvite_uppercaseCodeAndWhitespace() {
        val parsed = JamUrlParser.parseInviteInput("  ab12cd \n")
        assertEquals("AB12CD", parsed?.roomCode)
        assertNull(parsed?.serverUrl)
    }

    @Test
    fun parseInvite_httpInviteWithPrefixAndDeepLink() {
        val fromWeb = JamUrlParser.parseInviteInput("https://jam.example.com/sub/join/k9m4p2")
        assertEquals("K9M4P2", fromWeb?.roomCode)
        assertEquals("https://jam.example.com/sub", fromWeb?.serverUrl)

        val fromDeepLink = JamUrlParser.parseInviteInput(
            "cleanpipe://jam?server=https%3A%2F%2Fjam.example.com&code=q7w8e9"
        )
        assertEquals("Q7W8E9", fromDeepLink?.roomCode)
        assertEquals("https://jam.example.com", fromDeepLink?.serverUrl)
    }

    @Test
    fun parseInvite_oversizedOrInvalid_returnsNull() {
        assertNull(JamUrlParser.parseInviteInput(""))
        assertNull(JamUrlParser.parseInviteInput("   "))
        assertNull(JamUrlParser.parseInviteInput("AB"))
        assertNull(JamUrlParser.parseInviteInput("A".repeat(600)))
        assertNull(JamUrlParser.parseInviteInput("https://jam.example.com/no-code"))
    }
}
