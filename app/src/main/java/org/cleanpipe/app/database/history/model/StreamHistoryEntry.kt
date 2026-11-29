package org.cleanpipe.app.database.history.model

import androidx.room.ColumnInfo
import androidx.room.Embedded
import java.time.OffsetDateTime
import org.cleanpipe.app.database.stream.model.StreamEntity
import org.cleanpipe.app.util.image.ImageStrategy
import org.schabi.newpipe.extractor.stream.StreamInfoItem

data class StreamHistoryEntry(
    @Embedded
    val streamEntity: StreamEntity,

    @ColumnInfo(name = StreamHistoryEntity.JOIN_STREAM_ID)
    val streamId: Long,

    @ColumnInfo(name = StreamHistoryEntity.STREAM_ACCESS_DATE)
    val accessDate: OffsetDateTime,

    @ColumnInfo(name = StreamHistoryEntity.STREAM_REPEAT_COUNT)
    val repeatCount: Long,

    @ColumnInfo(name = StreamHistoryEntity.STREAM_PLAY_MODE_ACCESS_DATE)
    val playModeAccessDate: OffsetDateTime? = null
) {

    fun toStreamHistoryEntity(): StreamHistoryEntity {
        return StreamHistoryEntity(streamId, accessDate, repeatCount, playModeAccessDate)
    }

    fun hasEqualValues(other: StreamHistoryEntry): Boolean {
        return this.streamEntity.uid == other.streamEntity.uid && streamId == other.streamId &&
            accessDate.isEqual(other.accessDate)
    }

    fun toStreamInfoItem(): StreamInfoItem = StreamInfoItem(
        streamEntity.serviceId,
        streamEntity.url,
        streamEntity.title,
        streamEntity.streamType
    ).apply {
        duration = streamEntity.duration
        uploaderName = streamEntity.uploader
        uploaderUrl = streamEntity.uploaderUrl
        thumbnails = ImageStrategy.dbUrlToImageList(streamEntity.thumbnailUrl)
    }
}
