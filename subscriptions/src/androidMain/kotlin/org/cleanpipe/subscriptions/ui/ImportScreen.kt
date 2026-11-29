package org.cleanpipe.subscriptions.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.fragment.app.viewModels
import org.cleanpipe.subscriptions.ImportSource
import org.cleanpipe.subscriptions.Subscriptions
import org.cleanpipe.subscriptions.resources.Res
import org.cleanpipe.subscriptions.resources.sb_import_confirm
import org.cleanpipe.subscriptions.resources.sb_import_confirm_message
import org.cleanpipe.subscriptions.resources.sb_import_confirm_title
import org.cleanpipe.ui.ComposeScreen
import org.cleanpipe.ui.components.ConfirmDialog
import org.cleanpipe.ui.theme.UiTheme
import org.jetbrains.compose.resources.stringResource

/** Bringing channels in from a YouTube export, a backup or a link, and saving them to a file. */
class ImportScreen : ComposeScreen() {
    private val viewModel: ImportViewModel by viewModels()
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
        val pending = pendingUri
        ImportTabContent(
            viewModel = viewModel,
            onBack = ::goBack,
            onPickImport = { source ->
                chosenSource = source
                pickImport.launch(arrayOf(ANY_MIME))
            },
            onPickExport = { pickExport.launch(viewModel.exportFileName) }
        )
        if (pending != null) {
            ConfirmDialog(
                title = stringResource(Res.string.sb_import_confirm_title),
                message = stringResource(Res.string.sb_import_confirm_message),
                confirmLabel = stringResource(Res.string.sb_import_confirm),
                onConfirm = { chosenSource?.let { viewModel.importFrom(it, pending) } },
                onDismiss = { pendingUri = null }
            )
        }
    }

    private companion object {
        const val BACKUP_MIME = "application/json"
        const val ANY_MIME = "*/*"
    }
}
