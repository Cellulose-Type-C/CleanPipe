package org.cleanpipe.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.rememberNestedScrollInteropConnection
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.fragment.app.Fragment
import org.cleanpipe.ui.components.LocalTabReselectTicks
import org.cleanpipe.ui.components.ScrollAwayHeader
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

    /** Whether the top bar slides away while a list scrolls on; screens with their own handling say no. */
    protected open val hidesHeaderOnScroll: Boolean get() = true

    private var tabReselectTicks by mutableIntStateOf(0)

    /** Called when the user taps this tab again while already at its root. */
    open fun onTabReselected() {
        tabReselectTicks++
    }

    @Composable
    protected abstract fun Content()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val accent = themeAccent(requireContext())
        val uiTheme = theme
        return ComposeView(requireContext()).apply {
            // An id lets the screen's saveable state (scroll positions, open dialogs) survive.
            id = R.id.ui_screen_root
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                // Lets the app react to the screen's lists scrolling (the footer slides away).
                Box(Modifier.nestedScroll(rememberNestedScrollInteropConnection())) {
                    UiScreenTheme(uiTheme, accent) {
                        CompositionLocalProvider(LocalTabReselectTicks provides tabReselectTicks) {
                            ScrollAwayHeader(hidesHeaderOnScroll) { this@ComposeScreen.Content() }
                        }
                    }
                }
            }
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
