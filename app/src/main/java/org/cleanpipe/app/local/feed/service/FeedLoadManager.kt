package org.cleanpipe.app.local.feed.service

import android.content.Context
import android.content.SharedPreferences
import androidx.preference.PreferenceManager
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapMerge
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.cleanpipe.app.R
import org.cleanpipe.app.database.feed.model.FeedGroupEntity
import org.cleanpipe.app.database.subscription.NotificationMode
import org.cleanpipe.app.database.subscription.SubscriptionEntity
import org.cleanpipe.app.ktx.getStringSafe
import org.cleanpipe.app.local.feed.FeedDatabaseManager
import org.cleanpipe.app.local.subscription.SubscriptionManager
import org.cleanpipe.app.util.ChannelTabHelper
import org.cleanpipe.app.util.ExtractorHelper.getChannelInfo
import org.cleanpipe.app.util.ExtractorHelper.getChannelTab
import org.cleanpipe.app.util.ExtractorHelper.getMoreChannelTabItems
import org.cleanpipe.extractor.Info
import org.cleanpipe.extractor.NewPipe
import org.cleanpipe.extractor.ServiceList
import org.cleanpipe.extractor.feed.FeedInfo
import org.cleanpipe.extractor.stream.StreamInfoItem

class FeedLoadManager(private val context: Context) {

    private val subscriptionManager = SubscriptionManager(context)
    private val feedDatabaseManager = FeedDatabaseManager(context)

    private val notificationUpdater = MutableSharedFlow<String>(extraBufferCapacity = 64)
    private val currentProgress = AtomicInteger(-1)
    private val maxProgress = AtomicInteger(-1)
    private val cancelSignal = AtomicBoolean()
    private val feedResultsHolder = FeedResultsHolder()

    val notification: Flow<FeedLoadState> = notificationUpdater.map { description ->
        FeedLoadState(description, maxProgress.get(), currentProgress.get())
    }

    /**
     * Start checking for new streams of a subscription group.
     * @param groupId The ID of the subscription group to load. When using
     * [FeedGroupEntity.GROUP_ALL_ID], all subscriptions are loaded. When using
     * [GROUP_NOTIFICATION_ENABLED], only subscriptions with enabled notifications for new streams
     * are loaded. Using an id of a group created by the user results in that specific group to be
     * loaded.
     * @param ignoreOutdatedThreshold When `false`, only subscriptions which have not been updated
     * within the `feed_update_threshold` are checked for updates. This threshold can be set by
     * the user in the app settings. When `true`, all subscriptions are checked for new streams.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    suspend fun startLoading(
        groupId: Long = FeedGroupEntity.GROUP_ALL_ID,
        ignoreOutdatedThreshold: Boolean = false
    ): List<Result<FeedUpdateInfo>> = withContext(Dispatchers.IO) {
        val defaultSharedPreferences = PreferenceManager.getDefaultSharedPreferences(context)
        val useFeedExtractor = defaultSharedPreferences.getBoolean(
            context.getString(R.string.feed_use_dedicated_fetch_method_key),
            false
        )

        val outdatedThreshold = if (ignoreOutdatedThreshold) {
            OffsetDateTime.now(ZoneOffset.UTC)
        } else {
            val thresholdOutdatedSeconds = defaultSharedPreferences.getStringSafe(
                context.getString(R.string.feed_update_threshold_key),
                context.getString(R.string.feed_update_threshold_default_value)
            ).toInt()
            OffsetDateTime.now(ZoneOffset.UTC).minusSeconds(thresholdOutdatedSeconds.toLong())
        }

        val outdatedFlow = when (groupId) {
            FeedGroupEntity.GROUP_ALL_ID -> feedDatabaseManager.outdatedSubscriptions(outdatedThreshold)

            GROUP_NOTIFICATION_ENABLED -> feedDatabaseManager.outdatedSubscriptionsWithNotificationMode(
                outdatedThreshold,
                NotificationMode.ENABLED
            )

            else -> feedDatabaseManager.outdatedSubscriptionsForGroup(groupId, outdatedThreshold)
        }

        val outdatedSubscriptions = outdatedFlow.first()
        currentProgress.set(0)
        maxProgress.set(outdatedSubscriptions.size)

        if (outdatedSubscriptions.isEmpty()) {
            return@withContext emptyList()
        }

        notificationUpdater.tryEmit("")
        broadcastProgress()

        val youtubeExtractionCount = AtomicInteger()
        val results = ArrayList<Result<FeedUpdateInfo>>(outdatedSubscriptions.size)
        val buffer = ArrayList<Result<FeedUpdateInfo>>(BUFFER_COUNT_BEFORE_INSERT)

        // Randomize user subscription ordering to attempt to resist fingerprinting
        outdatedSubscriptions.shuffled()
            .asFlow()
            .flatMapMerge(concurrency = PARALLEL_EXTRACTIONS) { subscriptionEntity ->
                flow {
                    if (cancelSignal.get()) return@flow
                    // throttle YouTube extractions once every BATCH_SIZE to avoid being rate limited
                    if (subscriptionEntity.serviceId == ServiceList.YouTube.serviceId) {
                        val previousCount = youtubeExtractionCount.getAndIncrement()
                        if (previousCount != 0 && previousCount % BATCH_SIZE == 0) {
                            delay(DELAY_BETWEEN_BATCHES_MILLIS.random())
                        }
                    }
                    if (cancelSignal.get()) return@flow
                    emit(loadStreams(subscriptionEntity, useFeedExtractor, defaultSharedPreferences))
                }
            }
            .collect { result ->
                currentProgress.incrementAndGet()
                notificationUpdater.tryEmit(result.getOrNull()?.name.orEmpty())
                broadcastProgress()

                results.add(result)
                buffer.add(result)
                if (buffer.size >= BUFFER_COUNT_BEFORE_INSERT) {
                    storeBatch(buffer)
                    buffer.clear()
                }
            }

        if (buffer.isNotEmpty()) {
            storeBatch(buffer)
            buffer.clear()
        }

        postProcessFeed()
        results
    }

    fun cancel() {
        cancelSignal.set(true)
    }

    private fun broadcastProgress() {
        FeedEventManager.postEvent(
            FeedEventManager.Event.ProgressEvent(
                currentProgress.get(),
                maxProgress.get()
            )
        )
    }

    private suspend fun loadStreams(
        subscriptionEntity: SubscriptionEntity,
        useFeedExtractor: Boolean,
        defaultSharedPreferences: SharedPreferences
    ): Result<FeedUpdateInfo> {
        try {
            var originalInfo: Info? = null
            var streams: List<StreamInfoItem>? = null
            val errors = ArrayList<Throwable>()

            if (useFeedExtractor) {
                NewPipe.getService(subscriptionEntity.serviceId)
                    .getFeedExtractor(subscriptionEntity.url)
                    ?.also { feedExtractor ->
                        val feedInfo = FeedInfo.getInfo(feedExtractor)
                        errors.addAll(feedInfo.errors)
                        originalInfo = feedInfo
                        streams = feedInfo.relatedItems
                    }
            }

            if (originalInfo == null) {
                val url = subscriptionEntity.url.orEmpty()
                val channelInfo = getChannelInfo(
                    subscriptionEntity.serviceId,
                    url,
                    true
                )
                errors.addAll(channelInfo.errors)
                originalInfo = channelInfo

                streams = channelInfo.tabs
                    .filter { tab ->
                        ChannelTabHelper.fetchFeedChannelTab(
                            context,
                            defaultSharedPreferences,
                            tab
                        )
                    }
                    .map {
                        Pair(
                            getChannelTab(subscriptionEntity.serviceId, it, true),
                            it
                        )
                    }
                    .flatMap { (channelTabInfo, linkHandler) ->
                        errors.addAll(channelTabInfo.errors)
                        if (channelTabInfo.relatedItems.isEmpty() &&
                            channelTabInfo.nextPage != null
                        ) {
                            val infoItemsPage = getMoreChannelTabItems(
                                subscriptionEntity.serviceId,
                                linkHandler,
                                channelTabInfo.nextPage
                            )
                            errors.addAll(infoItemsPage.errors)
                            infoItemsPage.items
                        } else {
                            channelTabInfo.relatedItems
                        }
                    }
                    .filterIsInstance<StreamInfoItem>()
            }

            return Result.success(
                FeedUpdateInfo(
                    subscriptionEntity,
                    originalInfo!!,
                    streams!!,
                    errors
                )
            )
        } catch (e: Throwable) {
            val request = "${subscriptionEntity.serviceId}:${subscriptionEntity.url}"
            val wrapper = FeedLoadService.RequestException(
                subscriptionEntity.uid,
                request,
                e
            )
            return Result.failure(wrapper)
        }
    }

    /**
     * Keep the feed and the stream tables small to reduce loading times when trying to display the feed.
     */
    private suspend fun postProcessFeed() = withContext(Dispatchers.IO) {
        currentProgress.set(-1)
        maxProgress.set(-1)

        notificationUpdater.tryEmit(context.getString(R.string.feed_processing_message))
        FeedEventManager.postEvent(FeedEventManager.Event.ProgressEvent(R.string.feed_processing_message))

        feedDatabaseManager.removeOrphansOrOlderStreams()

        FeedEventManager.postEvent(FeedEventManager.Event.SuccessResultEvent(feedResultsHolder.itemsErrors))
    }

    private fun storeBatch(list: List<Result<FeedUpdateInfo>>) {
        feedDatabaseManager.database().runInTransaction {
            for (result in list) {
                result.onSuccess { info ->
                    info.newStreams = filterNewStreams(info.streams)
                    feedDatabaseManager.upsertAll(info.uid, info.streams)
                    subscriptionManager.updateFromInfo(info)

                    if (info.errors.isNotEmpty()) {
                        feedResultsHolder.addErrors(
                            info.errors.map {
                                FeedLoadService.RequestException(
                                    info.uid,
                                    "${info.serviceId}:${info.url}",
                                    it
                                )
                            }
                        )
                        feedDatabaseManager.markAsOutdated(info.uid)
                    }
                }.onFailure { error ->
                    feedResultsHolder.addError(error)
                    if (error is FeedLoadService.RequestException) {
                        feedDatabaseManager.markAsOutdated(error.subscriptionId)
                    }
                }
            }
        }
    }

    private fun filterNewStreams(list: List<StreamInfoItem>): List<StreamInfoItem> = list.filter {
        !feedDatabaseManager.doesStreamExist(it) &&
            it.uploadDate != null &&
            it.uploadDate!!.offsetDateTime().isAfter(
                FeedDatabaseManager.FEED_OLDEST_ALLOWED_DATE
            )
    }

    companion object {
        const val GROUP_NOTIFICATION_ENABLED = -2L
        private const val PARALLEL_EXTRACTIONS = 3
        private const val BATCH_SIZE = 50
        private val DELAY_BETWEEN_BATCHES_MILLIS = (6000L..12000L)
        private const val BUFFER_COUNT_BEFORE_INSERT = 20
    }
}
