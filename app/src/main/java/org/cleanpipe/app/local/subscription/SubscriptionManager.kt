package org.cleanpipe.app.local.subscription

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import org.cleanpipe.app.NewPipeDatabase
import org.cleanpipe.app.database.feed.model.FeedGroupEntity
import org.cleanpipe.app.database.stream.model.StreamEntity
import org.cleanpipe.app.database.subscription.NotificationMode
import org.cleanpipe.app.database.subscription.SubscriptionDAO
import org.cleanpipe.app.database.subscription.SubscriptionEntity
import org.cleanpipe.app.local.feed.FeedDatabaseManager
import org.cleanpipe.app.local.feed.service.FeedUpdateInfo
import org.cleanpipe.app.util.ExtractorHelper
import org.cleanpipe.app.util.image.ImageStrategy
import org.cleanpipe.extractor.channel.ChannelInfo
import org.cleanpipe.extractor.channel.tabs.ChannelTabInfo
import org.cleanpipe.extractor.stream.StreamInfoItem

class SubscriptionManager(context: Context) {
    private val database = NewPipeDatabase.getInstance(context)
    private val subscriptionTable = database.subscriptionDAO()
    private val feedDatabaseManager = FeedDatabaseManager(context)

    fun subscriptionTable(): SubscriptionDAO = subscriptionTable
    fun subscriptions(): Flow<List<SubscriptionEntity>> = subscriptionTable.getAll()

    fun getSubscriptions(
        currentGroupId: Long = FeedGroupEntity.GROUP_ALL_ID,
        filterQuery: String = "",
        showOnlyUngrouped: Boolean = false
    ): Flow<List<SubscriptionEntity>> = when {
        filterQuery.isNotEmpty() -> {
            if (showOnlyUngrouped) {
                subscriptionTable.getSubscriptionsOnlyUngroupedFiltered(
                    currentGroupId,
                    filterQuery
                )
            } else {
                subscriptionTable.getSubscriptionsFiltered(filterQuery)
            }
        }

        showOnlyUngrouped -> subscriptionTable.getSubscriptionsOnlyUngrouped(currentGroupId)

        else -> subscriptionTable.getAll()
    }

    fun upsertAll(infoList: List<Pair<ChannelInfo, ChannelTabInfo?>>) {
        val listEntities = infoList.map { SubscriptionEntity.from(it.first) }
        subscriptionTable.upsertAll(listEntities)

        database.runInTransaction {
            infoList.forEachIndexed { index, info ->
                // There may be no tabs on the channel to refresh the feed from
                if (info.second == null) return@forEachIndexed

                val streams = info.second!!.relatedItems.filterIsInstance<StreamInfoItem>()
                feedDatabaseManager.upsertAll(listEntities[index].uid, streams)
            }
        }
    }

    suspend fun updateChannelInfo(info: ChannelInfo) = withContext(Dispatchers.IO) {
        val entity = subscriptionTable.getSubscription(info.serviceId, info.url) ?: return@withContext
        entity.apply {
            name = info.name
            avatarUrl = ImageStrategy.imageListToDbUrl(info.avatars)
            description = info.description
            subscriberCount = info.subscriberCount
        }
        subscriptionTable.update(entity)
    }

    suspend fun updateNotificationMode(
        serviceId: Int,
        url: String,
        @NotificationMode mode: Int
    ) = withContext(Dispatchers.IO) {
        val entity = subscriptionTable.getSubscription(serviceId, url) ?: return@withContext
        entity.notificationMode = mode
        subscriptionTable.update(entity)
        if (mode != NotificationMode.DISABLED) {
            // notifications have just been enabled, mark all streams as "old"
            rememberAllStreams(entity)
        }
    }

    fun updateFromInfo(info: FeedUpdateInfo) {
        val subscriptionEntity = subscriptionTable.getSubscription(info.uid)

        subscriptionEntity.name = info.name

        // some services do not provide an avatar URL
        info.avatarUrl?.let { subscriptionEntity.avatarUrl = it }

        // these two fields are null if the feed info was fetched using the fast feed method
        info.description?.let { subscriptionEntity.description = it }
        info.subscriberCount?.let { subscriptionEntity.subscriberCount = it }

        subscriptionTable.update(subscriptionEntity)
    }

    suspend fun deleteSubscription(serviceId: Int, url: String) = withContext(Dispatchers.IO) {
        subscriptionTable.deleteSubscription(serviceId, url)
    }

    fun insertSubscription(subscriptionEntity: SubscriptionEntity) {
        subscriptionTable.insert(subscriptionEntity)
    }

    fun deleteSubscription(subscriptionEntity: SubscriptionEntity) {
        subscriptionTable.delete(subscriptionEntity)
    }

    /** Compatibility for the coroutine repository until feed seen-state moves to its own API. */
    suspend fun rememberAllStreamsForMigration(serviceId: Int, url: String) {
        subscriptionTable.findOne(serviceId, url)?.let { rememberAllStreams(it) }
    }

    private suspend fun rememberAllStreams(subscription: SubscriptionEntity) {
        val url = subscription.url ?: return
        runCatching {
            val info = ExtractorHelper.getChannelInfo(subscription.serviceId, url, false)
            val tab = info.tabs.firstOrNull() ?: return
            val channel = ExtractorHelper.getChannelTab(subscription.serviceId, tab, false)
            val entities = channel.relatedItems
                .filterIsInstance<StreamInfoItem>()
                .map { StreamEntity(it) }
            withContext(Dispatchers.IO) {
                database.streamDAO().upsertAll(entities)
            }
        }
    }
}
