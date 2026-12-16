package org.cleanpipe.ui.downloads

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import org.cleanpipe.ui.components.CleanDropdownMenu
import org.cleanpipe.ui.components.InfoboxDoodle
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.cleanpipe.ui.components.ConfirmDialog
import org.cleanpipe.ui.resources.Res
import org.cleanpipe.ui.resources.dl_action_error
import org.cleanpipe.ui.resources.dl_active_count
import org.cleanpipe.ui.resources.dl_audio
import org.cleanpipe.ui.resources.dl_back
import org.cleanpipe.ui.resources.dl_cancel_download
import org.cleanpipe.ui.resources.dl_choose_location
import org.cleanpipe.ui.resources.dl_choose_location_hint
import org.cleanpipe.ui.resources.dl_completed
import org.cleanpipe.ui.resources.dl_completed_count
import org.cleanpipe.ui.resources.dl_delete
import org.cleanpipe.ui.resources.dl_delete_hint
import org.cleanpipe.ui.resources.dl_downloading
import org.cleanpipe.ui.resources.dl_downloads
import org.cleanpipe.ui.resources.dl_empty_hint
import org.cleanpipe.ui.resources.dl_failed
import org.cleanpipe.ui.resources.dl_file_name
import org.cleanpipe.ui.resources.dl_footer_close
import org.cleanpipe.ui.resources.dl_footer_download
import org.cleanpipe.ui.resources.dl_footer_view
import org.cleanpipe.ui.resources.dl_formats_error
import org.cleanpipe.ui.resources.dl_loading_formats
import org.cleanpipe.ui.resources.dl_more
import org.cleanpipe.ui.resources.dl_no_active
import org.cleanpipe.ui.resources.dl_no_completed
import org.cleanpipe.ui.resources.dl_no_results
import org.cleanpipe.ui.resources.dl_pause
import org.cleanpipe.ui.resources.dl_paused
import org.cleanpipe.ui.resources.dl_play
import org.cleanpipe.ui.resources.dl_processing
import org.cleanpipe.ui.resources.dl_remove
import org.cleanpipe.ui.resources.dl_remove_hint
import org.cleanpipe.ui.resources.dl_resume
import org.cleanpipe.ui.resources.dl_retry
import org.cleanpipe.ui.resources.dl_save_offline
import org.cleanpipe.ui.resources.dl_search
import org.cleanpipe.ui.resources.dl_share
import org.cleanpipe.ui.resources.dl_starting
import org.cleanpipe.ui.resources.dl_subtitles
import org.cleanpipe.ui.resources.dl_video
import org.cleanpipe.ui.resources.dl_waiting
import org.cleanpipe.ui.resources.dl_waiting_hint
import org.cleanpipe.ui.resources.ui_cancel
import org.cleanpipe.ui.theme.LibronFontFamily
import org.cleanpipe.ui.theme.LocalUiColors
import org.cleanpipe.ui.theme.UiIcons
import org.jetbrains.compose.resources.stringResource

enum class DownloadKind { VIDEO, AUDIO, SUBTITLES }
enum class DownloadStatus { DOWNLOADING, WAITING, PAUSED, PROCESSING, FAILED, COMPLETED }
enum class DownloadAction { TOGGLE, RETRY, OPEN, SHARE, REMOVE, DELETE }
data class DownloadChoice(
    val id: Int,
    val kind: DownloadKind,
    val title: String,
    val detail: String,
    /** Estimated download size, such as "24 MB". Empty when not known. */
    val size: String = ""
)
data class DownloadSetupState(
    val title: String = "",
    val choices: List<DownloadChoice> = emptyList(),
    val loading: Boolean = true,
    val busy: Boolean = false,
    val error: Boolean = false
)
data class DownloadRow(
    val id: String,
    val name: String,
    val kind: DownloadKind,
    val status: DownloadStatus,
    val progress: Float?,
    val size: String,
    val canToggle: Boolean,
    val error: String? = null
)
data class DownloadsState(val rows: List<DownloadRow> = emptyList(), val loading: Boolean = true)

/** What the box in the footer is doing: asking for confirmation, then following the download. */
enum class FooterPhase { CONFIRM, DOWNLOADING, PAUSED, PROCESSING, DONE, FAILED }

/**
 * The footer box. [detail] is the line under the title (the format and folder when asking, the sizes
 * while downloading), [progress] is null while it cannot be known, and [message] says what went wrong.
 */
data class DownloadFooterState(
    val phase: FooterPhase,
    val title: String,
    val detail: String = "",
    val progress: Float? = null,
    val message: String? = null
)

@Composable
fun DownloadSetupSheet(
    state: DownloadSetupState,
    onSave: (Int, String) -> Unit,
    onRetry: () -> Unit,
    onClose: () -> Unit
) {
    val colors = LocalUiColors.current
    var selected by rememberSaveable { mutableIntStateOf(-1) }
    var name by rememberSaveable { mutableStateOf("") }
    var kind by rememberSaveable { mutableStateOf(DownloadKind.VIDEO) }
    LaunchedEffect(state.title, state.choices) {
        if (name.isEmpty()) name = state.title
        if (state.choices.none { it.kind == kind }) kind = state.choices.firstOrNull()?.kind ?: DownloadKind.VIDEO
        if (state.choices.none { it.id == selected }) selected = state.choices.firstOrNull { it.kind == kind }?.id ?: -1
    }
    Column(
        Modifier
            .fillMaxWidth()
            .background(colors.sheet)
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(Modifier.size(36.dp, 4.dp).align(Alignment.CenterHorizontally).background(colors.sheetHandle, RoundedCornerShape(2.dp)))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(Res.string.dl_save_offline),
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onClose, enabled = !state.busy) { Text(stringResource(Res.string.ui_cancel)) }
        }
        if (state.loading) {
            CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
            Body(stringResource(Res.string.dl_loading_formats))
        } else if (state.error || state.choices.isEmpty()) {
            Body(stringResource(Res.string.dl_formats_error))
            Button(onClick = onRetry) { Text(stringResource(Res.string.dl_retry)) }
        } else {
            Text(
                state.title,
                color = colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                fontSize = 16.sp,
                fontFamily = LibronFontFamily
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DownloadKind.entries.filter { candidate -> state.choices.any { it.kind == candidate } }.forEach { candidate ->
                    FilterChip(
                        selected = kind == candidate,
                        enabled = !state.busy,
                        onClick = {
                            kind = candidate
                            selected = state.choices.first { it.kind == kind }.id
                        },
                        border = null,
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = colors.chip,
                            selectedContainerColor = colors.accent.copy(alpha = 0.2f)
                        ),
                        label = { Text(kindName(candidate)) }
                    )
                }
            }
            state.choices.filter { it.kind == kind }.forEach { choice ->
                Surface(
                    color = if (choice.id == selected) colors.accent.copy(alpha = 0.13f) else colors.card,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().clickable(enabled = !state.busy) { selected = choice.id }
                ) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = choice.id == selected, onClick = null, enabled = !state.busy)
                        Column(Modifier.padding(start = 12.dp).weight(1f)) {
                            Text(choice.title, color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
                            Body(choice.detail)
                        }
                        if (choice.size.isNotEmpty()) {
                            Text(
                                choice.size,
                                color = colors.textSecondary,
                                fontSize = 12.sp,
                                fontFamily = LibronFontFamily,
                                modifier = Modifier.padding(start = 8.dp)
                            )
                        }
                    }
                }
            }
            TextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                enabled = !state.busy,
                shape = RoundedCornerShape(16.dp),
                label = { Text(stringResource(Res.string.dl_file_name)) },
                colors = TextFieldDefaults.colors(
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary,
                    focusedContainerColor = colors.card,
                    unfocusedContainerColor = colors.card,
                    disabledContainerColor = colors.card.copy(alpha = 0.6f),
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    disabledIndicatorColor = Color.Transparent,
                    cursorColor = colors.accent
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Body(stringResource(Res.string.dl_choose_location_hint))
            Button(
                onClick = { onSave(selected, name.trim()) },
                enabled = selected >= 0 && name.isNotBlank() && !state.busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
            ) {
                Text(stringResource(if (state.busy) Res.string.dl_starting else Res.string.dl_choose_location))
            }
        }
    }
}

@Composable
fun DownloadsPage(
    state: DownloadsState,
    onBack: () -> Unit,
    onAction: (String, DownloadAction) -> Unit
) {
    val colors = LocalUiColors.current
    var completed by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var confirm by remember { mutableStateOf<Pair<DownloadRow, DownloadAction>?>(null) }
    val visible = state.rows.filter { (it.status == DownloadStatus.COMPLETED) == completed && it.name.contains(query, true) }
    Column(Modifier.fillMaxSize().background(colors.page).systemBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(UiIcons.Back, stringResource(Res.string.dl_back), tint = colors.textPrimary) }
            Text(stringResource(Res.string.dl_downloads), fontSize = 26.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
        }
        Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val chipColors = FilterChipDefaults.filterChipColors(
                containerColor = colors.chip,
                selectedContainerColor = colors.accent.copy(alpha = 0.2f)
            )
            FilterChip(
                selected = !completed,
                onClick = { completed = false },
                border = null,
                colors = chipColors,
                label = {
                    Text(stringResource(Res.string.dl_active_count, state.rows.count { it.status != DownloadStatus.COMPLETED }))
                }
            )
            FilterChip(
                selected = completed,
                onClick = { completed = true },
                border = null,
                colors = chipColors,
                label = {
                    Text(stringResource(Res.string.dl_completed_count, state.rows.count { it.status == DownloadStatus.COMPLETED }))
                }
            )
        }
        TextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            placeholder = { Text(stringResource(Res.string.dl_search)) },
            shape = RoundedCornerShape(18.dp),
            colors = TextFieldDefaults.colors(
                focusedTextColor = colors.textPrimary,
                unfocusedTextColor = colors.textPrimary,
                focusedContainerColor = colors.card,
                unfocusedContainerColor = colors.card,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                disabledIndicatorColor = Color.Transparent,
                cursorColor = colors.accent
            ),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)
        )
        if (state.loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else if (visible.isEmpty()) {
            Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(UiIcons.Download, null, tint = colors.textTertiary, modifier = Modifier.size(48.dp))
                Spacer(Modifier.height(16.dp))
                Text(
                    stringResource(if (query.isNotBlank()) Res.string.dl_no_results else if (completed) Res.string.dl_no_completed else Res.string.dl_no_active),
                    color = colors.textPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(8.dp))
                Body(stringResource(Res.string.dl_empty_hint))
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
        ConfirmDialog(
            title = stringResource(if (action == DownloadAction.REMOVE) Res.string.dl_remove else Res.string.dl_delete),
            message = stringResource(if (action == DownloadAction.REMOVE) Res.string.dl_remove_hint else Res.string.dl_delete_hint, row.name),
            confirmLabel = stringResource(if (action == DownloadAction.REMOVE) Res.string.dl_remove else Res.string.dl_delete),
            onConfirm = { onAction(row.id, action) },
            onDismiss = { confirm = null }
        )
    }
}

@Composable
fun DownloadFooterBox(
    state: DownloadFooterState,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    onOpen: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalUiColors.current
    val running = state.phase == FooterPhase.DOWNLOADING || state.phase == FooterPhase.PROCESSING
    Surface(color = colors.sheet, shape = RoundedCornerShape(20.dp), shadowElevation = 8.dp, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    UiIcons.Download,
                    null,
                    tint = if (state.phase == FooterPhase.FAILED) MaterialTheme.colorScheme.error else colors.accent,
                    modifier = Modifier.size(22.dp)
                )
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(state.title, color = colors.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        footerStatus(state),
                        color = if (state.phase == FooterPhase.FAILED) MaterialTheme.colorScheme.error else colors.textSecondary,
                        fontSize = 13.sp,
                        fontFamily = LibronFontFamily,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                when (state.phase) {
                    FooterPhase.CONFIRM -> {
                        TextButton(onClick = onCancel) { Text(stringResource(Res.string.ui_cancel)) }
                        Button(onClick = onConfirm) { Text(stringResource(Res.string.dl_footer_download)) }
                    }
                    else -> {
                        TextButton(onClick = onOpen) { Text(stringResource(Res.string.dl_footer_view)) }
                        // Closing the box never stops a download: the Downloads page still has it
                        if (!running) TextButton(onClick = onDismiss) { Text(stringResource(Res.string.dl_footer_close)) }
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
        .ifEmpty { stringResource(Res.string.dl_downloading) }
    FooterPhase.PAUSED -> state.detail
    FooterPhase.PROCESSING -> stringResource(Res.string.dl_processing)
    FooterPhase.DONE -> stringResource(Res.string.dl_completed)
    FooterPhase.FAILED -> state.message ?: stringResource(Res.string.dl_failed)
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
                    IconButton(onClick = { menu = true }) { Icon(UiIcons.More, stringResource(Res.string.dl_more), tint = colors.textPrimary) }
                    CleanDropdownMenu(
                        expanded = menu,
                        onDismissRequest = { menu = false },
                        title = stringResource(Res.string.dl_more),
                        doodle = InfoboxDoodle.DOWNLOADS
                    ) {
                        if (done) {
                            DropdownMenuItem(text = { Text(stringResource(Res.string.dl_share), color = colors.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }, onClick = { menu = false; onAction(DownloadAction.SHARE) })
                            DropdownMenuItem(text = { Text(stringResource(Res.string.dl_remove), color = colors.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }, onClick = { menu = false; onAction(DownloadAction.REMOVE) })
                        }
                        DropdownMenuItem(
                            enabled = done || row.canToggle,
                            text = { Text(stringResource(if (done) Res.string.dl_delete else Res.string.dl_cancel_download), color = colors.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) },
                            onClick = { menu = false; onAction(DownloadAction.DELETE) }
                        )
                    }
                }
            }
            if (!done) {
                if (row.progress == null && (row.status == DownloadStatus.DOWNLOADING || row.status == DownloadStatus.PROCESSING)) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                } else {
                    LinearProgressIndicator(progress = { row.progress ?: 0f }, modifier = Modifier.fillMaxWidth())
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(statusName(row.status), color = if (row.status == DownloadStatus.FAILED) MaterialTheme.colorScheme.error else colors.textPrimary, fontSize = 13.sp)
                    Body(row.size)
                    if (row.error != null) Body(row.error)
                    else if (row.status == DownloadStatus.WAITING) Body(stringResource(Res.string.dl_waiting_hint))
                }
                if (done || row.canToggle || row.status == DownloadStatus.FAILED) {
                    TextButton(onClick = { onAction(if (done) DownloadAction.OPEN else if (row.status == DownloadStatus.FAILED) DownloadAction.RETRY else DownloadAction.TOGGLE) }) {
                        Text(
                            stringResource(
                                if (done) Res.string.dl_play
                                else if (row.status == DownloadStatus.FAILED) Res.string.dl_retry
                                else if (row.status == DownloadStatus.DOWNLOADING || row.status == DownloadStatus.WAITING) Res.string.dl_pause
                                else Res.string.dl_resume
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun kindName(kind: DownloadKind): String = stringResource(
    when (kind) {
        DownloadKind.VIDEO -> Res.string.dl_video
        DownloadKind.AUDIO -> Res.string.dl_audio
        DownloadKind.SUBTITLES -> Res.string.dl_subtitles
    }
)

@Composable
private fun statusName(status: DownloadStatus): String = stringResource(
    when (status) {
        DownloadStatus.DOWNLOADING -> Res.string.dl_downloading
        DownloadStatus.WAITING -> Res.string.dl_waiting
        DownloadStatus.PAUSED -> Res.string.dl_paused
        DownloadStatus.PROCESSING -> Res.string.dl_processing
        DownloadStatus.FAILED -> Res.string.dl_failed
        DownloadStatus.COMPLETED -> Res.string.dl_completed
    }
)

@Composable
private fun Body(text: String) {
    Text(text, color = LocalUiColors.current.textSecondary, fontSize = 13.sp, fontFamily = LibronFontFamily)
}
