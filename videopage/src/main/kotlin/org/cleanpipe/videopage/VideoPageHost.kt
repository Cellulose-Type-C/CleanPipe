package org.cleanpipe.videopage

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.annotation.DrawableRes
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.flow.Flow
import okhttp3.OkHttpClient
import org.schabi.newpipe.extractor.stream.StreamInfo

/**
 * Everything the video page needs from the app it lives in.
 *
 * The page never touches app classes directly; the app implements this interface (and the smaller
 * ones below) on top of its own storage, settings and screens.
 */
interface VideoPageHost {
    /** Shared HTTP client, so connection pools and interceptors are reused. */
    val httpClient: OkHttpClient

    /** User agent sent with media requests (must match the one used for extraction). */
    val userAgent: String

    /** Small icon of the media notification. */
    @get:DrawableRes
    val notificationSmallIcon: Int

    val preferences: VideoPagePreferences
    val subscriptions: SubscriptionGateway
    val history: WatchHistoryGateway

    /** An intent for the app's main screen, the one that attaches the page layer. */
    fun mainScreenIntent(context: Context): Intent

    fun openChannel(activity: Activity, serviceId: Int, url: String, name: String)

    fun openDownloadDialog(activity: FragmentActivity, info: StreamInfo)

    fun openAddToPlaylist(activity: FragmentActivity, info: StreamInfo)

    fun playInPlayMode(activity: Activity, info: StreamInfo)

    fun openInPopup(activity: Activity, info: StreamInfo)

    /** Called right before the page starts playing, so other players can stop. */
    fun onPlaybackStarting(context: Context)

    /**
     * Gives the app a chance to handle a loading error itself (for example a reCAPTCHA).
     * Returns true when it did, in which case the page only offers a retry.
     */
    fun handleLoadError(activity: Activity, error: Throwable, serviceId: Int, url: String): Boolean

    /**
     * Whether the page offers to sign in when the service asks for proof that a request is not from
     * a bot, which an account gets past. False when the user is signed in already, or when the app
     * has no account to offer.
     */
    val canOfferSignIn: Boolean get() = false

    /** Opens the screen where the user signs in. */
    fun openSignIn(activity: Activity) {}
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

    val showComments: Boolean
    val showRelated: Boolean

    /** Whether a video starts playing as soon as the page opens. */
    fun autoplayOnOpen(): Boolean

    /** The Up next "Autoplay" switch. */
    var autoplayNext: Boolean

    var playbackSpeed: Float
    var captionsEnabled: Boolean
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
}
