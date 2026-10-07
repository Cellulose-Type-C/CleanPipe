package org.schabi.newpipe.youtubeaccount

import java.security.GeneralSecurityException
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

class AesGcmSecretBoxTest {

    private fun newKey(): SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()

    private val key = newKey()
    private val box = AesGcmSecretBox { key }

    @Test
    fun decryptingGivesBackWhatWasEncrypted() {
        val plain = "SAPISID=abc; SID=def".encodeToByteArray()

        assertArrayEquals(plain, box.decrypt(box.encrypt(plain)))
    }

    @Test
    fun emptyDataRoundTrips() {
        assertEquals(0, box.decrypt(box.encrypt(ByteArray(0))).size)
    }

    @Test
    fun largeDataRoundTrips() {
        val plain = ByteArray(100_000) { (it % 251).toByte() }

        assertArrayEquals(plain, box.decrypt(box.encrypt(plain)))
    }

    @Test
    fun encryptedDataDoesNotContainThePlainText() {
        val plain = "very-secret-cookie-value".encodeToByteArray()

        val encrypted = box.encrypt(plain)

        assertFalse(String(encrypted, Charsets.ISO_8859_1).contains("very-secret-cookie-value"))
    }

    @Test
    fun theSameDataIsEncryptedDifferentlyEachTime() {
        val plain = "same".encodeToByteArray()

        assertFalse(box.encrypt(plain).contentEquals(box.encrypt(plain)))
    }

    @Test
    fun dataWhichWasChangedIsRefused() {
        val encrypted = box.encrypt("secret".encodeToByteArray())

        for (position in encrypted.indices) {
            val changed = encrypted.copyOf().also { it[position] = (it[position].toInt() xor 1).toByte() }
            assertThrows("position $position", GeneralSecurityException::class.java) { box.decrypt(changed) }
        }
    }

    @Test
    fun dataWhichWasCutShortIsRefused() {
        val encrypted = box.encrypt("secret".encodeToByteArray())

        assertThrows(GeneralSecurityException::class.java) { box.decrypt(encrypted.copyOf(encrypted.size - 1)) }
        assertThrows(GeneralSecurityException::class.java) { box.decrypt(ByteArray(0)) }
        assertThrows(GeneralSecurityException::class.java) { box.decrypt(ByteArray(12)) }
    }

    @Test
    fun anotherKeyCannotDecrypt() {
        val encrypted = box.encrypt("secret".encodeToByteArray())
        val other = newKey()

        assertThrows(GeneralSecurityException::class.java) { AesGcmSecretBox { other }.decrypt(encrypted) }
    }
}
