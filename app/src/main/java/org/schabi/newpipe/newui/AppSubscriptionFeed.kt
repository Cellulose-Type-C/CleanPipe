package org.schabi.newpipe.newui

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.preference.PreferenceManager
import java.time.OffsetDateTime
import java.time.ZoneOffset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.reactive.asFlow
import org.cleanpipe.ui.VideoItem
import org.cleanpipe.ui.feed.FeedState
import org.cleanpipe.ui.feed.FeedUpdate
import org.cleanpipe.ui.feed.SubscriptionFeed
import org.schabi.newpipe.NewPipeDatabase
import org.schabi.newpipe.R
import org.schabi.newpipe.database.feed.model.FeedGroupEntity
import org.schabi.newpipe.ktx.getStringSafe
import org.schabi.newpipe.local.feed.FeedDatabaseManager
import org.schabi.newpipe.local.feed.service.FeedEventManager
import org.schabi.newpipe.local.feed.service.FeedLoadService

/**
 * The subscription feed for the new screens, on top of the app's feed database and its update
 * service (which also posts the progress the screens show).
 */
class AppSubscriptionFeed(context: Context) : SubscriptionFeed {
    private val app = context.applicationContext
    private val prefs = PreferenceManager.getDefaultSharedPreferences(app)
    private val feedDatabase by lazy { FeedDatabaseManager(app) }
    private val subscriptions by lazy { NewPipeDatabase.getInstance(app).subscriptionDAO() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override val state: Flow<FeedState> = flow {
        // The stored videos only change once an update is over, so they are read again then
        // (and whenever the channels change), not on every step of the progress.
        var videos: List<VideoItem>? = null
        val inputs = combine(
            FeedEventManager.events().asFlow(),
            feedDatabase.oldestSubscriptionUpdate(FeedGroupEntity.GROUP_ALL_ID).asFlow().map { it.firstOrNull() },
            subscriptions.rowCount().asFlow().distinctUntilChanged()
        ) { event, oldestUpdate, channelCount -> Triple(event, oldestUpdate, channelCount) }
        var lastChannelCount = -1L
        emitAll(
            inputs.conflate().map { (event, oldestUpdate, channelCount) ->
                val settled = event is FeedEventManager.Event.IdleEvent || event is FeedEventManager.Event.SuccessResultEvent
                if (videos == null || settled || channelCount != lastChannelCount) videos = loadVideos()
                lastChannelCount = channelCount
                if (event is FeedEventManager.Event.SuccessResultEvent || event is FeedEventManager.Event.ErrorResultEvent) {
                    // The result is reported once; afterwards the feed is idle again.
                    FeedEventManager.reset()
                }
                FeedState(
                    videos = videos.orEmpty(),
                    channelCount = channelCount.toInt(),
                    lastUpdated = oldestUpdate?.toInstant(),
                    update = when (event) {
                        is FeedEventManager.Event.ProgressEvent -> FeedUpdate.Running(event.currentProgress, event.maxProgress)
                        is FeedEventManager.Event.ErrorResultEvent -> FeedUpdate.Failed(event.error)
                        else -> FeedUpdate.Idle
                    }
                )
            }
        )
    }.flowOn(Dispatchers.IO)

    override fun refresh(onlyIfStale: Boolean) {
        scope.launch {
            if (onlyIfStale && !isStale()) return@launch
            try {
                app.startService(
                    Intent(app, FeedLoadService::class.java)
                        .putExtra(FeedLoadService.EXTRA_GROUP_ID, FeedGroupEntity.GROUP_ALL_ID)
                )
            } catch (e: IllegalStateException) {
                // Android doesn't let a backgrounded app start services; the next visit retries.
                Log.w(TAG, "Could not start the feed update", e)
            }
        }
    }

    /** Whether a channel was never checked, or the oldest check is past the update interval. */
    private fun isStale(): Boolean {
        if (subscriptions.rowCount().blockingFirst(0L) == 0L) return false
        if (feedDatabase.notLoadedCount().blockingFirst(0L) > 0) return true
        val oldest = feedDatabase.oldestSubscriptionUpdate(FeedGroupEntity.GROUP_ALL_ID)
            .blockingFirst(emptyList()).firstOrNull() ?: return true
        val intervalSeconds = prefs.getStringSafe(
            app.getString(R.string.feed_update_threshold_key),
            app.getString(R.string.feed_update_threshold_default_value)
        ).toLongOrNull() ?: DEFAULT_INTERVAL_SECONDS
        return oldest.isBefore(OffsetDateTime.now(ZoneOffset.UTC).minusSeconds(intervalSeconds))
    }

    /** The stored videos, newest first, honoring the feed's "show watched" settings. Blocking. */
    private fun loadVideos(): List<VideoItem> {
        val streams = feedDatabase.getStreams(
            FeedGroupEntity.GROUP_ALL_ID,
            prefs.getBoolean(app.getString(R.string.feed_show_watched_items_key), true),
            prefs.getBoolean(app.getString(R.string.feed_show_partially_watched_items_key), true),
            prefs.getBoolean(app.getString(R.string.feed_show_future_items_key), true)
        ).blockingGet(emptyList())
        val avatars = feedDatabase.subscriptionAvatarUrls()
        return streams.map { entry ->
            val stream = entry.stream
            stream.toVideoItem(
                progressMillis = entry.stateProgressMillis,
                localId = stream.uid,
                channelAvatarUrl = stream.uploaderUrl?.let { avatars[stream.serviceId to it] }
            )
        }
    }

    private companion object {
        const val TAG = "AppSubscriptionFeed"
        const val DEFAULT_INTERVAL_SECONDS = 300L
    }
}
