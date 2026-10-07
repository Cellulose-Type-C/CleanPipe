package org.schabi.newpipe.youtubeaccount

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Encrypts what must not be readable by whoever gets hold of the files of the app. */
interface SecretBox {
    fun encrypt(plain: ByteArray): ByteArray

    /** @throws GeneralSecurityException if the data was changed, or was encrypted with another key */
    fun decrypt(encrypted: ByteArray): ByteArray
}

/**
 * AES-256 in GCM mode, which also detects that the data was changed. Each message gets its own
 * random initialization vector, which is stored in front of it.
 *
 * @param key gives the key, which is asked for each time so that it can stay in the hardware
 */
class AesGcmSecretBox(private val key: () -> SecretKey) : SecretBox {

    override fun encrypt(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val iv = cipher.iv
        check(iv.size == IV_BYTES) { "Unexpected initialization vector size ${iv.size}" }
        return iv + cipher.doFinal(plain)
    }

    override fun decrypt(encrypted: ByteArray): ByteArray {
        if (encrypted.size <= IV_BYTES) {
            throw GeneralSecurityException("Too short to be encrypted data")
        }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(
            Cipher.DECRYPT_MODE,
            key(),
            GCMParameterSpec(TAG_BITS, encrypted, 0, IV_BYTES)
        )
        return cipher.doFinal(encrypted, IV_BYTES, encrypted.size - IV_BYTES)
    }

    private companion object {
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
        const val TAG_BITS = 128
    }
}

/**
 * A key which is generated in, and never leaves, the Android Keystore, which is hardware backed
 * on most devices. It is not available on another device, so what it encrypted can't be read
 * after a restore from a backup or a copy of the files.
 */
fun androidKeystoreKey(alias: String): SecretKey {
    val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
    (keyStore.getKey(alias, null) as? SecretKey)?.let { return it }

    val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
    generator.init(
        KeyGenParameterSpec.Builder(
            alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
    )
    return generator.generateKey()
}

private const val ANDROID_KEYSTORE = "AndroidKeyStore"
