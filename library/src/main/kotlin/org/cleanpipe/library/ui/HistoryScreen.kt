package org.cleanpipe.library.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.viewModels
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle as DateTextStyle
import java.util.Locale
import org.cleanpipe.library.HistoryEntry
import org.cleanpipe.library.Library
import org.cleanpipe.library.R
import org.cleanpipe.ui.ComposeScreen
import org.cleanpipe.ui.Formats
import org.cleanpipe.ui.VideoItem
import org.cleanpipe.ui.components.ConfirmDialog
import org.cleanpipe.ui.components.EmptyState
import org.cleanpipe.ui.components.IconAction
import org.cleanpipe.ui.components.InfoBanner
import org.cleanpipe.ui.components.MenuItem
import org.cleanpipe.ui.components.OverflowMenu
import org.cleanpipe.ui.components.ScreenTopBar
import org.cleanpipe.ui.components.VideoRow
import org.cleanpipe.ui.components.VideoRowActions
import org.cleanpipe.ui.components.VideoRowSkeleton
import org.cleanpipe.ui.menu.VideoMenuEntry
import org.cleanpipe.ui.menu.VideoMenuSheet
import org.cleanpipe.ui.theme.LocalUiColors
import org.cleanpipe.ui.theme.UiIcons
import org.cleanpipe.ui.theme.UiTheme

/** Everything the user watched, newest first, by day. */
class HistoryScreen : ComposeScreen() {
    private val viewModel: HistoryViewModel by viewModels()

    override val theme: UiTheme
        get() = Library.host.theme

    @Composable
    override fun Content() {
        val host = Library.host
        val videoActions = host.videoActions
        val state by viewModel.state.collectAsStateWithLifecycle()
        val searching by viewModel.searching.collectAsStateWithLifecycle()
        val query by viewModel.query.collectAsStateWithLifecycle()
        var menuFor by remember { mutableStateOf<HistoryEntry?>(null) }
        var confirmClear by remember { mutableStateOf(false) }
        val colors = LocalUiColors.current

        BackHandler(enabled = searching) { viewModel.stopSearch() }

        val rowActions = VideoRowActions(
            open = { videoActions.open(requireContext(), it) },
            menu = { video ->
                menuFor = state.days?.firstNotNullOfOrNull { day -> day.entries.firstOrNull { it.video.localId == video.localId } }
            },
            press = videoActions::prefetch
        )

        Column(Modifier.fillMaxSize().background(colors.page)) {
            if (searching) {
                SearchBar(query, viewModel::setQuery, onClose = viewModel::stopSearch)
            } else {
                ScreenTopBar(stringResource(R.string.lb_history), onBack = ::goBack) {
                    IconAction(UiIcons.Search, stringResource(R.string.lb_search_history), colors.textPrimary, viewModel::startSearch)
                    OverflowMenu(listOf(MenuItem(stringResource(R.string.lb_clear_history)) { confirmClear = true }))
                }
            }
            HistoryList(state, query, rowActions, openSettings = { host.openSettings(requireActivity()) })
        }

        VideoMenuSheet(
            video = menuFor?.video,
            fragment = this,
            actions = videoActions,
            onDismiss = { menuFor = null },
            extraEntries = {
                val entry = menuFor
                listOfNotNull(
                    entry?.let { VideoMenuEntry(UiIcons.Remove, stringResource(R.string.lb_remove_from_history)) { viewModel.remove(it) } }
                )
            }
        )
        if (confirmClear) {
            ConfirmDialog(
                title = stringResource(R.string.lb_clear_history_title),
                message = stringResource(R.string.lb_clear_history_message),
                confirmLabel = stringResource(R.string.lb_clear),
                onConfirm = viewModel::clear,
                onDismiss = { confirmClear = false }
            )
        }
    }
}

@Composable
private fun HistoryList(state: HistoryState, query: String, actions: VideoRowActions, openSettings: () -> Unit) {
    val colors = LocalUiColors.current
    val days = state.days
    LazyColumn(contentPadding = PaddingValues(bottom = 16.dp), modifier = Modifier.fillMaxSize()) {
        if (!state.enabled) {
            item(key = "off") {
                InfoBanner(
                    icon = UiIcons.History,
                    title = stringResource(R.string.lb_history_off_title),
                    message = stringResource(R.string.lb_history_off_message),
                    actionLabel = stringResource(R.string.lb_settings),
                    onAction = openSettings,
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 8.dp)
                )
            }
        }
        when {
            days == null -> items(6) { VideoRowSkeleton() }
            state.isEmpty -> item(key = "empty") {
                EmptyState(
                    icon = UiIcons.History,
                    title = stringResource(R.string.lb_history_empty_title),
                    message = stringResource(R.string.lb_history_empty_message),
                    modifier = Modifier.fillMaxWidth().padding(top = 96.dp)
                )
            }
            days.isEmpty() -> item(key = "no-match") {
                Text(
                    stringResource(R.string.lb_no_match, query.trim()),
                    color = colors.textSecondary,
                    fontSize = 14.sp,
                    modifier = Modifier.fillMaxWidth().padding(16.dp)
                )
            }
            else -> days.forEachIndexed { index, day ->
                item(key = "day-${day.date}", contentType = "day") {
                    Text(
                        dayLabel(day.date),
                        color = colors.textSecondary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, top = if (index == 0) 10.dp else 14.dp, bottom = 4.dp)
                            .semantics { heading() }
                    )
                }
                items(day.entries, key = { "entry-${it.video.localId}" }, contentType = { "video" }) { entry ->
                    VideoRow(entry.video, watchedText(entry), actions)
                }
            }
        }
    }
}

/** "Watched 5 min 30 sec · 9:41 AM", or "Watched · 9:02 PM" if watch time is unknown or zero. */
@Composable
private fun watchedText(entry: HistoryEntry): String {
    val time = Formats.clockTime(LocalContext.current, entry.watchedAt)
    val video: VideoItem = entry.video
    val seconds = video.watchedSeconds
    if (seconds <= 0) {
        return stringResource(R.string.lb_watched_at, time)
    }
    val formattedDuration = formatWatchedDuration(seconds)
    return stringResource(R.string.lb_watched_duration_at, formattedDuration, time)
}

@Composable
private fun formatWatchedDuration(totalSeconds: Long): String {
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return when {
        hours > 0 -> {
            if (minutes > 0) {
                stringResource(R.string.lb_hours_minutes_short, hours, minutes)
            } else {
                stringResource(R.string.lb_hours_short, hours)
            }
        }
        minutes > 0 -> {
            if (seconds > 0) {
                stringResource(R.string.lb_minutes_seconds_short, minutes, seconds)
            } else {
                stringResource(R.string.lb_minutes_short, minutes)
            }
        }
        else -> {
            stringResource(R.string.lb_seconds_short, seconds)
        }
    }
}

/** "Today", "Yesterday", a weekday for the past week, then the date. */
@Composable
private fun dayLabel(date: LocalDate): String {
    val today = LocalDate.now(ZoneId.systemDefault())
    return when {
        date == today -> stringResource(R.string.lb_today)
        date == today.minusDays(1) -> stringResource(R.string.lb_yesterday)
        date.isAfter(today.minusDays(7)) -> date.dayOfWeek.getDisplayName(DateTextStyle.FULL, Locale.getDefault())
        else -> Formats.shortDate(LocalContext.current, date)
    }
}

/** The top bar while searching: the field takes the title's place. */
@Composable
private fun SearchBar(query: String, onQuery: (String) -> Unit, onClose: () -> Unit) {
    val colors = LocalUiColors.current
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().height(56.dp).padding(start = 4.dp, end = 4.dp)
    ) {
        IconAction(UiIcons.Back, stringResource(R.string.lb_close_search), colors.textPrimary, onClose)
        Spacer(Modifier.width(4.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            BasicTextField(
                value = query,
                onValueChange = onQuery,
                singleLine = true,
                textStyle = TextStyle(color = colors.textPrimary, fontSize = 17.sp),
                cursorBrush = SolidColor(colors.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus)
            )
            if (query.isEmpty()) {
                Text(stringResource(R.string.lb_search_history), color = colors.textSecondary, fontSize = 17.sp, maxLines = 1)
            }
        }
        if (query.isNotEmpty()) {
            IconAction(UiIcons.Close, stringResource(R.string.lb_clear_search), colors.textSecondary, { onQuery("") }, iconSize = 22.dp)
        }
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
}
