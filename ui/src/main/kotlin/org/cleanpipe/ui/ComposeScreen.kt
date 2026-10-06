package org.cleanpipe.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.fragment.app.Fragment
import org.cleanpipe.ui.theme.UiScreenTheme
import org.cleanpipe.ui.theme.UiTheme
import org.cleanpipe.ui.theme.themeAccent

/**
 * A screen of the app written in Compose. It is a fragment so it takes part in the app's back
 * stack; [Content] draws it in the app's theme.
 */
abstract class ComposeScreen : Fragment() {
    /** The app theme to draw in. */
    protected abstract val theme: UiTheme

    @Composable
    protected abstract fun Content()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val accent = themeAccent(requireContext())
        val uiTheme = theme
        return ComposeView(requireContext()).apply {
            // An id lets the screen's saveable state (scroll positions, open dialogs) survive.
            id = R.id.ui_screen_root
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent { UiScreenTheme(uiTheme, accent) { this@ComposeScreen.Content() } }
        }
    }

    /** Leaves the screen the way the system Back button would. */
    protected fun goBack() {
        // The app's own Back handling decides what is underneath (and whether to close the app).
        @Suppress("DEPRECATION")
        requireActivity().onBackPressed()
    }

    /** Takes this screen off the back stack, for when what it showed is gone. */
    protected fun close() {
        if (isAdded && !parentFragmentManager.isStateSaved) parentFragmentManager.popBackStack()
    }
}
