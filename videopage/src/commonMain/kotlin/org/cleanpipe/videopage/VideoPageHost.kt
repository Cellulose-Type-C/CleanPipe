package org.cleanpipe.videopage

import kotlinx.coroutines.flow.Flow
import okhttp3.OkHttpClient
import org.cleanpipe.ui.platform.PlatformActivity
import org.cleanpipe.ui.platform.PlatformContext
import org.cleanpipe.ui.platform.PlatformFragmentActivity
import org.cleanpipe.ui.platform.PlatformIntent
import org.cleanpipe.extractor.NewPipe
import org.cleanpipe.extractor.stream.StreamInfo

/**
 * Everything the video page needs from the app it lives in.
 *
 * The page never touches app classes directly; the app implements this interface (and the smaller
 * ones below) on top of its own storage, settings and screens.
 */
interface VideoPageHost {
    /** Application-wide platform context used by background engines and repositories. */
    val context: PlatformContext

    /** Shared HTTP client, so connection pools and interceptors are reused. */
    val httpClient: OkHttpClient

    /**
     * Loads the info of a video. The app routes this through its shared metadata cache, so a
     * video which was fetched elsewhere (for example by the share router before playback) is
     * not fetched again, and what the page fetches is shared with the rest of the app. Called
     * on a background thread.
     */
    fun loadStreamInfo(serviceId: Int, url: String, forceRefresh: Boolean): StreamInfo =
        StreamInfo.getInfo(NewPipe.getService(serviceId), url)

    /** Suspending variant used by new repositories. The legacy method remains for compatibility. */
    suspend fun loadStreamInfoAsync(serviceId: Int, url: String, forceRefresh: Boolean): StreamInfo =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            loadStreamInfo(serviceId, url, forceRefresh)
        }

    /** Ranks or filters related/up-next videos according to the active content country mode. */
    suspend fun filterRelatedForCountry(items: List<org.cleanpipe.extractor.stream.StreamInfoItem>): List<org.cleanpipe.extractor.stream.StreamInfoItem> = items

    /** User agent sent with media requests (must match the one used for extraction). */
    val userAgent: String

    /** Small icon of the media notification. */
    val notificationSmallIcon: Int

    val preferences: VideoPagePreferences
    val subscriptions: SubscriptionGateway
    val history: WatchHistoryGateway
    val reactions: ReactionGateway

    /** An intent for the app's main screen, the one that attaches the page layer. */
    fun mainScreenIntent(context: PlatformContext): PlatformIntent

    fun openChannel(activity: PlatformActivity, serviceId: Int, url: String, name: String)

    fun openDownloadDialog(activity: PlatformFragmentActivity, info: StreamInfo)

    fun openAddToPlaylist(activity: PlatformFragmentActivity, info: StreamInfo)

    fun playInPlayMode(activity: PlatformActivity, info: StreamInfo)

    /** Appends to the active or saved Play Mode queue without changing playback. */
    fun enqueueInPlayMode(info: StreamInfo): Boolean

    fun openInPopup(activity: PlatformActivity, info: StreamInfo)

    /** Keeps browsing from replacing a queue in Play Mode or the popup player. */
    fun isBackgroundPlaybackActive(): Boolean = false

    /**
     * Whether Play mode is playing its own queue right now, so the page can offer to add the
     * video to it. Only the audio player counts; the popup is not Play mode.
     */
    fun isPlayModeActive(): Boolean = false

    /** Called right before the page starts playing, so other players can stop. */
    fun onPlaybackStarting(context: PlatformContext)

    /**
     * Gives the app a chance to handle a loading error itself (for example a reCAPTCHA).
     * Returns true when it did, in which case the page only offers a retry.
     */
    fun handleLoadError(activity: PlatformActivity, error: Throwable, serviceId: Int, url: String): Boolean

    /**
     * Whether the page offers to sign in when the service asks for proof that a request is not from
     * a bot, which an account gets past. False when the user is signed in already, or when the app
     * has no account to offer.
     */
    val canOfferSignIn: Boolean get() = false

    /** Opens the screen where the user signs in. */
    fun openSignIn(activity: PlatformActivity) {}
}

interface VideoPagePreferences {
    val theme: PageTheme

    /** Step of the ±10 buttons, in milliseconds. */
    val seekStepMs: Long

    /** Resolution to pick when the user hasn't chosen one, like "720p60". Null means the best. */
    fun preferredResolution(): String?

    /** Preferred container at equal resolution: "mp4", "webm" or null for no preference. */
    val preferredVideoFormat: String?

    /** Whether resolutions above 1080p are offered. */
    val showHigherResolutions: Boolean

    /** Whether to prefer the video's original audio track over dubbed tracks by default. */
    val preferOriginalAudio: Boolean get() = true

    /** Whether to prefer descriptive audio tracks (for visual accessibility) when available. */
    val preferDescriptiveAudio: Boolean get() = false

    val showComments: Boolean
    val showRelated: Boolean

    /** Whether a video starts playing as soon as the page opens. */
    fun autoplayOnOpen(): Boolean

    /** The Up next "Autoplay" switch. */
    var autoplayNext: Boolean

    /** Whether videos with an age limit may be shown; when false the page refuses to open them. */
    val showAgeRestrictedContent: Boolean get() = false

    var playbackSpeed: Float
    var captionsEnabled: Boolean

    /** Whether privacy-preserving SponsorBlock segment lookups are enabled. */
    val sponsorBlockEnabled: Boolean get() = true

    /** How playback reacts when reaching a SponsorBlock segment. */
    val sponsorBlockMode: org.cleanpipe.videopage.data.SponsorSkipMode
        get() = org.cleanpipe.videopage.data.SponsorSkipMode.MANUAL_BUTTON

    /** Set of SponsorBlock category keys enabled for highlighting / skipping. */
    val sponsorBlockCategories: Set<String>
        get() = org.cleanpipe.videopage.data.SponsorCategory.DEFAULT_KEYS

    /** Whether to draw YouTube's Most Replayed curve on the seek bar and offer heatmap Jump Ahead. */
    val showMostReplayedHeatmap: Boolean get() = true

    /** Whether to display YouTube's "Includes paid promotion" disclosure badge at video start. */
    val showPaidPromotionBadge: Boolean get() = true
}

enum class PageTheme { LIGHT, DARK, BLACK }

data class ChannelSubscription(val notificationsEnabled: Boolean)

interface SubscriptionGateway {
    /** Whether new-video notifications are turned on in the app's settings at all. */
    val notificationsAvailable: Boolean

    /** Emits the subscription for the channel, or null while the user isn't subscribed. */
    fun observe(serviceId: Int, channelUrl: String): Flow<ChannelSubscription?>

    suspend fun subscribe(info: StreamInfo)

    suspend fun unsubscribe(serviceId: Int, channelUrl: String)

    suspend fun setNotificationsEnabled(serviceId: Int, channelUrl: String, enabled: Boolean)
}

interface WatchHistoryGateway {
    /** The saved position to resume from, or null when there is none or resuming is disabled. */
    suspend fun resumePositionMs(info: StreamInfo): Long?

    suspend fun saveProgress(info: StreamInfo, positionMs: Long)

    /** Records that the video was watched (only if watch history is enabled). */
    suspend fun markViewed(info: StreamInfo)

    /** Records a view while distinguishing Play Mode audio sessions from video watches. */
    suspend fun markViewed(info: StreamInfo, inPlayMode: Boolean) = markViewed(info)
}

/** The user's like or dislike of a video. */
enum class VideoReaction { NONE, LIKE, DISLIKE }

/** The user's reaction to videos, kept on the device. */
interface ReactionGateway {
    /** Emits the reaction for the video, and again whenever it changes. */
    fun observe(serviceId: Int, url: String): Flow<VideoReaction>

    /** Sets the reaction, replacing the previous one. */
    fun set(serviceId: Int, url: String, reaction: VideoReaction)
}
