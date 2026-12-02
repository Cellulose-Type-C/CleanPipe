package org.cleanpipe.app.local.bookmark

import java.util.Comparator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import org.cleanpipe.app.database.playlist.PlaylistLocalItem
import org.cleanpipe.app.database.playlist.PlaylistMetadataEntry
import org.cleanpipe.app.database.playlist.model.PlaylistRemoteEntity
import org.cleanpipe.app.local.playlist.LocalPlaylistManager
import org.cleanpipe.app.local.playlist.RemotePlaylistManager

/**
 * Takes care of remote and local playlists at once, hence "merged".
 */
object MergedPlaylistManager {
    fun getMergedOrderedPlaylists(
        localPlaylistManager: LocalPlaylistManager,
        remotePlaylistManager: RemotePlaylistManager
    ): Flow<List<PlaylistLocalItem>> = combine(
        localPlaylistManager.playlists,
        remotePlaylistManager.playlists,
        ::merge
    )

    /**
     * Merge localPlaylists and remotePlaylists by the display index.
     * If two items have the same display index, sort them in `CASE_INSENSITIVE_ORDER`.
     */
    @JvmStatic
    fun merge(
        localPlaylists: List<PlaylistMetadataEntry?>,
        remotePlaylists: List<PlaylistRemoteEntity?>
    ): List<PlaylistLocalItem> {
        val local = localPlaylists.filterNotNull()
        val remote = remotePlaylists.filterNotNull()
        val result = ArrayList<PlaylistLocalItem>(local.size + remote.size)
        val itemsWithSameIndex = ArrayList<PlaylistLocalItem>()

        var i = 0
        var j = 0
        while (i < local.size) {
            while (j < remote.size) {
                if ((remote[j].displayIndex ?: 0L) <= (local[i].displayIndex ?: 0L)) {
                    addItem(result, remote[j], itemsWithSameIndex)
                    j++
                } else {
                    break
                }
            }
            addItem(result, local[i], itemsWithSameIndex)
            i++
        }
        while (j < remote.size) {
            addItem(result, remote[j], itemsWithSameIndex)
            j++
        }
        addItemsWithSameIndex(result, itemsWithSameIndex)

        return result
    }

    private fun addItem(
        result: MutableList<PlaylistLocalItem>,
        item: PlaylistLocalItem,
        itemsWithSameIndex: MutableList<PlaylistLocalItem>
    ) {
        if (itemsWithSameIndex.isNotEmpty() &&
            itemsWithSameIndex[0].displayIndex != item.displayIndex
        ) {
            addItemsWithSameIndex(result, itemsWithSameIndex)
            itemsWithSameIndex.clear()
        }
        itemsWithSameIndex.add(item)
    }

    private fun addItemsWithSameIndex(
        result: MutableList<PlaylistLocalItem>,
        itemsWithSameIndex: MutableList<PlaylistLocalItem>
    ) {
        itemsWithSameIndex.sortWith(
            Comparator.comparing(
                PlaylistLocalItem::orderingName,
                Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)
            )
        )
        result.addAll(itemsWithSameIndex)
    }
}
