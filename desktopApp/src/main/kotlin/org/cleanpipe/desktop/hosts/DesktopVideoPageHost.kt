package org.cleanpipe.desktop.hosts

import kotlinx.coroutines.flow.Flow
import okhttp3.OkHttpClient
import org.cleanpipe.desktop.account.DesktopYoutubeAccountManager
import org.cleanpipe.desktop.data.DesktopChannelCountryResolver
import org.cleanpipe.desktop.data.DesktopCountryLocationManager
import org.cleanpipe.desktop.data.DesktopDatabase
import org.cleanpipe.desktop.data.DesktopMetadataCache
import org.cleanpipe.desktop.data.DesktopSettingsStore
import org.cleanpipe.desktop.data.toVideoItem
import org.cleanpipe.desktop.data.toVideoRequest
import org.cleanpipe.desktop.downloads.DesktopDownloadManager
import org.cleanpipe.desktop.network.DesktopDownloader
import org.cleanpipe.desktop.ui.DesktopNavigator
import org.cleanpipe.desktop.ui.DesktopRoute
import org.cleanpipe.ui.CountryFilterMode
import org.cleanpipe.ui.platform.PlatformActivity
import org.cleanpipe.ui.platform.PlatformContext
import org.cleanpipe.ui.platform.PlatformFragmentActivity
import org.cleanpipe.ui.platform.PlatformIntent
import org.cleanpipe.videopage.ChannelSubscription
import org.cleanpipe.videopage.PageTheme
import org.cleanpipe.videopage.ReactionGateway
import org.cleanpipe.videopage.SubscriptionGateway
import org.cleanpipe.videopage.VideoPage
import org.cleanpipe.videopage.VideoPageHost
import org.cleanpipe.videopage.VideoPagePreferences
import org.cleanpipe.videopage.VideoReaction
import org.cleanpipe.videopage.WatchHistoryGateway
import org.cleanpipe.videopage.playback.PlaybackEngine
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem

internal class DesktopVideoPageHost(
    override val context: PlatformContext,
    private val settings: DesktopSettingsStore,
    private val db: DesktopDatabase,
    private val metadata: DesktopMetadataCache,
    private val downloads: DesktopDownloadManager,
    private val accounts: DesktopYoutubeAccountManager,
    private val navigator: DesktopNavigator,
    private val playMode: DesktopPlayModeController,
    private val countryManager: DesktopCountryLocationManager,
    private val channelCountries: DesktopChannelCountryResolver
) : VideoPageHost {

    override val httpClient: OkHttpClient get() = DesktopDownloader.client
    override val userAgent: String get() = DesktopDownloader.USER_AGENT
    override val notificationSmallIcon: Int = 0

    override suspend fun loadStreamInfoAsync(serviceId: Int, url: String, forceRefresh: Boolean): StreamInfo =
        metadata.getStreamInfo(serviceId, url, forceRefresh)

    override suspend fun filterRelatedForCountry(items: List<StreamInfoItem>): List<StreamInfoItem> {
        val state = countryManager.countryState.value
        if (state.mode == CountryFilterMode.STANDARD || items.isEmpty()) return items
        return channelCountries.filterAndRankStreamItems(items, state.effectiveCode, state.mode).items
    }

    override val preferences: VideoPagePreferences = object : VideoPagePreferences {
        override val theme: PageTheme get() = settings.pageTheme
        override val seekStepMs: Long get() = settings.current.seekStepMs
        override fun preferredResolution(): String? = settings.current.preferredResolution
        override val preferredVideoFormat: String? get() = settings.current.preferredVideoFormat
        override val showHigherResolutions: Boolean get() = settings.current.showHigherResolutions
        override val showComments: Boolean get() = settings.current.showComments
        override val showRelated: Boolean get() = settings.current.showRelated
        override fun autoplayOnOpen(): Boolean = settings.current.autoplayOnOpen
        override var autoplayNext: Boolean
            get() = settings.current.autoplayNext
            set(value) = settings.update { it.copy(autoplayNext = value) }
        override val showAgeRestrictedContent: Boolean get() = settings.current.showAgeRestrictedContent
        override var playbackSpeed: Float
            get() = settings.current.playbackSpeed
            set(value) = settings.update { it.copy(playbackSpeed = value) }
        override var captionsEnabled: Boolean
            get() = settings.current.captionsEnabled
            set(value) = settings.update { it.copy(captionsEnabled = value) }
    }

    override val subscriptions: SubscriptionGateway = object : SubscriptionGateway {
        override val notificationsAvailable: Boolean = true

        override fun observe(serviceId: Int, channelUrl: String): Flow<ChannelSubscription?> =
            db.observeSubscription(serviceId, channelUrl)

        override suspend fun subscribe(info: StreamInfo) {
            val avatar = info.uploaderAvatars.firstOrNull()?.url
            db.upsertSubscription(
                serviceId = info.serviceId,
                url = info.channelUrl,
                name = info.channelName,
                avatarUrl = avatar,
                subscriberCount = info.uploaderSubscriberCount
            )
        }

        override suspend fun unsubscribe(serviceId: Int, channelUrl: String) {
            db.unsubscribe(serviceId, channelUrl)
        }

        override suspend fun setNotificationsEnabled(serviceId: Int, channelUrl: String, enabled: Boolean) {
            db.setSubscriptionNotifications(serviceId, channelUrl, enabled)
        }
    }

    override val history: WatchHistoryGateway = object : WatchHistoryGateway {
        override suspend fun resumePositionMs(info: StreamInfo): Long? {
            if (!settings.current.keepWatchHistory || !settings.current.resumePlayback) return null
            val ms = db.getProgressMs(info.serviceId, info.url) ?: return null
            return ms.takeIf { it > 1_000L }
        }

        override suspend fun saveProgress(info: StreamInfo, positionMs: Long) {
            if (settings.current.keepWatchHistory && settings.current.resumePlayback) {
                db.saveProgress(info, positionMs)
            }
        }

        override suspend fun markViewed(info: StreamInfo) {
            markViewed(info, inPlayMode = false)
        }

        override suspend fun markViewed(info: StreamInfo, inPlayMode: Boolean) {
            if (settings.current.keepWatchHistory) {
                db.markViewed(info.serviceId, info.url, info = info, inPlayMode = inPlayMode)
            }
        }
    }

    override val reactions: ReactionGateway = object : ReactionGateway {
        override fun observe(serviceId: Int, url: String): Flow<VideoReaction> =
            db.observeReaction(serviceId, url)

        override fun set(serviceId: Int, url: String, reaction: VideoReaction) {
            db.setReaction(serviceId, url, reaction)
        }
    }

    override fun mainScreenIntent(context: PlatformContext): PlatformIntent = PlatformIntent(VideoPage.ACTION_SHOW_PAGE)

    override fun openChannel(activity: PlatformActivity, serviceId: Int, url: String, name: String) {
        navigator.push(DesktopRoute.Channel(serviceId, url, name))
    }

    override fun openDownloadDialog(activity: PlatformFragmentActivity, info: StreamInfo) {
        downloads.openSetup(info)
    }

    override fun openAddToPlaylist(activity: PlatformFragmentActivity, info: StreamInfo) {
        navigator.addToPlaylistTarget = info.toVideoItem()
    }

    override fun playInPlayMode(activity: PlatformActivity, info: StreamInfo) {
        playMode.playFromInfo(context, info)
        navigator.showPlayMode = true
    }

    override fun enqueueInPlayMode(info: StreamInfo): Boolean {
        val req = info.toVideoItem().toVideoRequest()
        return PlaybackEngine.enqueueShared(req, info)
    }

    override fun openInPopup(activity: PlatformActivity, info: StreamInfo) {
        VideoPage.open(context, info.toVideoItem().toVideoRequest())
    }

    override fun isBackgroundPlaybackActive(): Boolean {
        val snap = PlaybackEngine.queueSnapshot.value
        return snap.items.isNotEmpty() && snap.audioMode
    }

    override fun isPlayModeActive(): Boolean = isBackgroundPlaybackActive()

    override fun onPlaybackStarting(context: PlatformContext) {}

    override fun handleLoadError(activity: PlatformActivity, error: Throwable, serviceId: Int, url: String): Boolean {
        return false
    }

    override val canOfferSignIn: Boolean get() = !accounts.isSignedIn

    override fun openSignIn(activity: PlatformActivity) {
        navigator.showSignInDialog = true
    }

    private val StreamInfo.channelName: String
        get() = uploaderName.ifBlank { subChannelName.orEmpty() }
    private val StreamInfo.channelUrl: String
        get() = uploaderUrl.ifBlank { subChannelUrl.orEmpty() }
}
