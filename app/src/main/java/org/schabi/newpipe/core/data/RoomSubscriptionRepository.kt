package org.schabi.newpipe.core.data

import android.content.Context
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.schabi.newpipe.NewPipeDatabase
import org.schabi.newpipe.database.subscription.NotificationMode
import org.schabi.newpipe.database.subscription.SubscriptionEntity
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.util.image.ImageStrategy

class RoomSubscriptionRepository(private val context: Context) : SubscriptionRepository {
    private val dao = NewPipeDatabase.getInstance(context).subscriptionDAO()

    override fun observeChannel(serviceId: Int, channelUrl: String): Flow<ChannelRecord?> = dao.observeOne(serviceId, channelUrl).map { entity ->
        entity?.let { ChannelRecord(it.notificationMode != NotificationMode.DISABLED) }
    }

    override suspend fun subscribe(info: StreamInfo) {
        val subscriptionUrl = if (!info.subChannelUrl.isNullOrEmpty()) info.subChannelUrl else info.uploaderUrl
        if (subscriptionUrl == null) return
        if (dao.findSubscriptionId(info.serviceId, subscriptionUrl) != null) return
        val onSubChannel = !info.subChannelUrl.isNullOrEmpty()
        val entity = SubscriptionEntity(
            serviceId = info.serviceId,
            url = if (onSubChannel) info.subChannelUrl else info.uploaderUrl,
            name = if (onSubChannel) info.subChannelName else info.uploaderName,
            avatarUrl = ImageStrategy.imageListToDbUrl(
                if (onSubChannel) info.subChannelAvatars else info.uploaderAvatars
            ),
            subscriberCount = info.uploaderSubscriberCount
        )
        dao.insert(entity)
    }

    override suspend fun unsubscribe(serviceId: Int, channelUrl: String) {
        dao.deleteSubscription(serviceId, channelUrl)
    }

    override suspend fun setNotificationsEnabled(
        serviceId: Int,
        channelUrl: String,
        enabled: Boolean
    ) {
        dao.updateNotificationMode(
            serviceId,
            channelUrl,
            if (enabled) NotificationMode.ENABLED else NotificationMode.DISABLED
        )
        if (enabled) {
            // Preserve the old notification contract: existing uploads become "seen" immediately,
            // rather than producing a burst of notifications for a newly enabled channel.
            org.schabi.newpipe.local.subscription.SubscriptionManager(context)
                .rememberAllStreamsForMigration(serviceId, channelUrl)
        }
    }
}
