package org.cleanpipe.subscriptions.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.viewModels
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.cleanpipe.subscriptions.ImportSource
import org.cleanpipe.subscriptions.R
import org.cleanpipe.subscriptions.Subscriptions
import org.cleanpipe.ui.ComposeScreen
import org.cleanpipe.ui.components.ConfirmDialog
import org.cleanpipe.ui.components.Divider
import org.cleanpipe.ui.components.ProgressLine
import org.cleanpipe.ui.components.ScreenTopBar
import org.cleanpipe.ui.components.TextPromptDialog
import org.cleanpipe.ui.theme.LocalUiColors
import org.cleanpipe.ui.theme.UiIcons
import org.cleanpipe.ui.theme.UiTheme

/** Bringing channels in from a YouTube export, a backup or a link, and saving them to a file. */
class ImportScreen : ComposeScreen() {
    private val viewModel: ImportViewModel by viewModels()

    /** The file the user picked is kept until they confirm; null when nothing waits. */
    private var chosenSource: ImportSource? = null

    private val pickImport = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) askToImport(uri)
    }

    private val pickExport = registerForActivityResult(ActivityResultContracts.CreateDocument(BACKUP_MIME)) { uri ->
        if (uri != null) {
            keepAccess(uri, write = true)
            viewModel.exportTo(uri.toString())
        }
    }

    override val theme: UiTheme
        get() = Subscriptions.host.theme

    private var pendingUri by mutableStateOf<String?>(null)

    private fun askToImport(uri: Uri) {
        keepAccess(uri, write = false)
        pendingUri = uri.toString()
    }

    /** The import runs later in the background, so the file's permission has to outlast this screen. */
    private fun keepAccess(uri: Uri, write: Boolean) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or if (write) Intent.FLAG_GRANT_WRITE_URI_PERMISSION else 0
        try {
            requireContext().contentResolver.takePersistableUriPermission(uri, flags)
        } catch (e: SecurityException) {
            // Not every provider offers a lasting grant; the one for this session still works.
        }
    }

    @Composable
    override fun Content() {
        val colors = LocalUiColors.current
        val channelCount by viewModel.channelCount.collectAsStateWithLifecycle()
        val following by viewModel.following.collectAsStateWithLifecycle()
        var askLink by rememberSaveable { mutableStateOf(false) }
        val pending = pendingUri

        Column(Modifier.fillMaxSize().background(colors.page)) {
            ScreenTopBar(stringResource(R.string.sb_import_title), onBack = ::goBack)
            if (following) ProgressLine(null)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 4.dp, bottom = 16.dp)) {
                SectionLabel(stringResource(R.string.sb_import_section), Modifier.padding(top = 8.dp, bottom = 4.dp))
                ImportRow(
                    UiIcons.FileDownload,
                    stringResource(R.string.sb_import_youtube),
                    stringResource(R.string.sb_import_youtube_message)
                ) {
                    chosenSource = ImportSource.YOUTUBE_EXPORT
                    pickImport.launch(arrayOf(ANY_MIME))
                }
                ImportRow(
                    UiIcons.Upload,
                    stringResource(R.string.sb_import_backup),
                    stringResource(R.string.sb_import_backup_message)
                ) {
                    chosenSource = ImportSource.BACKUP
                    pickImport.launch(arrayOf(ANY_MIME))
                }
                ImportRow(
                    UiIcons.Link,
                    stringResource(R.string.sb_import_link),
                    stringResource(R.string.sb_import_link_message),
                    enabled = !following
                ) { askLink = true }
                Divider(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp))
                SectionLabel(stringResource(R.string.sb_export_section), Modifier.padding(top = 16.dp, bottom = 4.dp))
                ImportRow(
                    UiIcons.Download,
                    stringResource(R.string.sb_export),
                    if (channelCount > 0) stringResource(R.string.sb_export_message, channelCount) else stringResource(R.string.sb_export_message_empty),
                    enabled = channelCount > 0
                ) { pickExport.launch(viewModel.exportFileName) }
            }
        }

        if (pending != null) {
            ConfirmDialog(
                title = stringResource(R.string.sb_import_confirm_title),
                message = stringResource(R.string.sb_import_confirm_message),
                confirmLabel = stringResource(R.string.sb_import_confirm),
                onConfirm = { chosenSource?.let { viewModel.importFrom(it, pending) } },
                onDismiss = { pendingUri = null }
            )
        }
        if (askLink) {
            TextPromptDialog(
                title = stringResource(R.string.sb_link_title),
                confirmLabel = stringResource(R.string.sb_follow),
                placeholder = stringResource(R.string.sb_link_hint),
                onConfirm = viewModel::follow,
                onDismiss = { askLink = false }
            )
        }
    }

    private companion object {
        const val BACKUP_MIME = "application/json"
        const val ANY_MIME = "*/*"
    }
}

@Composable
private fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        color = LocalUiColors.current.textSecondary,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = modifier.padding(horizontal = 16.dp)
    )
}

/** A way to bring channels in or out: an icon in a soft circle, a title and a line saying more. */
@Composable
private fun ImportRow(icon: ImageVector, title: String, message: String, enabled: Boolean = true, onClick: () -> Unit) {
    val colors = LocalUiColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(40.dp).clip(CircleShape).background(colors.card)) {
            Icon(icon, contentDescription = null, tint = if (enabled) colors.textPrimary else colors.textTertiary, modifier = Modifier.size(20.dp))
        }
        Column(Modifier.weight(1f).padding(start = 16.dp)) {
            Text(title, color = if (enabled) colors.textPrimary else colors.textTertiary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Text(message, color = colors.textSecondary, fontSize = 12.5.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 1.dp))
        }
    }
}
