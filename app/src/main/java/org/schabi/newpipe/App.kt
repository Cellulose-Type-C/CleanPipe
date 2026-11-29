package org.schabi.newpipe

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.util.Log
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.getSystemService
import androidx.preference.PreferenceManager
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.allowRgb565
import coil3.request.crossfade
import com.jakewharton.processphoenix.ProcessPhoenix
import io.reactivex.rxjava3.exceptions.CompositeException
import io.reactivex.rxjava3.exceptions.MissingBackpressureException
import io.reactivex.rxjava3.exceptions.OnErrorNotImplementedException
import io.reactivex.rxjava3.exceptions.UndeliverableException
import io.reactivex.rxjava3.functions.Consumer
import io.reactivex.rxjava3.plugins.RxJavaPlugins
import java.io.IOException
import java.io.InterruptedIOException
import java.net.SocketException
import kotlin.concurrent.thread
import okhttp3.OkHttpClient
import okio.Path.Companion.toPath
import org.acra.ACRA.init
import org.acra.ACRA.isACRASenderServiceProcess
import org.acra.config.CoreConfigurationBuilder
import org.cleanpipe.channel.ChannelPage
import org.cleanpipe.home.Home
import org.cleanpipe.library.Library
import org.cleanpipe.search.Search
import org.cleanpipe.subscriptions.Subscriptions
import org.cleanpipe.upnext.UpNext
import org.cleanpipe.videopage.VideoPage
import org.schabi.newpipe.channelpage.AppChannelHost
import org.schabi.newpipe.core.AppServices
import org.schabi.newpipe.error.ReCaptchaActivity
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.services.youtube.extractors.YoutubeStreamExtractor
import org.schabi.newpipe.homepage.AppHomeHost
import org.schabi.newpipe.ktx.hasAssignableCause
import org.schabi.newpipe.librarypage.AppLibraryHost
import org.schabi.newpipe.localization.CountryLocationManager
import org.schabi.newpipe.newui.AppSubscriptionFeed
import org.schabi.newpipe.newui.AppVideoActions
import org.schabi.newpipe.player.AppUpNextHost
import org.schabi.newpipe.searchpage.AppSearchHost
import org.schabi.newpipe.settings.NewPipeSettings
import org.schabi.newpipe.subscriptionspage.AppSubscriptionsHost
import org.schabi.newpipe.util.BridgeStateSaverInitializer
import org.schabi.newpipe.util.InfoCache
import org.schabi.newpipe.util.Localization
import org.schabi.newpipe.util.ServiceHelper
import org.schabi.newpipe.util.StateSaver
import org.schabi.newpipe.util.image.ImageStrategy
import org.schabi.newpipe.util.image.PreferredImageQuality
import org.schabi.newpipe.util.image.YoutubeThumbnailCacheInterceptor
import org.schabi.newpipe.util.potoken.PoTokenProviderImpl
import org.schabi.newpipe.videopage.AppVideoPageHost
import org.schabi.newpipe.youtubeaccount.YoutubeAccounts

/*
 * Copyright (C) Hans-Christoph Steiner 2016 <hans@eds.org>
 * App.kt is part of NewPipe.
 *
 * NewPipe is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * NewPipe is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with NewPipe.  If not, see <http://www.gnu.org/licenses/>.
 */
open class App :
    Application(),
    SingletonImageLoader.Factory {
    var isFirstRun = false
        private set
    var notificationsRequested = false
        private set

    val services by lazy { AppServices(this) }

    fun setNotificationsRequested() {
        notificationsRequested = true
    }

    override fun attachBaseContext(base: Context?) {
        super.attachBaseContext(base)
        initACRA()
    }

    override fun onCreate() {
        super.onCreate()

        instance = this

        if (ProcessPhoenix.isPhoenixProcess(this)) {
            Log.i(TAG, "This is a phoenix process! Aborting initialization of App[onCreate]")
            return
        }

        // check if the last used preference version is set
        // to determine whether this is the first app run
        val lastUsedPrefVersion =
            PreferenceManager
                .getDefaultSharedPreferences(this)
                .getInt(getString(R.string.last_used_preferences_version), -1)
        isFirstRun = lastUsedPrefVersion == -1

        // Initialize settings first because other initializations can use its values
        NewPipeSettings.initSettings(this)

        NewPipe.init(
            getDownloader(),
            Localization.getPreferredLocalization(this),
            Localization.getPreferredContentCountry(this)
        )
        CountryLocationManager.syncFromPreferences(this)
        Localization.initPrettyTime(Localization.resolvePrettyTime())

        BridgeStateSaverInitializer.init(this)
        StateSaver.init(this)
        initNotificationChannels()

        ServiceHelper.initServices(this)

        // Initialize image loader
        val prefs = PreferenceManager.getDefaultSharedPreferences(this)
        ImageStrategy.setPreferredImageQuality(
            PreferredImageQuality.fromPreferenceKey(
                this,
                prefs.getString(
                    getString(R.string.image_quality_key),
                    getString(R.string.image_quality_default)
                )
            )
        )

        configureRxJavaErrorHandler()

        YoutubeStreamExtractor.setPoTokenProvider(PoTokenProviderImpl)
        // Before anything is extracted, as it says who the requests are made as
        YoutubeAccounts.install(this)
        val youtubeRemoteConfig = createYoutubeRemoteConfigUpdater()
        // Before anything is extracted, as it says which versions to use. It does not use the
        // network.
        youtubeRemoteConfig.applyKept()
        updateYoutubeRemoteConfig(youtubeRemoteConfig)
        warmUpYoutube()
        watchNetwork()

        VideoPage.install(AppVideoPageHost(this))
        Search.install(AppSearchHost(this))
        val videoActions = AppVideoActions(this)
        val subscriptionFeed = AppSubscriptionFeed(this)
        Home.install(AppHomeHost(this, videoActions, subscriptionFeed))
        Library.install(AppLibraryHost(this, videoActions))
        Subscriptions.install(AppSubscriptionsHost(this, videoActions, subscriptionFeed))
        ChannelPage.install(AppChannelHost(this, videoActions))
        UpNext.install(AppUpNextHost(this, videoActions))
    }

    override fun newImageLoader(context: Context): ImageLoader = ImageLoader
        .Builder(this)
        .allowRgb565(getSystemService<ActivityManager>()!!.isLowRamDevice)
        // List thumbnails are loaded while RecyclerViews are scrolling. A global crossfade
        // makes every recycled holder animate and adds unnecessary invalidations. Detail/player
        // requests opt in where the transition is useful.
        .crossfade(false)
        // Images get their own disk cache and a cache-less HTTP client: in the shared 32 MiB
        // HTTP cache their traffic kept evicting the extractor's pages and player files, which
        // showed up as slower video opens after scrolling image-heavy lists.
        .diskCache(
            DiskCache.Builder()
                .directory(cacheDir.resolve("image_cache").absolutePath.toPath())
                .maxSizeBytes(IMAGE_DISK_CACHE_BYTES)
                .build()
        )
        .components {
            add(YoutubeThumbnailCacheInterceptor())
            add(
                OkHttpNetworkFetcherFactory(
                    callFactory = DownloaderImpl.getInstance().client.newBuilder().cache(null).build()
                )
            )
        }.build()

    private fun createYoutubeRemoteConfigUpdater(): YoutubeRemoteConfigUpdater {
        val preferences = getSharedPreferences(YOUTUBE_REMOTE_CONFIG_PREFERENCES, MODE_PRIVATE)
        return YoutubeRemoteConfigUpdater(
            storage = object : YoutubeRemoteConfigUpdater.Storage {
                override fun loadDocument() = preferences.getString(KEY_DOCUMENT, null)
                override fun saveDocument(document: String) = preferences.edit().putString(KEY_DOCUMENT, document).apply()
                override fun clearDocument() = preferences.edit().remove(KEY_DOCUMENT).apply()
                override fun loadCheckedAt() = preferences.getLong(KEY_CHECKED_AT, 0)
                override fun saveCheckedAt(millis: Long) = preferences.edit().putLong(KEY_CHECKED_AT, millis).apply()
            },
            url = BuildConfig.YOUTUBE_REMOTE_CONFIG_URL,
            minimumIntervalMillis = YOUTUBE_REMOTE_CONFIG_INTERVAL_MILLIS,
            now = System::currentTimeMillis,
            fetch = { url ->
                YoutubeRemoteConfigUpdater.download(DownloaderImpl.getInstance().client, url)
            },
            apply = ServiceList.YouTube::applyRemoteConfig,
            onProblem = { message, problem -> Log.w(TAG, message, problem) }
        )
    }

    /** Looks in the background for a newer document, which the extractor uses from then on. */
    private fun updateYoutubeRemoteConfig(updater: YoutubeRemoteConfigUpdater) {
        thread(name = "YouTubeRemoteConfig", isDaemon = true) {
            updater.fetchNewer()
        }
    }

    /**
     * Fetches in the background what the first YouTube video would otherwise have to fetch before
     * it can be requested, and opens the connections it will use, so that it is not slower to start
     * than the following ones. Extractions do not depend on it and fetch what is missing
     * themselves if it fails, so a failure is only logged.
     */
    private fun warmUpYoutube() {
        thread(name = "YouTubeWarmUp", isDaemon = true) { warmUpYoutubeNow() }
    }

    private fun warmUpYoutubeNow() {
        try {
            ServiceList.YouTube.warmUp()
        } catch (e: Exception) {
            Log.w(TAG, "Could not warm up the YouTube extractor", e)
        }
    }

    /**
     * Drops what was kept for the old network when the device changes network, which includes a VPN
     * being switched on or off or moved to another server: the connections that are pooled would
     * hang until they time out, the extractor's visitor data and its choice of clients came from the
     * old address, and the links of the streams only work from the address that asked for them. The
     * connections of the new network are then opened in advance, as at launch.
     */
    private fun watchNetwork() {
        NetworkChangeWatcher(this) {
            thread(name = "NetworkChange", isDaemon = true) {
                DownloaderImpl.getInstance().client.connectionPool.evictAll()
                ServiceList.YouTube.onNetworkChanged()
                VideoPage.onNetworkChanged()
                InfoCache.getInstance().clearCache()
                warmUpYoutubeNow()
            }
        }.start()
    }

    protected open fun getDownloader(): Downloader {
        // Keeps static assets such as the JavaScript player files, pages and feeds across
        // launches; the InnerTube JSON, which is POSTed, bypasses it.
        val downloader = DownloaderImpl.init(
            OkHttpClient.Builder().cache(DownloaderImpl.createCache(cacheDir))
        )
        setCookiesToDownloader(downloader)
        return downloader
    }

    protected fun setCookiesToDownloader(downloader: DownloaderImpl) {
        // The cookies live in their own, unbacked-up file (see ReCaptchaActivity); a set left in
        // the formerly used default preferences is moved over once, so a solved challenge keeps
        // counting for existing users.
        val prefs = getSharedPreferences(ReCaptchaActivity.RECAPTCHA_COOKIES_FILE, Context.MODE_PRIVATE)
        val defaultPrefs = PreferenceManager.getDefaultSharedPreferences(this)
        val key = getString(R.string.recaptcha_cookies_key)
        var cookies = prefs.getString(key, null)?.takeIf { it.isNotEmpty() }
        if (cookies == null) {
            val oldCookies = defaultPrefs.getString(key, null)?.takeIf { it.isNotEmpty() }
            if (oldCookies != null) {
                prefs.edit().putString(key, oldCookies).apply()
                cookies = oldCookies
            }
            defaultPrefs.edit().remove(key).apply()
        }
        downloader.setCookie(ReCaptchaActivity.RECAPTCHA_COOKIES_KEY, cookies)
        downloader.updateYoutubeRestrictedModeCookies(this)
    }

    private fun configureRxJavaErrorHandler() {
        // https://github.com/ReactiveX/RxJava/wiki/What's-different-in-2.0#error-handling
        RxJavaPlugins.setErrorHandler(
            object : Consumer<Throwable> {
                override fun accept(throwable: Throwable) {
                    Log.e(TAG, "RxJavaPlugins.ErrorHandler called with -> : throwable = [${throwable.javaClass.getName()}]")

                    // As UndeliverableException is a wrapper,
                    // get the cause of it to get the "real" exception
                    val actualThrowable = (throwable as? UndeliverableException)?.cause ?: throwable

                    val errors = (actualThrowable as? CompositeException)?.exceptions ?: listOf(actualThrowable)

                    for (error in errors) {
                        if (isThrowableIgnored(error)) {
                            return
                        }
                        if (isThrowableCritical(error)) {
                            reportException(error)
                            return
                        }
                    }

                    // Out-of-lifecycle exceptions should only be reported if a debug user wishes so,
                    // When exception is not reported, log it
                    if (isDisposedRxExceptionsReported()) {
                        reportException(actualThrowable)
                    } else {
                        Log.e(TAG, "RxJavaPlugin: Undeliverable Exception received: ", actualThrowable)
                    }
                }

                fun isThrowableIgnored(throwable: Throwable): Boolean {
                    // Don't crash the application over a simple network problem
                    return throwable // network api cancellation
                        .hasAssignableCause(
                            IOException::class.java,
                            SocketException::class.java, // blocking code disposed
                            InterruptedException::class.java,
                            InterruptedIOException::class.java
                        )
                }

                fun isThrowableCritical(throwable: Throwable): Boolean {
                    // Though these exceptions cannot be ignored
                    return throwable
                        .hasAssignableCause(
                            // bug in app
                            NullPointerException::class.java,
                            IllegalArgumentException::class.java,
                            OnErrorNotImplementedException::class.java,
                            MissingBackpressureException::class.java,
                            // bug in operator
                            IllegalStateException::class.java
                        )
                }

                fun reportException(throwable: Throwable) {
                    // Throw uncaught exception that will trigger the report system
                    Thread
                        .currentThread()
                        .uncaughtExceptionHandler
                        .uncaughtException(Thread.currentThread(), throwable)
                }
            }
        )
    }

    /**
     * Called in [.attachBaseContext] after calling the `super` method.
     * Should be overridden if MultiDex is enabled, since it has to be initialized before ACRA.
     */
    protected fun initACRA() {
        if (isACRASenderServiceProcess()) {
            return
        }

        val acraConfig =
            CoreConfigurationBuilder()
                .withBuildConfigClass(BuildConfig::class.java)
        init(this, acraConfig)
    }

    private fun initNotificationChannels() {
        // Keep the importance below DEFAULT to avoid making noise on every notification update for
        // the main and update channels
        val mainChannel =
            NotificationChannelCompat
                .Builder(
                    getString(R.string.notification_channel_id),
                    NotificationManagerCompat.IMPORTANCE_LOW
                ).setName(getString(R.string.notification_channel_name))
                .setDescription(getString(R.string.notification_channel_description))
                .build()
        val hashChannel =
            NotificationChannelCompat
                .Builder(
                    getString(R.string.hash_channel_id),
                    NotificationManagerCompat.IMPORTANCE_HIGH
                ).setName(getString(R.string.hash_channel_name))
                .setDescription(getString(R.string.hash_channel_description))
                .build()
        val errorReportChannel =
            NotificationChannelCompat
                .Builder(
                    getString(R.string.error_report_channel_id),
                    NotificationManagerCompat.IMPORTANCE_LOW
                ).setName(getString(R.string.error_report_channel_name))
                .setDescription(getString(R.string.error_report_channel_description))
                .build()
        val newStreamChannel =
            NotificationChannelCompat
                .Builder(
                    getString(R.string.streams_notification_channel_id),
                    NotificationManagerCompat.IMPORTANCE_DEFAULT
                ).setName(getString(R.string.streams_notification_channel_name))
                .setDescription(getString(R.string.streams_notification_channel_description))
                .build()

        val channels = listOf(mainChannel, hashChannel, errorReportChannel, newStreamChannel)

        val manager = NotificationManagerCompat.from(this)
        manager.createNotificationChannelsCompat(channels)
        // CleanPipe has no update checker; remove the channel older installs created for it.
        manager.deleteNotificationChannel(LEGACY_APP_UPDATE_CHANNEL_ID)
    }

    protected open fun isDisposedRxExceptionsReported(): Boolean = false

    companion object {
        const val PACKAGE_NAME: String = BuildConfig.APPLICATION_ID
        private val TAG = App::class.java.toString()
        private const val LEGACY_APP_UPDATE_CHANNEL_ID = "newpipeAppUpdate"

        // Kept apart from the settings, which can be exported
        private const val YOUTUBE_REMOTE_CONFIG_PREFERENCES = "youtube_remote_config"
        private const val KEY_DOCUMENT = "document"
        private const val KEY_CHECKED_AT = "checked_at"
        private const val YOUTUBE_REMOTE_CONFIG_INTERVAL_MILLIS = 6 * 60 * 60 * 1000L
        private const val IMAGE_DISK_CACHE_BYTES = 128L * 1024 * 1024

        @JvmStatic
        lateinit var instance: App
            private set
    }
}
