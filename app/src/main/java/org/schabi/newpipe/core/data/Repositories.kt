package org.schabi.newpipe.core.data

import kotlinx.coroutines.flow.Flow
import org.schabi.newpipe.extractor.stream.StreamInfo

interface HistoryRepository {
    suspend fun resumePositionMs(info: StreamInfo): Long?
    suspend fun saveProgress(info: StreamInfo, positionMs: Long)
    suspend fun markViewed(info: StreamInfo, inPlayMode: Boolean = false)
}

interface SubscriptionRepository {
    fun observeChannel(serviceId: Int, channelUrl: String): Flow<ChannelRecord?>
    suspend fun subscribe(info: StreamInfo)
    suspend fun unsubscribe(serviceId: Int, channelUrl: String)
    suspend fun setNotificationsEnabled(serviceId: Int, channelUrl: String, enabled: Boolean)
}

data class ChannelRecord(val notificationsEnabled: Boolean)
