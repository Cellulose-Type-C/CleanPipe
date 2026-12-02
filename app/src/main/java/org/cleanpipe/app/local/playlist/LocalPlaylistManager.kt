package org.cleanpipe.app.local.playlist

import java.util.concurrent.Callable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import org.cleanpipe.app.database.AppDatabase
import org.cleanpipe.app.database.playlist.PlaylistDuplicatesEntry
import org.cleanpipe.app.database.playlist.PlaylistMetadataEntry
import org.cleanpipe.app.database.playlist.PlaylistStreamEntry
import org.cleanpipe.app.database.playlist.model.PlaylistEntity
import org.cleanpipe.app.database.playlist.model.PlaylistStreamEntity
import org.cleanpipe.app.database.stream.model.StreamEntity

class LocalPlaylistManager(private val database: AppDatabase) {
    private val streamTable = database.streamDAO()
    private val playlistTable = database.playlistDAO()
    private val playlistStreamTable = database.playlistStreamDAO()

    suspend fun createPlaylist(name: String, streams: List<StreamEntity>): List<Long>? {
        if (streams.isEmpty()) return null
        return withContext(Dispatchers.IO) {
            database.runInTransaction(
                Callable {
                    val streamIds = streamTable.upsertAll(streams)
                    val newPlaylist = PlaylistEntity(0L, name, false, streamIds[0], -1)
                    insertJoinEntities(playlistTable.insert(newPlaylist), streamIds, 0)
                }
            )
        }
    }

    suspend fun appendToPlaylist(playlistId: Long, streams: List<StreamEntity>): List<Long>? = withContext(Dispatchers.IO) {
        val maxJoinIndex = playlistStreamTable.getMaximumIndexOf(playlistId).firstOrNull() ?: return@withContext null
        database.runInTransaction(
            Callable {
                val streamIds = streamTable.upsertAll(streams)
                insertJoinEntities(playlistId, streamIds, maxJoinIndex + 1)
            }
        )
    }

    private fun insertJoinEntities(
        playlistId: Long,
        streamIds: List<Long>,
        indexOffset: Int
    ): List<Long> {
        val joinEntities = streamIds.mapIndexed { index, streamId ->
            PlaylistStreamEntity(playlistId, streamId, index + indexOffset)
        }
        return playlistStreamTable.insertAll(joinEntities)
    }

    suspend fun updateJoin(playlistId: Long, streamIds: List<Long>) = withContext(Dispatchers.IO) {
        val joinEntities = streamIds.mapIndexed { index, streamId ->
            PlaylistStreamEntity(playlistId, streamId, index)
        }
        database.runInTransaction {
            playlistStreamTable.deleteBatch(playlistId)
            playlistStreamTable.insertAll(joinEntities)
        }
    }

    suspend fun updatePlaylists(
        updateItems: List<PlaylistMetadataEntry>,
        deletedItems: List<Long>
    ) = withContext(Dispatchers.IO) {
        val items = updateItems.map { PlaylistEntity(it) }
        database.runInTransaction {
            deletedItems.forEach { playlistTable.deletePlaylist(it) }
            items.forEach { playlistTable.upsertPlaylist(it) }
        }
    }

    fun getDistinctPlaylistStreams(playlistId: Long): Flow<List<PlaylistStreamEntry>> = playlistStreamTable.getStreamsWithoutDuplicates(playlistId).flowOn(Dispatchers.IO)

    fun getPlaylistDuplicates(streamUrl: String): Flow<List<PlaylistDuplicatesEntry>> = playlistStreamTable.getPlaylistDuplicatesMetadata(streamUrl).flowOn(Dispatchers.IO)

    val playlists: Flow<List<PlaylistMetadataEntry>>
        get() = playlistStreamTable.getPlaylistMetadata().flowOn(Dispatchers.IO)

    fun getPlaylistStreams(playlistId: Long): Flow<List<PlaylistStreamEntry>> = playlistStreamTable.getOrderedStreamsOf(playlistId).flowOn(Dispatchers.IO)

    fun getAllPlaylistStreams(): Flow<List<PlaylistStreamEntry>> = playlistStreamTable.getAllOrderedStreams().flowOn(Dispatchers.IO)

    suspend fun renamePlaylist(playlistId: Long, name: String): Int? = modifyPlaylist(playlistId, name, THUMBNAIL_ID_LEAVE_UNCHANGED, false)

    suspend fun changePlaylistThumbnail(
        playlistId: Long,
        thumbnailStreamId: Long,
        isPermanent: Boolean
    ): Int? = modifyPlaylist(playlistId, null, thumbnailStreamId, isPermanent)

    suspend fun getPlaylistThumbnailStreamId(playlistId: Long): Long = withContext(Dispatchers.IO) {
        playlistTable.getPlaylist(playlistId).first().first().thumbnailStreamId
    }

    suspend fun getIsPlaylistThumbnailPermanent(playlistId: Long): Boolean = withContext(Dispatchers.IO) {
        playlistTable.getPlaylist(playlistId).first().first().isThumbnailPermanent
    }

    suspend fun getAutomaticPlaylistThumbnailStreamId(playlistId: Long): Long = withContext(Dispatchers.IO) {
        val streamId = playlistStreamTable.getAutomaticThumbnailStreamId(playlistId).first()
        if (streamId < 0) PlaylistEntity.DEFAULT_THUMBNAIL_ID else streamId
    }

    private suspend fun modifyPlaylist(
        playlistId: Long,
        name: String?,
        thumbnailStreamId: Long,
        isPermanent: Boolean
    ): Int? = withContext(Dispatchers.IO) {
        val playlistEntities = playlistTable.getPlaylist(playlistId).firstOrNull()
        val playlist = playlistEntities?.firstOrNull() ?: return@withContext null
        if (name != null) {
            playlist.name = name
        }
        if (thumbnailStreamId != THUMBNAIL_ID_LEAVE_UNCHANGED) {
            playlist.thumbnailStreamId = thumbnailStreamId
            playlist.isThumbnailPermanent = isPermanent
        }
        playlistTable.update(playlist)
    }

    suspend fun hasPlaylists(): Boolean = withContext(Dispatchers.IO) {
        (playlistTable.count.firstOrNull() ?: 0L) > 0L
    }

    suspend fun getOrCreatePlaylist(name: String): Long = withContext(Dispatchers.IO) {
        playlistTable.getPlaylistByName(name)?.uid
            ?: playlistTable.insert(
                PlaylistEntity(0, name, false, PlaylistEntity.DEFAULT_THUMBNAIL_ID, -1)
            )
    }

    companion object {
        private const val THUMBNAIL_ID_LEAVE_UNCHANGED = -2L
    }
}
