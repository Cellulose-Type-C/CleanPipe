package org.schabi.newpipe.youtubeaccount

import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebStorage
import java.util.concurrent.Executors
import org.schabi.newpipe.extractor.ServiceList

/**
 * The account of the user, set up with the real storage, keystore and extractor. The rest of the
 * app asks it who is signed in.
 */
object YoutubeAccounts {
    private const val PREFERENCES = "youtube_account"
    private const val KEY_ALIAS = "youtube_account_key"

    @Volatile
    private var instance: YoutubeAccountManager? = null

    val manager: YoutubeAccountManager
        get() = checkNotNull(instance) { "YoutubeAccounts.install() was not called" }

    /**
     * Reads the account which was kept and gives it to the YouTube extractor, which then makes
     * its requests as the user. It does not use the network. Call it once, before anything is
     * extracted.
     */
    fun install(context: Context) {
        val app = context.applicationContext
        val store = YoutubeAccountStore(
            app.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE),
            AesGcmSecretBox { androidKeystoreKey(KEY_ALIAS) }
        )
        val created = YoutubeAccountManager(
            store = store,
            accountChanged = { ServiceList.YouTube.onAccountChanged() },
            clearWebSession = ::clearWebSession,
            fetchAccountInfo = { ServiceList.YouTube.getAccountInfo() },
            background = Executors.newSingleThreadExecutor { runnable ->
                Thread(runnable, "YouTubeAccount").apply { isDaemon = true }
            }
        )
        created.load()
        instance = created
        ServiceList.YouTube.setAuthProvider(created)
    }

    /** Removes what signing in left in the web view: the session must only be in the store. */
    fun clearWebSession() {
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
        WebStorage.getInstance().deleteAllData()
    }
}
