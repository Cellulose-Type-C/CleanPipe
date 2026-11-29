package org.cleanpipe.desktop

import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import okhttp3.OkHttpClient
import okhttp3.Request
import org.cleanpipe.channel.ChannelPage
import org.cleanpipe.desktop.account.DesktopDiagnosticsLog
import org.cleanpipe.desktop.account.DesktopYoutubeAccountManager
import org.cleanpipe.desktop.data.DesktopChannelCountryResolver
import org.cleanpipe.desktop.data.DesktopCountryLocationManager
import org.cleanpipe.desktop.data.DesktopDatabase
import org.cleanpipe.desktop.data.DesktopMetadataCache
import org.cleanpipe.desktop.data.DesktopPaths
import org.cleanpipe.desktop.data.DesktopSettingsStore
import org.cleanpipe.desktop.data.DesktopSubscriptionFeed
import org.cleanpipe.desktop.downloads.DesktopDownloadManager
import org.cleanpipe.desktop.hosts.DesktopChannelHost
import org.cleanpipe.desktop.hosts.DesktopHomeHost
import org.cleanpipe.desktop.hosts.DesktopLibraryHost
import org.cleanpipe.desktop.hosts.DesktopPlayModeController
import org.cleanpipe.desktop.hosts.DesktopSearchHost
import org.cleanpipe.desktop.hosts.DesktopSubscriptionsHost
import org.cleanpipe.desktop.hosts.DesktopUpNextHost
import org.cleanpipe.desktop.hosts.DesktopVideoActions
import org.cleanpipe.desktop.hosts.DesktopVideoPageHost
import org.cleanpipe.desktop.network.DesktopDownloader
import org.cleanpipe.desktop.network.DesktopFilePreprocessedPlayerStore
import org.cleanpipe.desktop.network.DesktopQuickJsRuntime
import org.cleanpipe.desktop.ui.DesktopNavigator
import org.cleanpipe.home.Home
import org.cleanpipe.library.Library
import org.cleanpipe.search.Search
import org.cleanpipe.subscriptions.Subscriptions
import org.cleanpipe.ui.platform.PlatformContext
import org.cleanpipe.upnext.UpNext
import org.cleanpipe.videopage.VideoPage
import org.cleanpipe.videopage.playback.PlaybackEngine
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization

internal class DesktopAppServices private constructor() {
    val settings = DesktopSettingsStore()
    val db = DesktopDatabase()
    val metadata = DesktopMetadataCache()
    val navigator = DesktopNavigator()

    private val preparingJs = AtomicBoolean(false)

    val accounts = DesktopYoutubeAccountManager(
        onAccountChanged = {
            ServiceList.YouTube.onAccountChanged()
            VideoPage.onAccountChanged()
            metadata.clearAll()
            prepareJavaScriptInBackground()
        }
    )

    val feed = DesktopSubscriptionFeed(db, settings, metadata)
    val downloads = DesktopDownloadManager(db, settings, metadata)
    val playMode = DesktopPlayModeController(PlatformContext.Default, db, metadata, navigator)
    val videoActions = DesktopVideoActions(PlatformContext.Default, db, metadata, downloads, navigator, playMode)
    val channelCountries = DesktopChannelCountryResolver(db)
    val countryManager = DesktopCountryLocationManager(settings) { clearCaches() }

    val homeHost = DesktopHomeHost(PlatformContext.Default, settings, db, videoActions, feed, navigator, countryManager, channelCountries)
    val searchHost = DesktopSearchHost(settings, db, accounts, videoActions, navigator, countryManager, channelCountries)
    val channelHost = DesktopChannelHost(settings, db, metadata, videoActions, navigator)
    val libraryHost = DesktopLibraryHost(settings, db, videoActions, navigator)
    val subscriptionsHost = DesktopSubscriptionsHost(PlatformContext.Default, settings, db, metadata, videoActions, feed, navigator)
    val upNextHost = DesktopUpNextHost(settings, db, videoActions, playMode, navigator)
    val videoPageHost = DesktopVideoPageHost(PlatformContext.Default, settings, db, metadata, downloads, accounts, navigator, playMode, countryManager, channelCountries)

    fun init() {
        val currentSettings = settings.current
        if (settings.consumeNeedsChannelCountryPurge()) {
            db.clearChannelCountryCache()
        }
        settings.applyImageQuality(currentSettings.imageQuality)
        val initialCountry = countryManager.countryState.value.effectiveCode
        NewPipe.init(
            DesktopDownloader,
            Localization.fromLocalizationCode(currentSettings.contentLanguage).orElse(Localization.DEFAULT),
            ContentCountry(initialCountry)
        )
        countryManager.syncFromSettings(clearCaches = false)
        DesktopDownloader.updateYoutubeRestrictedMode(currentSettings.youtubeRestrictedMode)

        accounts.load()
        val youtube = ServiceList.YouTube
        youtube.setJavaScriptRuntime(DesktopQuickJsRuntime())
        youtube.setPreprocessedPlayerStore(DesktopFilePreprocessedPlayerStore(DesktopPaths.playersCacheDir))
        youtube.setDiagnosticsListener { line -> DesktopDiagnosticsLog.add(line) }
        youtube.setAuthProvider(accounts)

        Home.install(homeHost)
        Search.install(searchHost)
        ChannelPage.install(channelHost)
        Library.install(libraryHost)
        Subscriptions.install(subscriptionsHost)
        UpNext.install(upNextHost)
        VideoPage.install(videoPageHost)

        warmUpInBackground()
    }

    fun clearCaches() {
        metadata.clearAll()
        VideoPage.onAccountChanged()
    }

    fun shutdown() {
        PlaybackEngine.release()
        db.close()
    }

    private fun warmUpInBackground() {
        thread(name = "DesktopWarmUp", isDaemon = true) {
            runCatching {
                val client = OkHttpClient.Builder()
                    .connectTimeout(10, TimeUnit.SECONDS)
                    .readTimeout(10, TimeUnit.SECONDS)
                    .build()
                client.newCall(Request.Builder().url("https://www.youtube.com/").head().build()).execute().close()
            }
            prepareJavaScriptInBackground()
        }
    }

    private fun prepareJavaScriptInBackground() {
        if (!accounts.isSignedIn || !preparingJs.compareAndSet(false, true)) return
        thread(name = "YouTubeJavaScriptPrepare", isDaemon = true) {
            try {
                ServiceList.YouTube.prepareJavaScriptPlayer()
            } catch (_: Throwable) {
            } finally {
                preparingJs.set(false)
            }
        }
    }

    companion object {
        val instance: DesktopAppServices by lazy { DesktopAppServices() }
    }
}
