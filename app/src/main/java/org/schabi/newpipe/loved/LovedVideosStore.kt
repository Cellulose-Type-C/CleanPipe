package org.schabi.newpipe.loved

import android.content.Context
import io.reactivex.rxjava3.core.Flowable
import io.reactivex.rxjava3.core.Single
import io.reactivex.rxjava3.schedulers.Schedulers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.reactive.asFlow
import kotlinx.coroutines.rx3.asFlowable
import kotlinx.coroutines.rx3.await
import kotlinx.coroutines.rx3.awaitSingle
import kotlinx.coroutines.rx3.awaitSingleOrNull
import kotlinx.coroutines.rx3.rxSingle
import kotlinx.coroutines.withContext
import org.cleanpipe.library.LovedVideos
import org.cleanpipe.library.R
import org.cleanpipe.ui.VideoItem
import org.schabi.newpipe.NewPipeDatabase
import org.schabi.newpipe.database.stream.model.StreamEntity
import org.schabi.newpipe.local.playlist.LocalPlaylistManager
import org.schabi.newpipe.newui.toStreamInfoItem
import org.schabi.newpipe.newui.toVideoItem
import org.schabi.newpipe.player.playqueue.PlayQueueItem

/**
 * Keeps the loved videos in a local playlist named "Loved videos".
 *
 * The playlist is created on the first loved video and hidden from the new Library's playlist
 * list.
 */
class LovedVideosStore private constructor(context: Context) : LovedVideos {
    private val app = context.applicationContext
    private val database by lazy { NewPipeDatabase.getInstance(app) }
    private val local by lazy { LocalPlaylistManager(database) }
    private val playlistName: String get() = app.getString(R.string.lb_loved_videos)

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun entries(): Flow<List<VideoItem>> = local.getPlaylists().asFlow()
        .map { playlists -> playlists.firstOrNull { it.orderingName == playlistName }?.uid }
        .distinctUntilChanged()
        .flatMapLatest { playlistId ->
            if (playlistId == null) {
                flowOf(emptyList<VideoItem>())
            } else {
                local.getPlaylistStreams(playlistId).asFlow()
                    .map { entries ->
                        entries.map { entry ->
                            entry.streamEntity.toVideoItem(entry.progressMillis, entry.joinIndex.toLong())
                        }
                    }
            }
        }
        .flowOn(Dispatchers.Default)

    override fun isLoved(url: String): Flow<Boolean> = entries()
        .map { entries -> entries.any { it.url == url } }
        .distinctUntilChanged()

    override suspend fun toggle(video: VideoItem): Boolean = toggle(StreamEntity(video.toStreamInfoItem()))

    private suspend fun toggle(entity: StreamEntity): Boolean = withContext(Dispatchers.IO) {
        val playlistId = local.getOrCreatePlaylist(playlistName).awaitSingle()
        val entries = local.getPlaylistStreams(playlistId).firstOrError().await()
        val matches = entries.filter { it.streamEntity.url == entity.url }
        if (matches.isEmpty()) {
            val streamId = database.streamDAO().upsert(entity)
            updateEntries(playlistId, listOf(streamId) + entries.map { it.streamId })
            true
        } else {
            updateEntries(playlistId, entries.filterNot { it.streamEntity.url == entity.url }.map { it.streamId })
            false
        }
    }

    override suspend fun remove(video: VideoItem) = withContext(Dispatchers.IO) {
        val playlistId = findPlaylistId() ?: return@withContext
        val entries = local.getPlaylistStreams(playlistId).firstOrError().await()
        // Match by url, not by the row's position: a love toggle renumbers every row, so a
        // position captured when the menu opened can point at the wrong video by now.
        if (entries.none { it.streamEntity.url == video.url }) return@withContext
        updateEntries(playlistId, entries.filterNot { it.streamEntity.url == video.url }.map { it.streamId })
    }

    override suspend fun clear() = withContext(Dispatchers.IO) {
        val playlistId = findPlaylistId() ?: return@withContext
        updateEntries(playlistId, emptyList())
    }

    private suspend fun findPlaylistId(): Long? = local.getPlaylists().firstOrError().await()
        .firstOrNull { it.orderingName == playlistName }?.uid

    private suspend fun updateEntries(playlistId: Long, streamIds: List<Long>) {
        local.updateJoin(playlistId, streamIds).await()
        val picked = local.getIsPlaylistThumbnailPermanent(playlistId) &&
            local.getPlaylistThumbnailStreamId(playlistId) in streamIds
        if (!picked) {
            val cover = local.getAutomaticPlaylistThumbnailStreamId(playlistId)
            local.changePlaylistThumbnail(playlistId, cover, false).awaitSingleOrNull()
        }
    }

    /** Observes [url] for [org.schabi.newpipe.player.PlayModeActivity]. */
    fun observeIsLoved(url: String): Flowable<Boolean> = isLoved(url)
        .asFlowable()
        .onBackpressureLatest()
        .subscribeOn(Schedulers.io())

    /** Toggles [item] for [org.schabi.newpipe.player.PlayModeActivity]; returns the new state. */
    fun toggleRx(item: PlayQueueItem): Single<Boolean> = rxSingle(Dispatchers.IO) {
        toggle(StreamEntity(item))
    }

    companion object {
        @Volatile
        private var instance: LovedVideosStore? = null

        @JvmStatic
        fun get(context: Context): LovedVideosStore = instance ?: synchronized(this) {
            instance ?: LovedVideosStore(context).also { instance = it }
        }
    }
}
