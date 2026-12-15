package org.cleanpipe.ui.playmode

import android.content.Context
import android.view.View
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import org.cleanpipe.ui.R
import org.cleanpipe.ui.theme.UiScreenTheme
import org.cleanpipe.ui.theme.UiTheme

/** Creates the standalone Play Mode Radio screen for [PlayModeRadioActivity]. */
object PlayModeRadioView {
    @JvmStatic
    fun create(context: Context, model: PlayModeUiModel, actions: PlayModeActions): View {
        return ComposeView(context).apply {
            id = R.id.ui_screen_root
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                UiScreenTheme(UiTheme.DARK, PlayModeAccent) {
                    PlayModeRadioPage(model, actions)
                }
            }
        }
    }
}
