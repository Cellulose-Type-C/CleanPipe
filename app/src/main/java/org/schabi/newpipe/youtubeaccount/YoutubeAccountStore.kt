package org.schabi.newpipe.youtubeaccount

import android.content.SharedPreferences
import java.security.GeneralSecurityException
import kotlin.io.encoding.Base64
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * The YouTube account which the user signed in with.
 *
 * The cookies are credentials: whoever has them is signed in as the user. They are never logged,
 * and are only stored encrypted, see [YoutubeAccountStore].
 *
 * @property cookies the cookies of the signed in session of YouTube, by name
 * @property authUser which account of the session is used, which is the first one, `0`
 * @property onBehalfOfUser the identifier of the brand account which is used, if it is not the
 * Google account itself
 * @property name the name of the account, to show who is signed in
 * @property handle the `@handle` of the channel of the account
 * @property avatarUrl the address of the picture of the account
 * @property sessionExpired whether YouTube stopped accepting the session, so that the user has to
 * sign in again
 */
@Serializable
data class YoutubeAccount(
    val cookies: Map<String, String>,
    val authUser: Int = 0,
    val onBehalfOfUser: String? = null,
    val name: String? = null,
    val handle: String? = null,
    val avatarUrl: String? = null,
    val sessionExpired: Boolean = false
) {
    // The default toString would print the cookies
    override fun toString() = "YoutubeAccount(name=$name, sessionExpired=$sessionExpired)"
}

/**
 * Keeps the [YoutubeAccount] in a file of the app, encrypted with a [SecretBox].
 *
 * Something which can't be read, because it was changed or the key is gone, is as if there was no
 * account, and is removed.
 */
class YoutubeAccountStore(
    private val preferences: SharedPreferences,
    private val secretBox: SecretBox
) {
    private val json = Json { ignoreUnknownKeys = true }

    fun load(): YoutubeAccount? {
        val stored = preferences.getString(KEY_ACCOUNT, null) ?: return null
        return try {
            val plain = secretBox.decrypt(Base64.decode(stored))
            json.decodeFromString<YoutubeAccount>(plain.decodeToString())
        } catch (e: GeneralSecurityException) {
            clear()
            null
        } catch (e: IllegalArgumentException) {
            // Not base64
            clear()
            null
        } catch (e: SerializationException) {
            clear()
            null
        }
    }

    fun save(account: YoutubeAccount) {
        val encrypted = secretBox.encrypt(json.encodeToString(account).encodeToByteArray())
        // commit() and not apply(), as the account must be on disk if the process is killed now
        preferences.edit().putString(KEY_ACCOUNT, Base64.encode(encrypted)).commit()
    }

    fun clear() {
        preferences.edit().remove(KEY_ACCOUNT).commit()
    }

    private companion object {
        const val KEY_ACCOUNT = "account"
    }
}
