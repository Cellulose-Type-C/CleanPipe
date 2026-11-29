package org.cleanpipe.ui.downloads

import android.content.Context
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import kotlinx.coroutines.flow.StateFlow
import org.cleanpipe.ui.R
import org.cleanpipe.ui.theme.UiScreenTheme
import org.cleanpipe.ui.theme.UiTheme
import org.cleanpipe.ui.theme.themeAccent

/** The app supplies data and actions; these views use the shared CleanPipe design. */
object DownloadViews {
    fun setup(
        context: Context,
        theme: UiTheme,
        state: StateFlow<DownloadSetupState>,
        onSave: (Int, String) -> Unit,
        onRetry: () -> Unit,
        onClose: () -> Unit
    ): View = compose(context, theme) {
        val model by state.collectAsState()
        DownloadSetupSheet(model, onSave, onRetry, onClose)
    }

    /** The box above the footer: it asks to confirm a download, then shows its progress. */
    fun footer(
        context: Context,
        theme: UiTheme,
        state: StateFlow<DownloadFooterState?>,
        onConfirm: () -> Unit,
        onCancel: () -> Unit,
        onOpen: () -> Unit,
        onDismiss: () -> Unit
    ): View = compose(context, theme) {
        val model by state.collectAsState()
        model?.let { DownloadFooterBox(it, onConfirm, onCancel, onOpen, onDismiss) }
    }

    fun downloads(
        context: Context,
        theme: UiTheme,
        state: StateFlow<DownloadsState>,
        onBack: () -> Unit,
        onAction: (String, DownloadAction) -> Unit
    ): View = compose(context, theme) {
        val model by state.collectAsState()
        DownloadsPage(model, onBack, onAction)
    }

    private fun compose(context: Context, theme: UiTheme, content: @Composable () -> Unit): View = ComposeView(context).apply {
        id = R.id.ui_screen_root
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        setContent { UiScreenTheme(theme, themeAccent(context), content) }
    }
}
