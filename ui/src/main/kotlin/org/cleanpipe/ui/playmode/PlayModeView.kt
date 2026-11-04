package org.cleanpipe.ui.playmode

import android.content.Context
import android.view.View
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import org.cleanpipe.ui.R
import org.cleanpipe.ui.theme.UiScreenTheme
import org.cleanpipe.ui.theme.UiTheme

/** Creates the Play mode screen for the app's activity, which owns the player. */
object PlayModeView {
    @JvmStatic
    fun create(context: Context, model: PlayModeUiModel, actions: PlayModeActions): View {
        return ComposeView(context).apply {
            id = R.id.ui_screen_root
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                UiScreenTheme(UiTheme.DARK, PlayModeAccent) {
                    PlayModeScreen(model, actions, PlayModeAccent)
                }
            }
        }
    }
}
