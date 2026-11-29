package org.cleanpipe.library

import androidx.fragment.app.Fragment
import org.cleanpipe.library.ui.HistoryScreen
import org.cleanpipe.library.ui.LibraryScreen
import org.cleanpipe.library.ui.PlaylistScreen

actual object Library {
    @Volatile
    private var installedHost: LibraryHost? = null

    internal actual val host: LibraryHost
        get() = checkNotNull(installedHost) { "Library.install() must be called before use" }

    actual fun install(host: LibraryHost) {
        installedHost = host
    }

    fun newScreen(): Fragment = LibraryScreen()

    fun historyScreen(): Fragment = HistoryScreen()

    fun watchLaterScreen(): Fragment = PlaylistScreen.watchLater()

    fun lovedScreen(): Fragment = PlaylistScreen.loved()

    /** The page of the local playlist [playlistId]. */
    fun playlistScreen(playlistId: Long): Fragment = PlaylistScreen.playlist(playlistId)

    /** Whether [fragment] is the Library tab itself (not one of its pages). */
    fun isLibraryTab(fragment: Fragment?): Boolean = fragment is LibraryScreen

    /** Whether [fragment] is the Library tab or one of its pages. */
    fun isLibraryScreen(fragment: Fragment?): Boolean =
        fragment is LibraryScreen || fragment is HistoryScreen || fragment is PlaylistScreen
}
