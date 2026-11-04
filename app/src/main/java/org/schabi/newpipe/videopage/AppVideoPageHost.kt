package org.schabi.newpipe.videopage

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.content.edit
import androidx.fragment.app.FragmentActivity
import androidx.preference.PreferenceManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.reactive.asFlow
import kotlinx.coroutines.rx3.await
import kotlinx.coroutines.rx3.awaitSingleOrNull
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import org.cleanpipe.videopage.ChannelSubscription
import org.cleanpipe.videopage.PageTheme
import org.cleanpipe.videopage.ReactionGateway
import org.cleanpipe.videopage.SubscriptionGateway
import org.cleanpipe.videopage.VideoPageHost
import org.cleanpipe.videopage.VideoPagePreferences
import org.cleanpipe.videopage.WatchHistoryGateway
import org.schabi.newpipe.DownloaderImpl
import org.schabi.newpipe.MainActivity
import org.schabi.newpipe.R
import org.schabi.newpipe.database.stream.model.StreamEntity
import org.schabi.newpipe.database.subscription.NotificationMode
import org.schabi.newpipe.database.subscription.SubscriptionEntity
import org.schabi.newpipe.download.DownloadDialogLauncher
import org.schabi.newpipe.error.ReCaptchaActivity
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.liked.LikedVideosStore
import org.schabi.newpipe.local.dialog.PlaylistDialog
import org.schabi.newpipe.local.feed.notifications.NotificationHelper
import org.schabi.newpipe.local.history.HistoryRecordManager
import org.schabi.newpipe.local.subscription.SubscriptionManager
import org.schabi.newpipe.player.PlayerService
import org.schabi.newpipe.player.helper.PlayerHelper
import org.schabi.newpipe.player.helper.PlayerHolder
import org.schabi.newpipe.player.playqueue.SinglePlayQueue
import org.schabi.newpipe.util.ListHelper
import org.schabi.newpipe.util.NavigationHelper
import org.schabi.newpipe.util.PlayModeHelper
import org.schabi.newpipe.util.ThemeHelper
import org.schabi.newpipe.util.image.ImageStrategy
import org.schabi.newpipe.youtubeaccount.YoutubeAccounts
import org.schabi.newpipe.youtubeaccount.YoutubeLoginActivity

/**
 * Plugs the app's storage, settings and screens into the new video page. This is the only place
 * where the page and the old code meet.
 */
class AppVideoPageHost(context: Context) : VideoPageHost {
    private val app = context.applicationContext

    override val httpClient: OkHttpClient get() = DownloaderImpl.getInstance().client
    override val userAgent: String = DownloaderImpl.USER_AGENT
    override val notificationSmallIcon: Int = R.drawable.ic_newpipe_triangle_white

    override val preferences: VideoPagePreferences = Preferences(app)
    override val subscriptions: SubscriptionGateway = Subscriptions(app)
    override val history: WatchHistoryGateway = History(app)
    override val reactions: ReactionGateway = LikedVideosStore.get(app)

    override fun mainScreenIntent(context: Context): Intent = Intent(context, MainActivity::class.java)

    override fun openChannel(activity: Activity, serviceId: Int, url: String, name: String) {
        NavigationHelper.openChannelFragmentUsingIntent(activity, serviceId, url, name)
    }

    override fun openDownloadDialog(activity: FragmentActivity, info: StreamInfo) {
        DownloadDialogLauncher.show(activity, info.serviceId, info.url)
    }

    override fun openAddToPlaylist(activity: FragmentActivity, info: StreamInfo) {
        // The returned disposable completes on its own once the dialog is created.
        PlaylistDialog.createCorrespondingDialog(activity, listOf(StreamEntity(info))) { dialog ->
            dialog.show(activity.supportFragmentManager, "playlistDialog")
        }
    }

    override fun playInPlayMode(activity: Activity, info: StreamInfo) {
        NavigationHelper.playInPlayMode(activity, SinglePlayQueue(info), true)
    }

    override fun enqueueInPlayMode(info: StreamInfo): Boolean {
        return PlayModeHelper.enqueue(app, SinglePlayQueue(info))
    }

    override fun openInPopup(activity: Activity, info: StreamInfo) {
        NavigationHelper.playOnPopupPlayer(activity, SinglePlayQueue(info), true)
    }

    override fun isBackgroundPlaybackActive(): Boolean {
        val player = PlayerService.getRunningInstance()?.player ?: return false
        return player.playQueue != null && (player.audioPlayerSelected() || player.popupPlayerSelected())
    }

    override fun isPlayModeActive(): Boolean {
        val player = PlayerService.getRunningInstance()?.player ?: return false
        return player.audioPlayerSelected() && player.playQueue != null
    }

    override fun onPlaybackStarting(context: Context) {
        // Only one player at a time: the old service stops when the new page plays.
        val holder = PlayerHolder.getInstance()
        if (!holder.isBound) {
            // Play Mode has its own binding, so stopService alone may leave its player alive.
            PlayerService.getRunningInstance()?.destroyPlayerAndStopService()
        }
        holder.stopService()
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
    }

    private class Subscriptions(private val context: Context) : SubscriptionGateway {
        private val manager by lazy { SubscriptionManager(context) }

        override val notificationsAvailable: Boolean
            get() = NotificationHelper.areNewStreamsNotificationsEnabled(context)

        override fun observe(serviceId: Int, channelUrl: String): Flow<ChannelSubscription?> = manager.subscriptionTable().getSubscriptionFlowable(serviceId, channelUrl)
            .asFlow()
            .map { entities ->
                entities.firstOrNull()?.let {
                    ChannelSubscription(notificationsEnabled = it.notificationMode != NotificationMode.DISABLED)
                }
            }

        override suspend fun subscribe(info: StreamInfo) {
            val onSubChannel = !info.subChannelUrl.isNullOrEmpty()
            val entity = SubscriptionEntity().apply {
                serviceId = info.serviceId
                url = if (onSubChannel) info.subChannelUrl else info.uploaderUrl
                name = if (onSubChannel) info.subChannelName else info.uploaderName
                avatarUrl = ImageStrategy.imageListToDbUrl(if (onSubChannel) info.subChannelAvatars else info.uploaderAvatars)
                subscriberCount = info.uploaderSubscriberCount
            }
            io { manager.insertSubscription(entity) }
        }

        override suspend fun unsubscribe(serviceId: Int, channelUrl: String) {
            io { manager.subscriptionTable().deleteSubscription(serviceId, channelUrl) }
        }

        override suspend fun setNotificationsEnabled(serviceId: Int, channelUrl: String, enabled: Boolean) {
            manager.updateNotificationMode(
                serviceId,
                channelUrl,
                if (enabled) NotificationMode.ENABLED else NotificationMode.DISABLED
            ).await()
        }
    }

    private class History(private val context: Context) : WatchHistoryGateway {
        private val manager by lazy { HistoryRecordManager(context) }
        private val prefs = PreferenceManager.getDefaultSharedPreferences(context)

        override suspend fun resumePositionMs(info: StreamInfo): Long? {
            if (!prefs.getBoolean(context.getString(R.string.enable_playback_resume_key), true)) return null
            return manager.loadStreamState(info).awaitSingleOrNull()?.progressMillis
        }

        override suspend fun saveProgress(info: StreamInfo, positionMs: Long) {
            if (!prefs.getBoolean(context.getString(R.string.enable_watch_history_key), true)) return
            manager.saveStreamState(info, positionMs).await()
        }

        override suspend fun markViewed(info: StreamInfo) {
            manager.onViewed(info).awaitSingleOrNull()
        }
    }

    private companion object {
        const val DEFAULT_SEEK_STEP_MS = 10_000L
        const val CAPTIONS_KEY = "videopage_captions_enabled"

        suspend fun io(block: () -> Unit) = withContext(Dispatchers.IO) { block() }
    }
}
