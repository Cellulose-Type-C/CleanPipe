package org.schabi.newpipe.core.data

import android.content.Context
import androidx.room.withTransaction
import java.time.OffsetDateTime
import java.time.ZoneOffset
import org.schabi.newpipe.NewPipeDatabase
import org.schabi.newpipe.R
import org.schabi.newpipe.core.settings.AppPreferences
import org.schabi.newpipe.database.history.model.StreamHistoryEntity
import org.schabi.newpipe.database.stream.model.StreamEntity
import org.schabi.newpipe.database.stream.model.StreamStateEntity
import org.schabi.newpipe.extractor.stream.StreamInfo

class RoomHistoryRepository(
    context: Context,
    private val preferences: AppPreferences
) : HistoryRepository {
    private val database = NewPipeDatabase.getInstance(context)
    private val streamDao = database.streamDAO()
    private val stateDao = database.streamStateDAO()
    private val historyDao = database.streamHistoryDAO()

    override suspend fun resumePositionMs(info: StreamInfo): Long? {
        if (!preferences.getBoolean(R.string.enable_playback_resume_key, true)) return null
        val stream = streamDao.findOne(info.serviceId, info.url) ?: return null
        return stateDao.findState(stream.uid)
            ?.takeIf {
                it.isValid(info.duration) &&
                    (info.duration <= 0 || !it.isFinished(info.duration))
            }
            ?.progressMillis
    }

    override suspend fun saveProgress(info: StreamInfo, positionMs: Long) {
        if (!preferences.getBoolean(R.string.enable_watch_history_key, true)) return
        val state = StreamStateEntity(0, positionMs)
        if (!state.isValid(info.duration)) return

        database.withTransaction {
            val streamId = streamDao.findOne(info.serviceId, info.url)?.uid
                ?: streamDao.upsert(StreamEntity(info))
            if (stateDao.updateProgress(streamId, positionMs) == 0) {
                stateDao.insertOrReplace(StreamStateEntity(streamId, positionMs))
            }
        }
    }

    override suspend fun markViewed(info: StreamInfo, inPlayMode: Boolean) {
        if (!preferences.getBoolean(R.string.enable_watch_history_key, true)) return
        val now = OffsetDateTime.now(ZoneOffset.UTC)
        database.withTransaction {
            val streamId = streamDao.upsert(StreamEntity(info))
            val latest = historyDao.getLatestEntry(streamId)
            if (latest == null) {
                historyDao.insert(
                    StreamHistoryEntity(
                        streamUid = streamId,
                        accessDate = now,
                        repeatCount = 1,
                        playModeAccessDate = if (inPlayMode) now else null
                    )
                )
            } else {
                historyDao.delete(latest)
                latest.accessDate = now
                latest.repeatCount += 1
                if (inPlayMode) {
                    latest.playModeAccessDate = now
                }
                historyDao.insert(latest)
            }
        }
    }
}
