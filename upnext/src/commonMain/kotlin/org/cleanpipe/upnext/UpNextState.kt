package org.cleanpipe.upnext

import java.time.Instant
import org.cleanpipe.ui.VideoItem

/** One playlist entry shown in the Play Mode tab's Playlists section. */
data class PlayModePlaylistItem(
    val id: Long,
    val name: String,
    val thumbnailUrl: String? = null,
    val videoCount: Long = -1L,
    val totalDurationSeconds: Long = -1L,
    val isRemote: Boolean = false,
    val serviceId: Int = 0,
    val remoteUrl: String? = null,
    val uploader: String? = null
)

/** One track entry shown in the Play Mode tab's Songs I listened section. */
data class ListenedSongEntry(
    val video: VideoItem,
    val listenedAt: Instant
)

/**
 * The Play Mode tab's state: user playlists and listened tracks.
 * Null lists indicate the initial database load is still in progress.
 */
data class UpNextState(
    val playlists: List<PlayModePlaylistItem>? = null,
    val songs: List<ListenedSongEntry>? = null,
    val historyEnabled: Boolean = true,
    val playModeIntroSeen: Boolean = true,
    val songsIntroSeen: Boolean = true
)
