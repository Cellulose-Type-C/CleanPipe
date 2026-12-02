package org.cleanpipe.app.local.feed

import android.content.Context
import android.util.Log
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import org.cleanpipe.app.BuildConfig
import org.cleanpipe.app.NewPipeDatabase
import org.cleanpipe.app.database.feed.model.FeedEntity
import org.cleanpipe.app.database.feed.model.FeedGroupEntity
import org.cleanpipe.app.database.feed.model.FeedLastUpdatedEntity
import org.cleanpipe.app.database.stream.StreamWithState
import org.cleanpipe.app.database.stream.model.StreamEntity
import org.cleanpipe.app.database.subscription.NotificationMode
import org.cleanpipe.app.local.subscription.FeedGroupIcon
import org.cleanpipe.extractor.stream.StreamInfoItem
import org.cleanpipe.extractor.stream.StreamType

class FeedDatabaseManager(context: Context) {
    private val database = NewPipeDatabase.getInstance(context)
    private val feedTable = database.feedDAO()
    private val feedGroupTable = database.feedGroupDAO()
    private val streamTable = database.streamDAO()
    private val subscriptionTable = database.subscriptionDAO()

    companion object {
        /**
         * Only items that are newer than this will be saved.
         */
        val FEED_OLDEST_ALLOWED_DATE: OffsetDateTime = LocalDate.now().minusWeeks(13)
            .atStartOfDay().atOffset(ZoneOffset.UTC)
    }

    /**
     * Avatar URLs of all subscribed channels, keyed by service id and channel url. Used to show
     * the channel avatar next to each stream in the card layout.
     */
    suspend fun subscriptionAvatarUrls(): Map<Pair<Int, String>, String> = withContext(Dispatchers.IO) {
        subscriptionTable.getAll()
            .firstOrNull()
            .orEmpty()
            .mapNotNull { sub ->
                val url = sub.url ?: return@mapNotNull null
                val avatar = sub.avatarUrl ?: return@mapNotNull null
                (sub.serviceId to url) to avatar
            }
            .toMap()
    }

    fun groups(): Flow<List<FeedGroupEntity>> = feedGroupTable.getAll()

    fun database() = database

    suspend fun getStreams(
        groupId: Long,
        includePlayedStreams: Boolean,
        includePartiallyPlayedStreams: Boolean,
        includeFutureStreams: Boolean
    ): List<StreamWithState> = withContext(Dispatchers.IO) {
        feedTable.getStreams(
            groupId,
            includePlayedStreams,
            includePartiallyPlayedStreams,
            if (includeFutureStreams) null else OffsetDateTime.now()
        )
    }

    fun outdatedSubscriptions(outdatedThreshold: OffsetDateTime) = feedTable.getAllOutdated(outdatedThreshold)

    fun outdatedSubscriptionsWithNotificationMode(
        outdatedThreshold: OffsetDateTime,
        @NotificationMode notificationMode: Int
    ) = feedTable.getOutdatedWithNotificationMode(outdatedThreshold, notificationMode)

    fun notLoadedCount(groupId: Long = FeedGroupEntity.GROUP_ALL_ID): Flow<Long> = when (groupId) {
        FeedGroupEntity.GROUP_ALL_ID -> feedTable.notLoadedCount()
        else -> feedTable.notLoadedCountForGroup(groupId)
    }

    fun outdatedSubscriptionsForGroup(
        groupId: Long = FeedGroupEntity.GROUP_ALL_ID,
        outdatedThreshold: OffsetDateTime
    ) = feedTable.getAllOutdatedForGroup(groupId, outdatedThreshold)

    fun markAsOutdated(subscriptionId: Long) = feedTable
        .setLastUpdatedForSubscription(FeedLastUpdatedEntity(subscriptionId, null))

    fun doesStreamExist(stream: StreamInfoItem): Boolean = streamTable.exists(stream.serviceId, stream.url)

    fun upsertAll(
        subscriptionId: Long,
        items: List<StreamInfoItem>,
        oldestAllowedDate: OffsetDateTime = FEED_OLDEST_ALLOWED_DATE
    ) {
        val itemsToInsert = items.mapNotNull { stream ->
            val uploadDate = stream.uploadDate

            when {
                uploadDate == null && stream.streamType == StreamType.LIVE_STREAM -> stream
                uploadDate != null && uploadDate.offsetDateTime() >= oldestAllowedDate -> stream
                else -> null
            }
        }

        feedTable.unlinkOldLivestreams(subscriptionId)

        if (itemsToInsert.isNotEmpty()) {
            val streamEntities = itemsToInsert.map { StreamEntity(it) }
            val streamIds = streamTable.upsertAll(streamEntities)
            val feedEntities = streamIds.map { FeedEntity(it, subscriptionId) }

            feedTable.insertAll(feedEntities)
        }

        feedTable.setLastUpdatedForSubscription(
            FeedLastUpdatedEntity(subscriptionId, OffsetDateTime.now(ZoneOffset.UTC))
        )
    }

    fun removeOrphansOrOlderStreams(oldestAllowedDate: OffsetDateTime = FEED_OLDEST_ALLOWED_DATE) {
        feedTable.unlinkStreamsOlderThan(oldestAllowedDate)
        streamTable.deleteOrphans()
    }

    fun clear() {
        feedTable.deleteAll()
        val deletedOrphans = streamTable.deleteOrphans()
        if (BuildConfig.DEBUG) {
            Log.d(
                this::class.java.simpleName,
                "clear() → streamTable.deleteOrphans() → $deletedOrphans"
            )
        }
    }

    // /////////////////////////////////////////////////////////////////////////
    // Feed Groups
    // /////////////////////////////////////////////////////////////////////////

    fun subscriptionIdsForGroup(groupId: Long): Flow<List<Long>> = feedGroupTable.getSubscriptionIdsFor(groupId).flowOn(Dispatchers.IO)

    suspend fun updateSubscriptionsForGroup(groupId: Long, subscriptionIds: List<Long>) = withContext(Dispatchers.IO) {
        feedGroupTable.updateSubscriptionsForGroup(groupId, subscriptionIds)
    }

    suspend fun createGroup(name: String, icon: FeedGroupIcon): Long = withContext(Dispatchers.IO) {
        feedGroupTable.insert(FeedGroupEntity(0, name, icon))
    }

    suspend fun getGroup(groupId: Long): FeedGroupEntity? = withContext(Dispatchers.IO) {
        feedGroupTable.getGroup(groupId)
    }

    suspend fun updateGroup(feedGroupEntity: FeedGroupEntity) = withContext(Dispatchers.IO) {
        feedGroupTable.update(feedGroupEntity)
    }

    suspend fun deleteGroup(groupId: Long) = withContext(Dispatchers.IO) {
        feedGroupTable.delete(groupId)
    }

    suspend fun updateGroupsOrder(groupIdList: List<Long>) {
        var index = 0L
        val orderMap = groupIdList.associateBy({ it }, { index++ })
        withContext(Dispatchers.IO) {
            feedGroupTable.updateOrder(orderMap)
        }
    }

    fun oldestSubscriptionUpdate(groupId: Long): Flow<List<OffsetDateTime?>> = when (groupId) {
        FeedGroupEntity.GROUP_ALL_ID -> feedTable.oldestSubscriptionUpdateFromAll()
        else -> feedTable.oldestSubscriptionUpdate(groupId)
    }
}
