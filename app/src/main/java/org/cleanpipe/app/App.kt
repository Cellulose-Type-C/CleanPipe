package org.cleanpipe.app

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
import java.io.IOException
import java.io.InterruptedIOException
import java.net.SocketException
import kotlin.concurrent.thread
import okhttp3.OkHttpClient
import okio.Path.Companion.toPath
import org.cleanpipe.app.channelpage.AppChannelHost
import org.cleanpipe.app.core.AppServices
import org.cleanpipe.app.error.CrashHandler
import org.cleanpipe.app.error.ReCaptchaActivity
import org.cleanpipe.app.homepage.AppHomeHost
import org.cleanpipe.app.ktx.hasAssignableCause
import org.cleanpipe.app.librarypage.AppLibraryHost
import org.cleanpipe.app.localization.CountryLocationManager
import org.cleanpipe.app.newui.AppSubscriptionFeed
import org.cleanpipe.app.newui.AppVideoActions
import org.cleanpipe.app.playmode.AppUpNextHost
import org.cleanpipe.app.searchpage.AppSearchHost
import org.cleanpipe.app.settings.NewPipeSettings
import org.cleanpipe.app.subscriptionspage.AppSubscriptionsHost
import org.cleanpipe.app.util.InfoCache
import org.cleanpipe.app.util.Localization
import org.cleanpipe.app.util.ServiceHelper
import org.cleanpipe.app.util.image.ImageStrategy
import org.cleanpipe.app.util.image.PreferredImageQuality
import org.cleanpipe.app.util.image.YoutubeThumbnailCacheInterceptor
import org.cleanpipe.app.util.potoken.PoTokenProviderImpl
import org.cleanpipe.app.videopage.AppVideoPageHost
import org.cleanpipe.app.youtubeaccount.YoutubeAccounts
import org.cleanpipe.channel.ChannelPage
import org.cleanpipe.extractor.NewPipe
import org.cleanpipe.extractor.ServiceList
import org.cleanpipe.extractor.downloader.Downloader
import org.cleanpipe.extractor.services.youtube.extractors.YoutubeStreamExtractor
import org.cleanpipe.home.Home
import org.cleanpipe.library.Library
import org.cleanpipe.search.Search
import org.cleanpipe.subscriptions.Subscriptions
import org.cleanpipe.ui.theme.ColorfulMode
import org.cleanpipe.upnext.UpNext
import org.cleanpipe.videopage.VideoPage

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
        CrashHandler.install(this)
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

        initNotificationChannels()

        ServiceHelper.initServices(this)

        // Initialize image loader
        val prefs = PreferenceManager.getDefaultSharedPreferences(this)
        ColorfulMode.setEnabled(prefs.getBoolean(getString(R.string.colorful_mode_key), false))
        ColorfulMode.setStyleKey(
            prefs.getString(
                getString(R.string.colorful_mode_style_key),
                getString(R.string.colorful_mode_style_default)
            )
        )
        ColorfulMode.setIntensityKey(
            prefs.getString(
                getString(R.string.colorful_mode_intensity_key),
                getString(R.string.colorful_mode_intensity_default)
            )
        )
        ColorfulMode.setVideoGlowEnabled(prefs.getBoolean(getString(R.string.colorful_mode_video_glow_key), true))
        ColorfulMode.setTabBackgroundEnabled(prefs.getBoolean(getString(R.string.colorful_mode_tab_bg_key), true))
        ColorfulMode.setSurfaceTintEnabled(prefs.getBoolean(getString(R.string.colorful_mode_surface_tint_key), true))
        ImageStrategy.setPreferredImageQuality(
            PreferredImageQuality.fromPreferenceKey(
                this,
                prefs.getString(
                    getString(R.string.image_quality_key),
                    getString(R.string.image_quality_default)
                )
            )
        )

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
        // Smoothly fade in images loaded from disk/network; Coil skips crossfade automatically
        // for memory-cache hits so fast list scrolling remains zero-overhead.
        .crossfade(180)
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
            apply = { json, signature -> ServiceList.YouTube.applyRemoteConfig(json, signature) },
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
        // The cookies live encrypted in their own, unbacked-up file (see ReCaptchaActivity);
        // a set left in the formerly used default preferences is moved over once, so a solved
        // challenge keeps counting for existing users.
        val defaultPrefs = PreferenceManager.getDefaultSharedPreferences(this)
        val key = getString(R.string.recaptcha_cookies_key)
        var cookies = ReCaptchaActivity.loadCookies(this)
        if (cookies == null) {
            val oldCookies = defaultPrefs.getString(key, null)?.takeIf { it.isNotEmpty() }
            if (oldCookies != null) {
                ReCaptchaActivity.saveCookies(this, oldCookies)
                cookies = oldCookies
            }
            defaultPrefs.edit().remove(key).apply()
        }
        downloader.setCookie(ReCaptchaActivity.RECAPTCHA_COOKIES_KEY, cookies)
        downloader.updateYoutubeRestrictedModeCookies(this)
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
