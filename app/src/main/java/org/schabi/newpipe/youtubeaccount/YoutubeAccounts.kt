package org.schabi.newpipe.youtubeaccount

import android.content.Context
import android.os.Process
import android.util.Log
import android.webkit.CookieManager
import android.webkit.WebStorage
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import org.cleanpipe.videopage.VideoPage
import org.schabi.newpipe.BuildConfig
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.util.InfoCache

/**
 * The account of the user, set up with the real storage, keystore and extractor. The rest of the
 * app asks it who is signed in.
 */
object YoutubeAccounts {
    private const val TAG = "YoutubeAccounts"
    private const val EXTRACTOR_TAG = "YoutubeExtractor"
    private const val PREFERENCES = "youtube_account"
    private const val KEY_ALIAS = "youtube_account_key"
    private const val PLAYERS_DIRECTORY = "youtube-players"

    /** Not at the very start, which has other things to do. */
    private const val PREPARE_DELAY_MILLIS = 15_000L

    private val preparing = AtomicBoolean(false)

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
            accountChanged = {
                ServiceList.YouTube.onAccountChanged()
                VideoPage.onAccountChanged()
                InfoCache.getInstance().clearCache()
            },
            clearWebSession = ::clearWebSession,
            fetchAccountInfo = { ServiceList.YouTube.getAccountInfo() },
            background = Executors.newSingleThreadExecutor { runnable ->
                Thread(runnable, "YouTubeAccount").apply { isDaemon = true }
            }
        )
        created.load()
        instance = created

        val youtube = ServiceList.YouTube
        // The clients which take an account need the JavaScript player, which is solved with
        // QuickJS. Only used once the others refused a video for a signed in user, and the
        // engine is only loaded then.
        youtube.setJavaScriptRuntime(QuickJsRuntime())
        youtube.setPreprocessedPlayerStore(FilePreprocessedPlayerStore(File(app.cacheDir, PLAYERS_DIRECTORY)))
        youtube.setDiagnosticsListener { line ->
            YoutubeDiagnosticsLog.instance.add(line)
            if (BuildConfig.DEBUG) Log.d(EXTRACTOR_TAG, line)
        }
        youtube.setAuthProvider(created)

        if (created.isSignedIn) {
            prepareJavaScriptInBackground()
        }
    }

    /**
     * Makes the JavaScript player ready, which takes a long time for a version of it which was not
     * seen before, so that the first video which needs it does not have to wait. Does nothing if it
     * is being done, and is quick if it was done.
     */
    fun prepareJavaScriptInBackground() {
        if (!preparing.compareAndSet(false, true)) return
        thread(name = "YouTubeJavaScriptPrepare", isDaemon = true) {
            try {
                Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
                Thread.sleep(PREPARE_DELAY_MILLIS)
                ServiceList.YouTube.prepareJavaScriptPlayer()
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
            } catch (e: Exception) {
                Log.w(TAG, "Could not prepare the JavaScript player", e)
            } finally {
                preparing.set(false)
            }
        }
    }

    /** Removes what signing in left in the web view: the session must only be in the store. */
    fun clearWebSession() {
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
        WebStorage.getInstance().deleteAllData()
    }
}
