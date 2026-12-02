package org.cleanpipe.app.local.history

import android.content.Context
import android.content.SharedPreferences
import androidx.preference.PreferenceManager
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.concurrent.Callable
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.cleanpipe.app.NewPipeDatabase
import org.cleanpipe.app.R
import org.cleanpipe.app.core.playback.queue.PlayQueueItem
import org.cleanpipe.app.database.LocalItem
import org.cleanpipe.app.database.history.model.SearchHistoryEntry
import org.cleanpipe.app.database.history.model.StreamHistoryEntity
import org.cleanpipe.app.database.history.model.StreamHistoryEntry
import org.cleanpipe.app.database.playlist.PlaylistStreamEntry
import org.cleanpipe.app.database.playlist.model.PlaylistStreamEntity
import org.cleanpipe.app.database.stream.StreamStatisticsEntry
import org.cleanpipe.app.database.stream.model.StreamEntity
import org.cleanpipe.app.database.stream.model.StreamStateEntity
import org.cleanpipe.app.util.ExtractorHelper
import org.cleanpipe.extractor.InfoItem
import org.cleanpipe.extractor.stream.StreamInfo
import org.cleanpipe.extractor.stream.StreamInfoItem

class HistoryRecordManager(context: Context) {
    private val database = NewPipeDatabase.getInstance(context)
    private val streamTable = database.streamDAO()
    private val streamHistoryTable = database.streamHistoryDAO()
    private val searchHistoryTable = database.searchHistoryDAO()
    private val streamStateTable = database.streamStateDAO()
    private val sharedPreferences: SharedPreferences =
        PreferenceManager.getDefaultSharedPreferences(context)
    private val searchHistoryKey = context.getString(R.string.enable_search_history_key)
    private val streamHistoryKey = context.getString(R.string.enable_watch_history_key)
    private val streamStateCache = ConcurrentHashMap<String, StreamStateEntity>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // /////////////////////////////////////////////////////
    // Watch History
    // /////////////////////////////////////////////////////

    suspend fun markAsWatched(info: StreamInfoItem): Long? {
        if (!isStreamHistoryEnabled()) return null
        val currentTime = OffsetDateTime.now(ZoneOffset.UTC)
        return withContext(Dispatchers.IO) {
            val completeInfo = if (info.duration < 0) {
                ExtractorHelper.getStreamInfo(info.serviceId, info.url, false)
            } else {
                null
            }
            database.runInTransaction(
                Callable {
                    val duration: Long
                    val streamId: Long
                    if (completeInfo != null) {
                        duration = completeInfo.duration
                        streamId = streamTable.upsert(StreamEntity(completeInfo))
                    } else {
                        duration = info.duration
                        streamId = streamTable.upsert(StreamEntity(info))
                    }

                    val entity = StreamStateEntity(streamId, duration * 1000)
                    streamStateTable.upsert(entity)
                    streamStateCache.remove(streamStateKey(info.serviceId, info.url))

                    val latestEntry = streamHistoryTable.getLatestEntry(streamId)
                    if (latestEntry == null) {
                        streamHistoryTable.insert(StreamHistoryEntity(streamId, currentTime, 0))
                    } else {
                        0L
                    }
                }
            )
        }
    }

    suspend fun onViewed(info: StreamInfo, inPlayMode: Boolean = false): Long? {
        if (!isStreamHistoryEnabled()) return null
        val currentTime = OffsetDateTime.now(ZoneOffset.UTC)
        return withContext(Dispatchers.IO) {
            database.runInTransaction(
                Callable {
                    val streamId = streamTable.upsert(StreamEntity(info))
                    val latestEntry = streamHistoryTable.getLatestEntry(streamId)
                    if (latestEntry != null) {
                        streamHistoryTable.delete(latestEntry)
                        latestEntry.accessDate = currentTime
                        latestEntry.repeatCount = latestEntry.repeatCount + 1
                        if (inPlayMode) {
                            latestEntry.playModeAccessDate = currentTime
                        }
                        streamHistoryTable.insert(latestEntry)
                    } else {
                        streamHistoryTable.insert(
                            StreamHistoryEntity(
                                streamId,
                                currentTime,
                                1,
                                if (inPlayMode) currentTime else null
                            )
                        )
                    }
                }
            )
        }
    }

    suspend fun deleteStreamHistoryAndState(streamId: Long) = withContext(Dispatchers.IO) {
        streamStateTable.deleteState(streamId)
        streamHistoryTable.deleteStreamHistory(streamId)
        streamStateCache.clear()
    }

    suspend fun deleteWholeStreamHistory(): Int = withContext(Dispatchers.IO) {
        streamHistoryTable.deleteAll()
    }

    suspend fun deleteCompleteStreamStateHistory(): Int = withContext(Dispatchers.IO) {
        streamStateTable.deleteAll()
    }

    fun deleteWholeStreamHistoryFuture(): CompletableFuture<Int> = runFuture { deleteWholeStreamHistory() }

    fun deleteCompleteStreamStateHistoryFuture(): CompletableFuture<Int> = runFuture { deleteCompleteStreamStateHistory() }

    fun deleteCompleteSearchHistoryFuture(): CompletableFuture<Int> = runFuture { deleteCompleteSearchHistory() }

    fun removeOrphanedRecordsFuture(): CompletableFuture<Int> = runFuture { removeOrphanedRecords() }

    private fun <T> runFuture(block: suspend () -> T): CompletableFuture<T> {
        val future = CompletableFuture<T>()
        scope.launch {
            try {
                future.complete(block())
            } catch (t: Throwable) {
                future.completeExceptionally(t)
            }
        }
        return future
    }

    val streamHistorySortedById: Flow<List<StreamHistoryEntry>>
        get() = streamHistoryTable.historySortedById.flowOn(Dispatchers.IO)

    val streamStatistics: Flow<List<StreamStatisticsEntry>>
        get() = streamHistoryTable.getStatistics().flowOn(Dispatchers.IO)

    val playModeStreamStatistics: Flow<List<StreamStatisticsEntry>>
        get() = streamHistoryTable.getPlayModeStatistics().flowOn(Dispatchers.IO)

    private fun isStreamHistoryEnabled(): Boolean = sharedPreferences.getBoolean(streamHistoryKey, false)

    // /////////////////////////////////////////////////////
    // Search History
    // /////////////////////////////////////////////////////

    suspend fun onSearched(serviceId: Int, search: String): Long? {
        if (!isSearchHistoryEnabled()) return null
        val currentTime = OffsetDateTime.now(ZoneOffset.UTC)
        val newEntry = SearchHistoryEntry(currentTime, serviceId, search)
        return withContext(Dispatchers.IO) {
            database.runInTransaction(
                Callable {
                    val latestEntry = searchHistoryTable.latestEntry
                    if (latestEntry != null && latestEntry.hasEqualValues(newEntry)) {
                        latestEntry.creationDate = currentTime
                        searchHistoryTable.update(latestEntry).toLong()
                    } else {
                        searchHistoryTable.insert(newEntry)
                    }
                }
            )
        }
    }

    suspend fun deleteSearchHistory(search: String): Int = withContext(Dispatchers.IO) {
        searchHistoryTable.deleteAllWhereQuery(search)
    }

    suspend fun deleteCompleteSearchHistory(): Int = withContext(Dispatchers.IO) {
        searchHistoryTable.deleteAll()
    }

    fun getRelatedSearches(
        query: String,
        similarQueryLimit: Int,
        uniqueQueryLimit: Int
    ): Flow<List<String>> = (
        if (query.isNotEmpty()) {
            searchHistoryTable.getSimilarEntries(query, similarQueryLimit)
        } else {
            searchHistoryTable.getUniqueEntries(uniqueQueryLimit)
        }
        ).flowOn(Dispatchers.IO)

    private fun isSearchHistoryEnabled(): Boolean = sharedPreferences.getBoolean(searchHistoryKey, false)

    // /////////////////////////////////////////////////////
    // Stream State History
    // /////////////////////////////////////////////////////

    suspend fun loadStreamState(queueItem: PlayQueueItem): StreamStateEntity? = withContext(Dispatchers.IO) {
        val info = ExtractorHelper.getStreamInfo(queueItem.serviceId, queueItem.url, false)
        val streamId = streamTable.upsert(StreamEntity(info))
        streamStateTable.getState(streamId).first().firstOrNull()
            ?.takeIf { it.isValid(queueItem.duration) }
    }

    suspend fun loadStreamState(info: StreamInfo): StreamStateEntity? = withContext(Dispatchers.IO) {
        val streamId = streamTable.upsert(StreamEntity(info))
        streamStateTable.getState(streamId).first().firstOrNull()
            ?.takeIf { it.isValid(info.duration) }
    }

    suspend fun saveStreamState(info: StreamInfo, progressMillis: Long) = withContext(Dispatchers.IO) {
        val existing = streamTable.getStream(info.serviceId.toLong(), info.url).first()
        database.runInTransaction {
            val streamId = if (existing.isEmpty()) {
                streamTable.upsert(StreamEntity(info))
            } else {
                existing[0].uid
            }
            val state = StreamStateEntity(streamId, progressMillis)
            if (state.isValid(info.duration)) {
                streamStateTable.upsert(state)
            }
            streamStateCache.remove(streamStateKey(info.serviceId, info.url))
        }
    }

    suspend fun loadStreamState(info: InfoItem): Array<StreamStateEntity?> = withContext(Dispatchers.IO) {
        val entities = streamTable.getStream(info.serviceId.toLong(), info.url).first()
        if (entities.isEmpty()) {
            return@withContext arrayOf(null)
        }
        val states = streamStateTable.getState(entities[0].uid).first()
        arrayOf(states.firstOrNull())
    }

    suspend fun loadStreamStateBatch(items: List<InfoItem>): Map<String, StreamStateEntity> = withContext(Dispatchers.IO) {
        val streamItems = items.filterIsInstance<StreamInfoItem>()
        if (streamItems.isEmpty()) return@withContext emptyMap()
        val entities = streamItems.map { StreamEntity(it) }
        val streamIds = streamTable.upsertAll(entities)
        val statesById = streamStateTable.getStates(streamIds).associateBy { it.streamUid }
        val result = HashMap<String, StreamStateEntity>()
        for (i in streamItems.indices) {
            val item = streamItems[i]
            streamStateCache.remove(streamStateKey(item))
            val state = statesById[entities[i].uid]
            if (state != null && state.isValid(item.duration)) {
                result[streamStateKey(item)] = state
            }
        }
        streamStateCache.putAll(result)
        result
    }

    fun getCachedStreamState(item: InfoItem): StreamStateEntity? = streamStateCache[streamStateKey(item)]

    suspend fun loadLocalStreamStateBatch(items: List<LocalItem>): List<StreamStateEntity?> = withContext(Dispatchers.IO) {
        val streamIds = ArrayList<Long>(items.size)
        val resultIndexes = ArrayList<Int>(items.size)
        val result = ArrayList<StreamStateEntity?>(items.size)
        for (item in items) {
            val streamId = when (item) {
                is StreamStatisticsEntry -> item.streamId

                is PlaylistStreamEntity -> item.streamUid

                is PlaylistStreamEntry -> item.streamId

                else -> {
                    result.add(null)
                    continue
                }
            }
            resultIndexes.add(result.size)
            streamIds.add(streamId)
            result.add(null)
        }
        if (streamIds.isNotEmpty()) {
            val statesById = streamStateTable.getStates(streamIds).associateBy { it.streamUid }
            for (i in streamIds.indices) {
                result[resultIndexes[i]] = statesById[streamIds[i]]
            }
        }
        result
    }

    // /////////////////////////////////////////////////////
    // Utility
    // /////////////////////////////////////////////////////

    suspend fun removeOrphanedRecords(): Int = withContext(Dispatchers.IO) {
        streamTable.deleteOrphans()
    }

    companion object {
        @JvmStatic
        fun streamStateKey(item: InfoItem): String = streamStateKey(item.serviceId, item.url)

        private fun streamStateKey(serviceId: Int, url: String): String = "$serviceId\u0000$url"
    }
}
