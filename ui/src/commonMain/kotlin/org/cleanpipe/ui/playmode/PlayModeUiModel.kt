package org.cleanpipe.ui.playmode

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** How Play mode repeats the queue. */
enum class PlayModeRepeat { OFF, ONE, ALL }

/** The lyrics view's load state. */
enum class PlayModeLyricsStatus { IDLE, LOADING, READY, INSTRUMENTAL, NOT_FOUND, ERROR }

/**
 * One lyric line. [startMs] is the line's time stamp, or negative when the lyrics are unsynced
 * plain text and cannot follow playback.
 */
data class PlayModeLyricLine(val startMs: Long, val text: String)

/** One row in the Play mode queue. */
data class PlayModeQueueItem(
    val url: String,
    val title: String,
    val uploader: String,
    val thumbnailUrl: String?,
    val durationSeconds: Long,
    val addedBy: String? = null
)

/** The channel behind the current track, shown below the main player. */
data class PlayModeChannel(
    val serviceId: Int,
    val url: String,
    val name: String,
    val avatarUrl: String?,
    val bannerUrl: String?,
    val subscriberCount: Long,
    val description: String,
    val verified: Boolean
)

/** A related stream that can start a new Play Mode queue. */
data class PlayModeSuggestion(
    val serviceId: Int,
    val url: String,
    val title: String,
    val uploader: String,
    val uploaderUrl: String?,
    val thumbnailUrl: String?,
    val durationSeconds: Long
)

/** A local or remote playlist that Play mode can open or save the current track to. */
sealed interface PlayModePlaylist {
    val name: String

    data class Local(
        val uid: Long,
        override val name: String,
        val streamCount: Long
    ) : PlayModePlaylist

    data class Remote(
        val serviceId: Int,
        val url: String,
        override val name: String
    ) : PlayModePlaylist
}

/** One track shown inside the dedicated mobile Radio Page. */
data class PlayModeRadioTrack(
    val serviceId: Int,
    val url: String,
    val title: String,
    val uploader: String,
    val uploaderUrl: String?,
    val thumbnailUrl: String?,
    val durationSeconds: Long
)

/** One participant connected to an active Live Jam room. */
data class PlayModeJamParticipant(
    val id: String,
    val name: String,
    val isHost: Boolean,
    val isSelf: Boolean
)

/** Status of the `/healthz` server reachability test on the Live Jam setup screen. */
enum class PlayModeJamHealthStatus { IDLE, CHECKING, REACHABLE, FAILED }

/**
 * The Play mode screen's state. The player writes to it from the app module, Compose reads it.
 * Every property is snapshot state, so a change on the main thread recomposes only the affected
 * parts of the screen.
 */
class PlayModeUiModel {
    var hasItem by mutableStateOf(false)
    /** Identity of the current track; used to trigger lyrics loads independently of the title. */
    var trackUrl by mutableStateOf<String?>(null)
    var title by mutableStateOf("")
    var uploader by mutableStateOf("")
    /** The playlist or queue the video is playing from, shown above its title. */
    var queueTitle by mutableStateOf("")
    var thumbnailUrl by mutableStateOf<String?>(null)
    var loved by mutableStateOf(false)
    var channel by mutableStateOf<PlayModeChannel?>(null)
    var suggestions by mutableStateOf<List<PlayModeSuggestion>>(emptyList())
    var suggestionsLoading by mutableStateOf(false)
    var playing by mutableStateOf(false)
    var ended by mutableStateOf(false)
    var buffering by mutableStateOf(false)
    var positionMs by mutableLongStateOf(0L)
    var durationMs by mutableLongStateOf(0L)
    var shuffled by mutableStateOf(false)
    var repeatMode by mutableStateOf(PlayModeRepeat.OFF)
    var playbackSpeed by mutableFloatStateOf(1f)
    var queue by mutableStateOf<List<PlayModeQueueItem>>(emptyList())
    var queueIndex by mutableIntStateOf(0)
    var playlists by mutableStateOf<List<PlayModePlaylist>>(emptyList())
    var playlistsLoading by mutableStateOf(false)
    var lyricsStatus by mutableStateOf(PlayModeLyricsStatus.IDLE)
    var lyrics by mutableStateOf<List<PlayModeLyricLine>>(emptyList())
    var radioPageOpen by mutableStateOf(false)
    var radioActive by mutableStateOf(false)
    var radioLoading by mutableStateOf(false)
    var radioLoadingMore by mutableStateOf(false)
    var radioIsArtist by mutableStateOf(false)
    var radioStationName by mutableStateOf("")
    var radioSeedTitle by mutableStateOf("")
    var radioSeedUploader by mutableStateOf("")
    var radioCoverUrl by mutableStateOf<String?>(null)
    var radioTracks by mutableStateOf<List<PlayModeRadioTrack>>(emptyList())
    var radioSavedPlaylist by mutableStateOf(false)
    var jamSheetOpen by mutableStateOf(false)
    var jamActive by mutableStateOf(false)
    var jamConnecting by mutableStateOf(false)
    var jamReconnecting by mutableStateOf(false)
    var jamRoomCode by mutableStateOf("")
    var jamServerUrl by mutableStateOf("")
    var jamServerHost by mutableStateOf("")
    var jamDefaultServerUrl by mutableStateOf("")
    var jamDisplayName by mutableStateOf("")
    var jamLastRoomCode by mutableStateOf("")
    var jamIsHost by mutableStateOf(false)
    var jamGuestsCanControl by mutableStateOf(false)
    var jamPasswordProtected by mutableStateOf(false)
    var jamParticipants by mutableStateOf<List<PlayModeJamParticipant>>(emptyList())
    var jamInviteLink by mutableStateOf("")
    var jamError by mutableStateOf<String?>(null)
    var jamErrorCode by mutableStateOf<String?>(null)
    var jamReconnectCountdownSec by mutableIntStateOf(0)
    var jamReconnectAttempt by mutableIntStateOf(0)
    var jamMaxReconnectAttempts by mutableIntStateOf(5)
    var jamSyncRttMs by mutableLongStateOf(-1L)
    var jamSyncOffsetMs by mutableLongStateOf(0L)
    var jamLastSyncAtMs by mutableLongStateOf(0L)
    var jamServerVersion by mutableStateOf("")
    var jamProtocolVersion by mutableIntStateOf(2)
    var jamHealthStatus by mutableStateOf(PlayModeJamHealthStatus.IDLE)
    var jamHealthMessage by mutableStateOf<String?>(null)
    var jamHealthExtractedCode by mutableStateOf<String?>(null)
    var jamHealthNormalizedUrl by mutableStateOf<String?>(null)
    var jamPrefillCode by mutableStateOf("")
    var jamPrefillServer by mutableStateOf("")

    val nextQueueItem: PlayModeQueueItem?
        get() = queue.getOrNull(queueIndex + 1)
}
