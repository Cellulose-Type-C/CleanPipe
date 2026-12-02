/*
 * SPDX-FileCopyrightText: 2018-2025 NewPipe contributors <https://newpipe.net>
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package org.cleanpipe.app.local.playlist

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import org.cleanpipe.app.database.AppDatabase
import org.cleanpipe.app.database.playlist.model.PlaylistRemoteEntity
import org.cleanpipe.extractor.playlist.PlaylistInfo

class RemotePlaylistManager(private val database: AppDatabase) {
    private val playlistRemoteTable = database.playlistRemoteDAO()

    val playlists: Flow<List<PlaylistRemoteEntity>>
        get() = playlistRemoteTable.playlists.flowOn(Dispatchers.IO)

    fun getPlaylist(playlistId: Long): Flow<PlaylistRemoteEntity> = playlistRemoteTable.getPlaylist(playlistId).flowOn(Dispatchers.IO)

    fun getPlaylist(info: PlaylistInfo): Flow<List<PlaylistRemoteEntity>> = playlistRemoteTable.getPlaylist(info.serviceId.toLong(), info.url)
        .flowOn(Dispatchers.IO)

    suspend fun deletePlaylist(playlistId: Long): Int = withContext(Dispatchers.IO) {
        playlistRemoteTable.deletePlaylist(playlistId)
    }

    suspend fun updatePlaylists(
        updateItems: List<PlaylistRemoteEntity>,
        deletedItems: List<Long>
    ) = withContext(Dispatchers.IO) {
        database.runInTransaction {
            deletedItems.forEach { playlistRemoteTable.deletePlaylist(it) }
            updateItems.forEach { playlistRemoteTable.upsert(it) }
        }
    }

    suspend fun onBookmark(playlistInfo: PlaylistInfo): Long = withContext(Dispatchers.IO) {
        val playlist = PlaylistRemoteEntity(playlistInfo)
        playlistRemoteTable.upsert(playlist)
    }

    suspend fun onUpdate(playlistId: Long, playlistInfo: PlaylistInfo): Int = withContext(Dispatchers.IO) {
        val playlist = PlaylistRemoteEntity(playlistInfo).apply { uid = playlistId }
        playlistRemoteTable.update(playlist)
    }
}
