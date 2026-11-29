package org.cleanpipe.videopage.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState

/**
 * Like Compose's BackHandler, but routed through the page layer: the app's main screen handles
 * Back itself and asks the page first (see [org.cleanpipe.videopage.PageLayer.handleBack]).
 */
@Composable
internal fun PageBackHandler(priority: Int, enabled: Boolean, onBack: () -> Unit) {
    val currentOnBack by rememberUpdatedState(onBack)
    val entry = remember { PageController.BackEntry(priority, enabled) { currentOnBack() } }
    SideEffect { entry.enabled = enabled }
    DisposableEffect(entry) {
        PageController.addBackHandler(entry)
        onDispose { PageController.removeBackHandler(entry) }
    }
}
