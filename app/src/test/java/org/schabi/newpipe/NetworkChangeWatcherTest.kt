package org.schabi.newpipe

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkChangeWatcherTest {
    private val wifi = NetworkSnapshot(1L, false, setOf("192.168.1.20"))

    @Test
    fun `the same network is not a change`() {
        assertFalse(shouldReact(wifi, wifi.copy()))
    }

    @Test
    fun `a vpn being switched on is a change`() {
        assertTrue(shouldReact(wifi, NetworkSnapshot(2L, true, setOf("10.8.0.2"))))
    }

    @Test
    fun `a vpn moving to another server on the same interface is a change`() {
        val first = NetworkSnapshot(2L, true, setOf("10.8.0.2"))
        assertTrue(shouldReact(first, first.copy(addresses = setOf("10.9.0.7"))))
    }

    @Test
    fun `mobile data after wifi is a change`() {
        assertTrue(shouldReact(wifi, NetworkSnapshot(3L, false, setOf("100.64.3.9"))))
    }

    @Test
    fun `a new address on the same network is a change`() {
        assertTrue(shouldReact(wifi, wifi.copy(addresses = setOf("192.168.1.31"))))
    }

    @Test
    fun `going offline is not a change to react to`() {
        assertFalse(shouldReact(wifi, NetworkSnapshot.NONE))
    }

    @Test
    fun `coming back online is`() {
        assertTrue(shouldReact(NetworkSnapshot.NONE, wifi))
    }

    @Test
    fun `staying offline is not`() {
        assertFalse(shouldReact(NetworkSnapshot.NONE, NetworkSnapshot.NONE))
    }
}
