package org.cleanpipe.desktop.ui

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.cleanpipe.ui.VideoItem

internal enum class TopTab { HOME, EXPLORE, SUBSCRIPTIONS, PLAY_MODE, LIBRARY }

internal enum class SettingsPage {
    MAIN,
    YOUTUBE_ACCOUNT,
    CONTENT,
    VIDEO_AUDIO,
    DOWNLOADS,
    NOTIFICATIONS,
    APPEARANCE,
    HISTORY_CACHE,
    BACKUP_RESTORE,
    ADVANCED
}

internal sealed interface DesktopRoute {
    data class Search(val serviceId: Int, val initialQuery: String = "") : DesktopRoute
    data class Channel(val serviceId: Int, val url: String, val name: String) : DesktopRoute
    data class RemotePlaylist(val serviceId: Int, val url: String, val name: String) : DesktopRoute
    data object History : DesktopRoute
    data class LocalPlaylist(
        val isWatchLater: Boolean = false,
        val isLoved: Boolean = false,
        val playlistId: Long? = null
    ) : DesktopRoute
    data object Channels : DesktopRoute
    data class ChannelGroup(val groupId: Long?) : DesktopRoute
    data object ImportExport : DesktopRoute
    data object Downloads : DesktopRoute
    data object Settings : DesktopRoute
    data class SettingsSub(val page: SettingsPage) : DesktopRoute
    data object About : DesktopRoute
}

@Stable
internal class DesktopNavigator {
    var activeTab by mutableStateOf(TopTab.HOME)
    val backStack = mutableStateListOf<DesktopRoute>()

    var addToPlaylistTarget by mutableStateOf<VideoItem?>(null)
    var showSignInDialog by mutableStateOf(false)
    var showPlayMode by mutableStateOf(false)

    val currentRoute: DesktopRoute? get() = backStack.lastOrNull()

    fun selectTab(tab: TopTab) {
        activeTab = tab
        backStack.clear()
    }

    fun push(route: DesktopRoute) {
        if (backStack.lastOrNull() == route) return
        backStack.add(route)
    }

    fun pop(): Boolean {
        if (showPlayMode) {
            showPlayMode = false
            return true
        }
        if (showSignInDialog) {
            showSignInDialog = false
            return true
        }
        if (addToPlaylistTarget != null) {
            addToPlaylistTarget = null
            return true
        }
        if (backStack.isNotEmpty()) {
            backStack.removeAt(backStack.lastIndex)
            return true
        }
        return false
    }
}
