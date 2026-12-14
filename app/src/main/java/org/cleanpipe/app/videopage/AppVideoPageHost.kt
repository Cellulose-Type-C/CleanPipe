package org.cleanpipe.app.videopage

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.content.edit
import androidx.fragment.app.FragmentActivity
import androidx.preference.PreferenceManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import okhttp3.OkHttpClient
import org.cleanpipe.app.App
import org.cleanpipe.app.DownloaderImpl
import org.cleanpipe.app.MainActivity
import org.cleanpipe.app.R
import org.cleanpipe.app.core.AppServices
import org.cleanpipe.app.core.playback.Media3Playback
import org.cleanpipe.app.database.stream.model.StreamEntity
import org.cleanpipe.app.download.DownloadDialogLauncher
import org.cleanpipe.app.error.ReCaptchaActivity
import org.cleanpipe.app.liked.LikedVideosStore
import org.cleanpipe.app.local.dialog.AddToPlaylistSheet
import org.cleanpipe.app.local.feed.notifications.NotificationHelper
import org.cleanpipe.app.localization.ChannelCountryResolver
import org.cleanpipe.app.localization.CountryLocationManager
import org.cleanpipe.app.playmode.PlayerHelper
import org.cleanpipe.app.util.ListHelper
import org.cleanpipe.app.util.NavigationHelper
import org.cleanpipe.app.util.ThemeHelper
import org.cleanpipe.app.youtubeaccount.YoutubeAccounts
import org.cleanpipe.app.youtubeaccount.YoutubeLoginActivity
import org.cleanpipe.extractor.exceptions.ReCaptchaException
import org.cleanpipe.extractor.stream.StreamInfo
import org.cleanpipe.extractor.stream.StreamInfoItem
import org.cleanpipe.ui.CountryFilterMode
import org.cleanpipe.videopage.ChannelSubscription
import org.cleanpipe.videopage.PageTheme
import org.cleanpipe.videopage.ReactionGateway
import org.cleanpipe.videopage.SubscriptionGateway
import org.cleanpipe.videopage.VideoPageHost
import org.cleanpipe.videopage.VideoPagePlayback
import org.cleanpipe.videopage.VideoPagePreferences
import org.cleanpipe.videopage.WatchHistoryGateway

/**
 * Plugs the app's storage, settings and screens into the new video page. This is the only place
 * where the page and the old code meet.
 */
class AppVideoPageHost(context: Context) : VideoPageHost {
    private val app = context.applicationContext
    private val services = (app as App).services
    private val metadata = services.metadata

    override val context: Context get() = app
    override val httpClient: OkHttpClient get() = DownloaderImpl.getInstance()!!.client
    override val userAgent: String = DownloaderImpl.USER_AGENT
    override val notificationSmallIcon: Int = R.drawable.ic_newpipe_triangle_white

    override val preferences: VideoPagePreferences = Preferences(app)
    override val subscriptions: SubscriptionGateway = Subscriptions(app, services)
    override val history: WatchHistoryGateway = History(services)

    // Loaded on first use: the reactions file is parsed on the thread that touches it, and
    // the host is built inside App.onCreate, where that would otherwise sit on the main one.
    override val reactions: ReactionGateway by lazy { LikedVideosStore.get(app) }

    // One metadata cache with the rest of the app: what the share router fetched for playback is
    // not fetched again here, and what the page fetches serves the old screens too.
    override suspend fun loadStreamInfoAsync(serviceId: Int, url: String, forceRefresh: Boolean): StreamInfo = metadata.getStreamInfo(serviceId, url, forceRefresh)

    override suspend fun filterRelatedForCountry(items: List<StreamInfoItem>): List<StreamInfoItem> {
        val state = CountryLocationManager.getInstance(app).countryState.value
        if (state.mode == CountryFilterMode.STANDARD || items.isEmpty()) return items
        return ChannelCountryResolver.getInstance(app)
            .filterAndRankStreamItems(items, state.effectiveCode, state.mode)
            .items
    }

    override fun mainScreenIntent(context: Context): Intent = Intent(context, MainActivity::class.java)

    override fun openChannel(activity: Activity, serviceId: Int, url: String, name: String) {
        NavigationHelper.openChannelFragmentUsingIntent(activity, serviceId, url, name)
    }

    override fun openDownloadDialog(activity: FragmentActivity, info: StreamInfo) {
        DownloadDialogLauncher.show(activity, info.serviceId, info.url)
    }

    override fun openAddToPlaylist(activity: FragmentActivity, info: StreamInfo) {
        AddToPlaylistSheet.show(activity, listOf(StreamEntity(info)))
    }

    override fun playInPlayMode(activity: Activity, info: StreamInfo) {
        Media3Playback.playAudio(activity, info)
        activity.startActivity(NavigationHelper.getPlayModeActivityIntent(activity))
    }

    override fun enqueueInPlayMode(info: StreamInfo): Boolean {
        return Media3Playback.enqueue(info)
    }

    override fun openInPopup(activity: Activity, info: StreamInfo) {
        org.cleanpipe.videopage.VideoPopup.openFromPage(activity, info)
    }

    override fun isBackgroundPlaybackActive(): Boolean = Media3Playback.isAudioActivelyPlaying()

    override fun isPlayModeActive(): Boolean = Media3Playback.isAudioActive()

    override fun onPlaybackStarting(context: Context) {
        // Media3 owns audio focus and the only playback service. There is no second engine to stop.
    }

    // An account gets past the check for bots, and there is one to offer only for YouTube
    override val canOfferSignIn: Boolean
        get() = !YoutubeAccounts.manager.isSignedIn

    override fun openSignIn(activity: Activity) {
        activity.startActivity(Intent(activity, YoutubeLoginActivity::class.java))
    }

    override fun handleLoadError(activity: Activity, error: Throwable, serviceId: Int, url: String): Boolean {
        if (error !is ReCaptchaException) return false
        Toast.makeText(activity, R.string.recaptcha_request_toast, Toast.LENGTH_LONG).show()
        activity.startActivity(
            Intent(activity, ReCaptchaActivity::class.java)
                .putExtra(ReCaptchaActivity.RECAPTCHA_URL_EXTRA, error.url)
        )
        return true
    }

    private class Preferences(private val context: Context) : VideoPagePreferences {
        private val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        private fun key(id: Int) = context.getString(id)

        override val theme: PageTheme
            get() = when (ThemeHelper.getThemeForService(context, -1)) {
                R.style.LightTheme -> PageTheme.LIGHT
                R.style.BlackTheme -> PageTheme.BLACK
                else -> PageTheme.DARK
            }

        override val seekStepMs: Long
            get() = prefs.getString(key(R.string.seek_duration_key), key(R.string.seek_duration_default_value))
                ?.toLongOrNull() ?: DEFAULT_SEEK_STEP_MS

        override fun preferredResolution(): String? = ListHelper.getPreferredResolution(context)

        override val preferredVideoFormat: String?
            get() = when (prefs.getString(key(R.string.default_video_format_key), key(R.string.default_video_format_value))) {
                key(R.string.video_mp4_key) -> "mp4"
                key(R.string.video_webm_key) -> "webm"
                else -> null
            }

        override val showHigherResolutions: Boolean
            get() = prefs.getBoolean(key(R.string.show_higher_resolutions_key), false)

        override val preferOriginalAudio: Boolean
            get() = prefs.getBoolean(key(R.string.prefer_original_audio_key), true)

        override val preferDescriptiveAudio: Boolean
            get() = prefs.getBoolean(key(R.string.prefer_descriptive_audio_key), false)

        override val showComments: Boolean
            get() = prefs.getBoolean(key(R.string.show_comments_key), true)

        override val showRelated: Boolean
            get() = prefs.getBoolean(key(R.string.show_next_video_key), true)

        override fun autoplayOnOpen(): Boolean = PlayerHelper.isAutoplayAllowedByUser(context)

        override var autoplayNext: Boolean
            get() = prefs.getBoolean(key(R.string.autoplay_next_video_key), false)
            set(value) = prefs.edit { putBoolean(key(R.string.autoplay_next_video_key), value) }

        override val showAgeRestrictedContent: Boolean
            get() = prefs.getBoolean(key(R.string.show_age_restricted_content), false)

        override var playbackSpeed: Float
            get() = prefs.getFloat(key(R.string.playback_speed_key), 1f)
            set(value) = prefs.edit { putFloat(key(R.string.playback_speed_key), value) }

        override var captionsEnabled: Boolean
            get() = prefs.getBoolean(CAPTIONS_KEY, false)
            set(value) = prefs.edit { putBoolean(CAPTIONS_KEY, value) }

        override val sponsorBlockEnabled: Boolean
            get() = prefs.getBoolean(key(R.string.sponsorblock_enabled_key), true)

        override val sponsorBlockMode: org.cleanpipe.videopage.data.SponsorSkipMode
            get() = org.cleanpipe.videopage.data.SponsorSkipMode.fromKey(
                prefs.getString(
                    key(R.string.sponsorblock_mode_key),
                    key(R.string.sponsorblock_mode_default)
                )
            )

        override val sponsorBlockCategories: Set<String>
            get() {
                val defaults = context.resources
                    .getStringArray(R.array.sponsorblock_categories_default_values)
                    .toSet()
                return prefs.getStringSet(key(R.string.sponsorblock_categories_key), defaults)
                    ?: defaults
            }

        override val showMostReplayedHeatmap: Boolean
            get() = prefs.getBoolean(key(R.string.show_most_replayed_heatmap_key), true)

        override val showPaidPromotionBadge: Boolean
            get() = prefs.getBoolean(key(R.string.show_paid_promotion_badge_key), true)
    }

    private class Subscriptions(
        private val context: Context,
        services: AppServices
    ) : SubscriptionGateway {
        private val repository = services.subscriptions

        override val notificationsAvailable: Boolean
            get() = NotificationHelper.areNewStreamsNotificationsEnabled(context)

        override fun observe(serviceId: Int, channelUrl: String): Flow<ChannelSubscription?> = repository.observeChannel(serviceId, channelUrl).map {
            it?.let { record -> ChannelSubscription(record.notificationsEnabled) }
        }

        override suspend fun subscribe(info: StreamInfo) = repository.subscribe(info)

        override suspend fun unsubscribe(serviceId: Int, channelUrl: String) = repository.unsubscribe(serviceId, channelUrl)

        override suspend fun setNotificationsEnabled(serviceId: Int, channelUrl: String, enabled: Boolean) = repository.setNotificationsEnabled(serviceId, channelUrl, enabled)
    }

    private class History(services: AppServices) : WatchHistoryGateway {
        private val repository = services.history

        override suspend fun resumePositionMs(info: StreamInfo): Long? = repository.resumePositionMs(info)

        override suspend fun saveProgress(info: StreamInfo, positionMs: Long) = repository.saveProgress(info, positionMs)

        override suspend fun markViewed(info: StreamInfo) = repository.markViewed(info, inPlayMode = false)

        override suspend fun markViewed(info: StreamInfo, inPlayMode: Boolean) = repository.markViewed(info, inPlayMode = inPlayMode)
    }

    private companion object {
        const val DEFAULT_SEEK_STEP_MS = 10_000L
        const val CAPTIONS_KEY = "videopage_captions_enabled"
    }
}
