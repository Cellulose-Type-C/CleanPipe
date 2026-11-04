package org.cleanpipe.ui.downloads

import android.content.Context
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.StateFlow
import org.cleanpipe.ui.R
import org.cleanpipe.ui.components.ConfirmDialog
import org.cleanpipe.ui.theme.*

enum class DownloadKind { VIDEO, AUDIO, SUBTITLES }
enum class DownloadStatus { DOWNLOADING, WAITING, PAUSED, PROCESSING, FAILED, COMPLETED }
enum class DownloadAction { TOGGLE, RETRY, OPEN, SHARE, REMOVE, DELETE }
data class DownloadChoice(val id: Int, val kind: DownloadKind, val title: String, val detail: String,
    /** Estimated download size, such as "24 MB". Empty when not known. */
    val size: String = "")
data class DownloadSetupState(val title: String = "", val choices: List<DownloadChoice> = emptyList(),
    val loading: Boolean = true, val busy: Boolean = false, val error: Boolean = false)
data class DownloadRow(val id: String, val name: String, val kind: DownloadKind, val status: DownloadStatus,
    val progress: Float?, val size: String, val canToggle: Boolean, val error: String? = null)
data class DownloadsState(val rows: List<DownloadRow> = emptyList(), val loading: Boolean = true)

/** What the box in the footer is doing: asking for confirmation, then following the download. */
enum class FooterPhase { CONFIRM, DOWNLOADING, PROCESSING, DONE, FAILED }

/**
 * The footer box. [detail] is the line under the title (the format and folder when asking, the sizes
 * while downloading), [progress] is null while it cannot be known, and [message] says what went wrong.
 */
data class DownloadFooterState(val phase: FooterPhase, val title: String, val detail: String = "",
    val progress: Float? = null, val message: String? = null)

/** The app supplies data and actions; these views use the shared CleanPipe design. */
object DownloadViews {
    fun setup(context: Context, theme: UiTheme, state: StateFlow<DownloadSetupState>,
        onSave: (Int, String) -> Unit, onRetry: () -> Unit, onClose: () -> Unit): View = compose(context, theme) {
        val model by state.collectAsState()
        Setup(model, onSave, onRetry, onClose)
    }
    /** The box above the footer: it asks to confirm a download, then shows its progress. */
    fun footer(context: Context, theme: UiTheme, state: StateFlow<DownloadFooterState?>,
        onConfirm: () -> Unit, onCancel: () -> Unit, onOpen: () -> Unit, onDismiss: () -> Unit): View = compose(context, theme) {
        val model by state.collectAsState()
        model?.let { Footer(it, onConfirm, onCancel, onOpen, onDismiss) }
    }
    fun downloads(context: Context, theme: UiTheme, state: StateFlow<DownloadsState>,
        onBack: () -> Unit, onAction: (String, DownloadAction) -> Unit): View = compose(context, theme) {
        val model by state.collectAsState()
        Downloads(model, onBack, onAction)
    }
    private fun compose(context: Context, theme: UiTheme, content: @Composable () -> Unit): View = ComposeView(context).apply {
        id = R.id.ui_screen_root
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        setContent { UiScreenTheme(theme, themeAccent(context), content) }
    }
}

@Composable
private fun Setup(state: DownloadSetupState, onSave: (Int, String) -> Unit, onRetry: () -> Unit, onClose: () -> Unit) {
    val colors = LocalUiColors.current
    var selected by rememberSaveable { mutableIntStateOf(-1) }
    var name by rememberSaveable { mutableStateOf("") }
    var kind by rememberSaveable { mutableStateOf(DownloadKind.VIDEO) }
    LaunchedEffect(state.title, state.choices) {
        if (name.isEmpty()) name = state.title
        if (state.choices.none { it.kind == kind }) kind = state.choices.firstOrNull()?.kind ?: DownloadKind.VIDEO
        if (state.choices.none { it.id == selected }) selected = state.choices.firstOrNull { it.kind == kind }?.id ?: -1
    }
    Column(Modifier.fillMaxWidth().background(colors.sheet).navigationBarsPadding().imePadding()
        .verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(Modifier.size(36.dp, 4.dp).align(Alignment.CenterHorizontally).background(colors.sheetHandle, RoundedCornerShape(2.dp)))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.dl_save_offline), fontSize = 24.sp, fontWeight = FontWeight.Bold,
                color = colors.textPrimary, modifier = Modifier.weight(1f))
            TextButton(onClick = onClose, enabled = !state.busy) { Text(stringResource(R.string.ui_cancel)) }
        }
        if (state.loading) {
            CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
            Body(stringResource(R.string.dl_loading_formats))
        } else if (state.error || state.choices.isEmpty()) {
            Body(stringResource(R.string.dl_formats_error))
            Button(onClick = onRetry) { Text(stringResource(R.string.dl_retry)) }
        } else {
            Text(state.title, color = colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis,
                fontSize = 16.sp, fontFamily = LibronFontFamily)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DownloadKind.entries.filter { candidate -> state.choices.any { it.kind == candidate } }.forEach { candidate ->
                    FilterChip(selected = kind == candidate, enabled = !state.busy, onClick = {
                        kind = candidate
                        selected = state.choices.first { it.kind == kind }.id
                    }, label = { Text(kindName(candidate)) })
                }
            }
            state.choices.filter { it.kind == kind }.forEach { choice ->
                Surface(color = if (choice.id == selected) colors.accent.copy(alpha = 0.13f) else colors.card,
                    shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth().clickable(enabled = !state.busy) { selected = choice.id }) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = choice.id == selected, onClick = null, enabled = !state.busy)
                        Column(Modifier.padding(start = 12.dp).weight(1f)) {
                            Text(choice.title, color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
                            Body(choice.detail)
                        }
                        if (choice.size.isNotEmpty()) {
                            Text(choice.size, color = colors.textSecondary, fontSize = 12.sp,
                                fontFamily = LibronFontFamily, modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                }
            }
            OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, enabled = !state.busy,
                label = { Text(stringResource(R.string.dl_file_name)) }, modifier = Modifier.fillMaxWidth())
            Body(stringResource(R.string.dl_choose_location_hint))
            Button(onClick = { onSave(selected, name.trim()) }, enabled = selected >= 0 && name.isNotBlank() && !state.busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(if (state.busy) R.string.dl_starting else R.string.dl_choose_location))
            }
        }
    }
}

@Composable
private fun Downloads(state: DownloadsState, onBack: () -> Unit, onAction: (String, DownloadAction) -> Unit) {
    val colors = LocalUiColors.current
    var completed by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var confirm by remember { mutableStateOf<Pair<DownloadRow, DownloadAction>?>(null) }
    val visible = state.rows.filter { (it.status == DownloadStatus.COMPLETED) == completed && it.name.contains(query, true) }
    Column(Modifier.fillMaxSize().background(colors.page).systemBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(UiIcons.Back, stringResource(R.string.dl_back), tint = colors.textPrimary) }
            Text(stringResource(R.string.dl_downloads), fontSize = 26.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
        }
        Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = !completed, onClick = { completed = false }, label = {
                Text(stringResource(R.string.dl_active_count, state.rows.count { it.status != DownloadStatus.COMPLETED }))
            })
            FilterChip(selected = completed, onClick = { completed = true }, label = {
                Text(stringResource(R.string.dl_completed_count, state.rows.count { it.status == DownloadStatus.COMPLETED }))
            })
        }
        OutlinedTextField(value = query, onValueChange = { query = it }, singleLine = true,
            placeholder = { Text(stringResource(R.string.dl_search)) }, shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp))
        if (state.loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else if (visible.isEmpty()) {
            Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(UiIcons.Download, null, tint = colors.textTertiary, modifier = Modifier.size(48.dp))
                Spacer(Modifier.height(16.dp))
                Text(stringResource(if (query.isNotBlank()) R.string.dl_no_results else if (completed) R.string.dl_no_completed else R.string.dl_no_active),
                    color = colors.textPrimary, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                Body(stringResource(R.string.dl_empty_hint))
            }
        } else {
            LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(visible, key = { it.id }) { row ->
                    DownloadCard(row) { action ->
                        if (action == DownloadAction.DELETE || action == DownloadAction.REMOVE) confirm = row to action
                        else onAction(row.id, action)
                    }
                }
            }
        }
    }
    confirm?.let { (row, action) ->
        ConfirmDialog(title = stringResource(if (action == DownloadAction.REMOVE) R.string.dl_remove else R.string.dl_delete),
            message = stringResource(if (action == DownloadAction.REMOVE) R.string.dl_remove_hint else R.string.dl_delete_hint, row.name),
            confirmLabel = stringResource(if (action == DownloadAction.REMOVE) R.string.dl_remove else R.string.dl_delete),
            onConfirm = { onAction(row.id, action) }, onDismiss = { confirm = null })
    }
}

@Composable
private fun Footer(state: DownloadFooterState, onConfirm: () -> Unit, onCancel: () -> Unit, onOpen: () -> Unit, onDismiss: () -> Unit) {
    val colors = LocalUiColors.current
    val running = state.phase == FooterPhase.DOWNLOADING || state.phase == FooterPhase.PROCESSING
    Surface(color = colors.sheet, shape = RoundedCornerShape(20.dp), shadowElevation = 8.dp, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(UiIcons.Download, null, tint = if (state.phase == FooterPhase.FAILED) MaterialTheme.colorScheme.error else colors.accent,
                    modifier = Modifier.size(22.dp))
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(state.title, color = colors.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(footerStatus(state), color = if (state.phase == FooterPhase.FAILED) MaterialTheme.colorScheme.error else colors.textSecondary,
                        fontSize = 13.sp, fontFamily = LibronFontFamily, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                when (state.phase) {
                    FooterPhase.CONFIRM -> {
                        TextButton(onClick = onCancel) { Text(stringResource(R.string.ui_cancel)) }
                        Button(onClick = onConfirm) { Text(stringResource(R.string.dl_footer_download)) }
                    }
                    else -> {
                        TextButton(onClick = onOpen) { Text(stringResource(R.string.dl_footer_view)) }
                        // Closing the box never stops a download: the Downloads page still has it
                        if (!running) TextButton(onClick = onDismiss) { Text(stringResource(R.string.dl_footer_close)) }
                    }
                }
            }
            when (state.phase) {
                FooterPhase.DOWNLOADING -> if (state.progress == null) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                } else {
                    LinearProgressIndicator(progress = { state.progress }, modifier = Modifier.fillMaxWidth())
                }
                FooterPhase.PROCESSING -> LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                FooterPhase.DONE -> LinearProgressIndicator(progress = { 1f }, modifier = Modifier.fillMaxWidth())
                else -> Unit
            }
        }
    }
}

@Composable
private fun footerStatus(state: DownloadFooterState): String = when (state.phase) {
    FooterPhase.CONFIRM -> state.detail
    FooterPhase.DOWNLOADING -> listOfNotNull(state.progress?.let { "${(it * 100).toInt()}%" }, state.detail.ifEmpty { null }).joinToString(" · ")
        .ifEmpty { stringResource(R.string.dl_downloading) }
    FooterPhase.PROCESSING -> stringResource(R.string.dl_processing)
    FooterPhase.DONE -> stringResource(R.string.dl_completed)
    FooterPhase.FAILED -> state.message ?: stringResource(R.string.dl_failed)
}

@Composable
private fun DownloadCard(row: DownloadRow, onAction: (DownloadAction) -> Unit) {
    val colors = LocalUiColors.current
    var menu by remember { mutableStateOf(false) }
    val done = row.status == DownloadStatus.COMPLETED
    Surface(color = colors.card, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(UiIcons.Download, null, tint = colors.accent, modifier = Modifier.size(24.dp))
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(row.name, color = colors.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Body(kindName(row.kind))
                }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(UiIcons.More, stringResource(R.string.dl_more), tint = colors.textPrimary) }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        if (done) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.dl_share)) }, onClick = { menu = false; onAction(DownloadAction.SHARE) })
                            DropdownMenuItem(text = { Text(stringResource(R.string.dl_remove)) }, onClick = { menu = false; onAction(DownloadAction.REMOVE) })
                        }
                        DropdownMenuItem(enabled = done || row.canToggle,
                            text = { Text(stringResource(if (done) R.string.dl_delete else R.string.dl_cancel_download)) },
                            onClick = { menu = false; onAction(DownloadAction.DELETE) })
                    }
                }
            }
            if (!done) {
                if (row.progress == null && (row.status == DownloadStatus.DOWNLOADING || row.status == DownloadStatus.PROCESSING)) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                } else LinearProgressIndicator(progress = { row.progress ?: 0f }, modifier = Modifier.fillMaxWidth())
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(statusName(row.status), color = if (row.status == DownloadStatus.FAILED) MaterialTheme.colorScheme.error else colors.textPrimary, fontSize = 13.sp)
                    Body(row.size)
                    if (row.error != null) Body(row.error)
                    else if (row.status == DownloadStatus.WAITING) Body(stringResource(R.string.dl_waiting_hint))
                }
                if (done || row.canToggle || row.status == DownloadStatus.FAILED) {
                    TextButton(onClick = { onAction(if (done) DownloadAction.OPEN else if (row.status == DownloadStatus.FAILED) DownloadAction.RETRY else DownloadAction.TOGGLE) }) {
                        Text(stringResource(if (done) R.string.dl_play else if (row.status == DownloadStatus.FAILED) R.string.dl_retry
                            else if (row.status == DownloadStatus.DOWNLOADING || row.status == DownloadStatus.WAITING) R.string.dl_pause else R.string.dl_resume))
                    }
                }
            }
        }
    }
}

@Composable
private fun kindName(kind: DownloadKind): String = stringResource(when (kind) {
    DownloadKind.VIDEO -> R.string.dl_video
    DownloadKind.AUDIO -> R.string.dl_audio
    DownloadKind.SUBTITLES -> R.string.dl_subtitles
})
@Composable
private fun statusName(status: DownloadStatus): String = stringResource(when (status) {
    DownloadStatus.DOWNLOADING -> R.string.dl_downloading
    DownloadStatus.WAITING -> R.string.dl_waiting
    DownloadStatus.PAUSED -> R.string.dl_paused
    DownloadStatus.PROCESSING -> R.string.dl_processing
    DownloadStatus.FAILED -> R.string.dl_failed
    DownloadStatus.COMPLETED -> R.string.dl_completed
})
@Composable
private fun Body(text: String) {
    Text(text, color = LocalUiColors.current.textSecondary, fontSize = 13.sp, fontFamily = LibronFontFamily)
}
