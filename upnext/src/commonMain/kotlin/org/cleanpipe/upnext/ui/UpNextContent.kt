package org.cleanpipe.upnext.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import java.time.LocalDate
import java.time.ZoneId
import org.cleanpipe.ui.Formats
import org.cleanpipe.ui.VideoActions
import org.cleanpipe.ui.VideoItem
import org.cleanpipe.ui.components.ConfirmDialog
import org.cleanpipe.ui.components.EmptyState
import org.cleanpipe.ui.components.IconAction
import org.cleanpipe.ui.components.InfoBanner
import org.cleanpipe.ui.components.InfoBoxDialog
import org.cleanpipe.ui.components.InfoboxDoodle
import org.cleanpipe.ui.components.LocalScrollAwayHeader
import org.cleanpipe.ui.components.LocalTabReselectTicks
import org.cleanpipe.ui.components.MenuItem
import org.cleanpipe.ui.components.MotionSpecs
import org.cleanpipe.ui.components.OverflowMenu
import org.cleanpipe.ui.components.Skeleton
import org.cleanpipe.ui.components.TextPromptDialog
import org.cleanpipe.ui.components.pressScale
import org.cleanpipe.ui.menu.VideoMenuEntry
import org.cleanpipe.ui.menu.VideoMenuSheet
import org.cleanpipe.ui.platform.PlatformBackHandler
import org.cleanpipe.ui.platform.PlatformFragment
import org.cleanpipe.ui.platform.rememberPlatformContext
import org.cleanpipe.ui.relativeTimeText
import org.cleanpipe.ui.theme.LocalUiColors
import org.cleanpipe.ui.theme.UiColors
import org.cleanpipe.ui.theme.UiIcons
import org.cleanpipe.ui.theme.colorfulSmokeBackground
import org.cleanpipe.ui.totalDurationText
import org.cleanpipe.upnext.ListenedSongEntry
import org.cleanpipe.upnext.PlayModePlaylistItem
import org.cleanpipe.upnext.UpNext
import org.cleanpipe.upnext.UpNextState
import org.cleanpipe.upnext.resources.Res
import org.cleanpipe.upnext.resources.pm_clear_search
import org.cleanpipe.upnext.resources.pm_close_search
import org.cleanpipe.upnext.resources.pm_create
import org.cleanpipe.upnext.resources.pm_delete
import org.cleanpipe.upnext.resources.pm_delete_playlist
import org.cleanpipe.upnext.resources.pm_delete_playlist_message
import org.cleanpipe.upnext.resources.pm_delete_playlist_title
import org.cleanpipe.upnext.resources.pm_help
import org.cleanpipe.upnext.resources.pm_history_off_message
import org.cleanpipe.upnext.resources.pm_history_off_title
import org.cleanpipe.upnext.resources.pm_intro_body
import org.cleanpipe.upnext.resources.pm_intro_got_it
import org.cleanpipe.upnext.resources.pm_intro_title
import org.cleanpipe.upnext.resources.pm_listened_ago
import org.cleanpipe.upnext.resources.pm_listened_empty_message
import org.cleanpipe.upnext.resources.pm_listened_empty_title
import org.cleanpipe.upnext.resources.pm_listened_yesterday
import org.cleanpipe.upnext.resources.pm_more_options
import org.cleanpipe.upnext.resources.pm_new_playlist
import org.cleanpipe.upnext.resources.pm_no_match
import org.cleanpipe.upnext.resources.pm_open_playlist
import org.cleanpipe.upnext.resources.pm_play_in_play_mode
import org.cleanpipe.upnext.resources.pm_playlist_label
import org.cleanpipe.upnext.resources.pm_playlist_name
import org.cleanpipe.upnext.resources.pm_playlist_videos
import org.cleanpipe.upnext.resources.pm_playlists_empty_message
import org.cleanpipe.upnext.resources.pm_playlists_empty_title
import org.cleanpipe.upnext.resources.pm_remove_from_history
import org.cleanpipe.upnext.resources.pm_remove_from_library
import org.cleanpipe.upnext.resources.pm_rename
import org.cleanpipe.upnext.resources.pm_rename_playlist
import org.cleanpipe.upnext.resources.pm_search
import org.cleanpipe.upnext.resources.pm_search_listened
import org.cleanpipe.upnext.resources.pm_search_playlists
import org.cleanpipe.upnext.resources.pm_settings
import org.cleanpipe.upnext.resources.pm_songs_how_it_works
import org.cleanpipe.upnext.resources.pm_songs_info_body
import org.cleanpipe.upnext.resources.pm_songs_info_title
import org.cleanpipe.upnext.resources.pm_sort_az
import org.cleanpipe.upnext.resources.pm_sort_history
import org.cleanpipe.upnext.resources.pm_sort_oldest
import org.cleanpipe.upnext.resources.pm_sort_recents
import org.cleanpipe.upnext.resources.pm_sort_tracks
import org.cleanpipe.upnext.resources.pm_switch_view
import org.cleanpipe.upnext.resources.pm_tab_listened
import org.cleanpipe.upnext.resources.pm_tab_playlists
import org.cleanpipe.upnext.resources.pm_title
import org.cleanpipe.upnext.resources.pm_today
import org.cleanpipe.upnext.resources.pm_yesterday
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Actions handled by the Play Mode tab. */
internal class UpNextActions(
    val playPlaylist: (PlayModePlaylistItem) -> Unit,
    val openPlaylist: (PlayModePlaylistItem) -> Unit,
    val createPlaylist: (String) -> Unit,
    val renamePlaylist: (Long, String) -> Unit,
    val deletePlaylist: (PlayModePlaylistItem) -> Unit,
    val playSong: (ListenedSongEntry) -> Unit,
    val removeSong: (ListenedSongEntry) -> Unit,
    val openSettings: () -> Unit,
    val markPlayModeIntroSeen: () -> Unit = {},
    val markSongsIntroSeen: () -> Unit = {},
    val videoActions: VideoActions
)

private enum class PlayModeSection { PLAYLISTS, SONGS }
private enum class PlaylistSort { RECENTS, AZ, TRACKS }
private enum class SongSort { HISTORY, OLDEST }
private enum class IntroDialogKind { PLAY_MODE, SONGS_LISTENED }

private sealed interface PlaylistDialogState {
    data object Create : PlaylistDialogState
    data class Rename(val playlist: PlayModePlaylistItem) : PlaylistDialogState
    data class Delete(val playlist: PlayModePlaylistItem) : PlaylistDialogState
}

@Immutable
private data class PlayModePalette(
    val bg: Color,
    val ink: Color,
    val ink2: Color,
    val chip: Color,
    val track: Color,
    val ph: Color,
    val accent: Color,
    val line: Color
)

private fun playModePalette(colors: UiColors): PlayModePalette = when {
    !colors.isDark -> PlayModePalette(
        bg = Color(0xFFF2EEE6),
        ink = Color(0xFF2B2926),
        ink2 = Color(0xFF746F65),
        chip = Color(0xFFE6E0D3),
        track = Color(0x1A2B2926),
        ph = Color(0xFFDFD9CB),
        accent = Color(0xFFC9554C),
        line = Color(0x1A2B2926)
    )
    colors.page == Color.Black -> PlayModePalette(
        bg = Color(0xFF000000),
        ink = Color(0xFFD6D2CA),
        ink2 = Color(0xFF948F84),
        chip = Color(0xFF1A1816),
        track = Color(0x22D6D2CA),
        ph = Color(0xFF1E1C1A),
        accent = Color(0xFFD46A60),
        line = Color(0x22D6D2CA)
    )
    else -> PlayModePalette(
        bg = Color(0xFF151413),
        ink = Color(0xFFDCD8D0),
        ink2 = Color(0xFF9A958A),
        chip = Color(0xFF242220),
        track = Color(0x22DCD8D0),
        ph = Color(0xFF282623),
        accent = Color(0xFFD46A60),
        line = Color(0x22DCD8D0)
    )
}

@Composable
internal fun UpNextContent(
    state: UpNextState,
    actions: UpNextActions,
    fragment: PlatformFragment
) {
    val colors = LocalUiColors.current
    val palette = playModePalette(colors)
    val headerState = LocalScrollAwayHeader.current
    val reselectTicks = LocalTabReselectTicks.current
    val playlistsListState = rememberLazyListState()
    val playlistsGridState = rememberLazyGridState()
    val songsListState = rememberLazyListState()

    var section by rememberSaveable { mutableStateOf(PlayModeSection.PLAYLISTS) }
    var playlistSort by rememberSaveable { mutableStateOf(PlaylistSort.RECENTS) }
    var songSort by rememberSaveable { mutableStateOf(SongSort.HISTORY) }
    // Keyed on the setting so changing "List view mode" in Settings re-seeds the toggle.
    val gridByDefault = UpNext.host.playlistsGridByDefault
    var gridView by rememberSaveable(gridByDefault) { mutableStateOf(gridByDefault) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var dialog by remember { mutableStateOf<PlaylistDialogState?>(null) }
    var songMenuFor by remember { mutableStateOf<ListenedSongEntry?>(null) }
    var introDialog by remember { mutableStateOf<IntroDialogKind?>(null) }

    LaunchedEffect(section) {
        headerState.expand()
    }

    LaunchedEffect(reselectTicks) {
        if (reselectTicks > 0) {
            headerState.expand()
            when {
                section == PlayModeSection.SONGS -> {
                    if (songsListState.firstVisibleItemIndex > 0 || songsListState.firstVisibleItemScrollOffset > 0) {
                        songsListState.animateScrollToItem(0)
                    }
                }
                gridView -> {
                    if (playlistsGridState.firstVisibleItemIndex > 0 || playlistsGridState.firstVisibleItemScrollOffset > 0) {
                        playlistsGridState.animateScrollToItem(0)
                    }
                }
                else -> {
                    if (playlistsListState.firstVisibleItemIndex > 0 || playlistsListState.firstVisibleItemScrollOffset > 0) {
                        playlistsListState.animateScrollToItem(0)
                    }
                }
            }
        }
    }

    LaunchedEffect(state.playlists != null, state.playModeIntroSeen) {
        if (state.playlists != null && !state.playModeIntroSeen && introDialog == null) {
            introDialog = IntroDialogKind.PLAY_MODE
        }
    }

    LaunchedEffect(section, state.songs != null, state.songsIntroSeen) {
        if (section == PlayModeSection.SONGS && state.songs != null && !state.songsIntroSeen && introDialog == null) {
            introDialog = IntroDialogKind.SONGS_LISTENED
        }
    }

    PlatformBackHandler(enabled = searching) {
        searching = false
        query = ""
    }

    Column(
        Modifier
            .fillMaxSize()
            .colorfulSmokeBackground(palette.bg, colors.isDark)
    ) {
        AnimatedContent(
            targetState = searching,
            transitionSpec = {
                fadeIn(MotionSpecs.stateFade(180)) togetherWith fadeOut(MotionSpecs.stateFade(110))
            },
            label = "playModeHeader"
        ) { isSearching ->
            if (isSearching) {
                PlayModeSearchBar(
                    query = query,
                    placeholder = stringResource(
                        if (section == PlayModeSection.PLAYLISTS) {
                            Res.string.pm_search_playlists
                        } else {
                            Res.string.pm_search_listened
                        }
                    ),
                    palette = palette,
                    onQueryChange = { query = it },
                    onClose = {
                        searching = false
                        query = ""
                    }
                )
            } else {
                PlayModeHeader(
                    palette = palette,
                    onHelp = {
                        introDialog = if (section == PlayModeSection.SONGS) {
                            IntroDialogKind.SONGS_LISTENED
                        } else {
                            IntroDialogKind.PLAY_MODE
                        }
                    },
                    onSearch = { searching = true },
                    onCreatePlaylist = { dialog = PlaylistDialogState.Create }
                )
            }
        }

        SectionChips(
            section = section,
            palette = palette,
            onSelect = { section = it }
        )

        SortBar(
            section = section,
            playlistSort = playlistSort,
            songSort = songSort,
            gridView = gridView,
            palette = palette,
            onCycleSort = {
                if (section == PlayModeSection.PLAYLISTS) {
                    playlistSort = when (playlistSort) {
                        PlaylistSort.RECENTS -> PlaylistSort.AZ
                        PlaylistSort.AZ -> PlaylistSort.TRACKS
                        PlaylistSort.TRACKS -> PlaylistSort.RECENTS
                    }
                } else {
                    songSort = if (songSort == SongSort.HISTORY) SongSort.OLDEST else SongSort.HISTORY
                }
            },
            onToggleGrid = { gridView = !gridView },
            onSongsHelp = { introDialog = IntroDialogKind.SONGS_LISTENED }
        )

        AnimatedContent(
            targetState = section,
            transitionSpec = {
                val dir = if (targetState == PlayModeSection.SONGS) 1 else -1
                (fadeIn(MotionSpecs.stateFade(210)) + slideInHorizontally(MotionSpecs.stateFade(210)) { it / 14 * dir }) togetherWith
                    (fadeOut(MotionSpecs.stateFade(130)) + slideOutHorizontally(MotionSpecs.stateFade(130)) { -it / 18 * dir })
            },
            label = "playModeSection",
            modifier = Modifier.weight(1f)
        ) { currentSection ->
            when (currentSection) {
                PlayModeSection.PLAYLISTS -> PlaylistsSection(
                    playlists = state.playlists,
                    query = query,
                    sort = playlistSort,
                    gridView = gridView,
                    listState = playlistsListState,
                    gridState = playlistsGridState,
                    palette = palette,
                    onCreate = { dialog = PlaylistDialogState.Create },
                    onPlay = actions.playPlaylist,
                    onOpen = actions.openPlaylist,
                    onRename = { dialog = PlaylistDialogState.Rename(it) },
                    onDelete = { dialog = PlaylistDialogState.Delete(it) },
                    modifier = Modifier.fillMaxSize()
                )
                PlayModeSection.SONGS -> ListenedSongsSection(
                    songs = state.songs,
                    historyEnabled = state.historyEnabled,
                    query = query,
                    sort = songSort,
                    listState = songsListState,
                    palette = palette,
                    onPlay = actions.playSong,
                    onMenu = { songMenuFor = it },
                    onOpenSettings = actions.openSettings,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }

    VideoMenuSheet(
        video = songMenuFor?.video,
        fragment = fragment,
        actions = actions.videoActions,
        onDismiss = { songMenuFor = null },
        extraEntries = {
            val entry = songMenuFor
            listOfNotNull(
                entry?.let {
                    VideoMenuEntry(
                        UiIcons.Remove,
                        stringResource(Res.string.pm_remove_from_history)
                    ) { actions.removeSong(it) }
                }
            )
        }
    )

    PlaylistDialogs(
        dialog = dialog,
        onDismiss = { dialog = null },
        onCreate = actions.createPlaylist,
        onRename = actions.renamePlaylist,
        onDelete = actions.deletePlaylist
    )

    when (introDialog) {
        null -> Unit
        IntroDialogKind.PLAY_MODE -> InfoBoxDialog(
            title = stringResource(Res.string.pm_intro_title),
            message = stringResource(Res.string.pm_intro_body),
            doodle = InfoboxDoodle.PLAYBACK,
            primaryLabel = stringResource(Res.string.pm_intro_got_it),
            onPrimary = {
                actions.markPlayModeIntroSeen()
                introDialog = null
            },
            secondaryLabel = stringResource(Res.string.pm_tab_listened),
            onSecondary = {
                actions.markPlayModeIntroSeen()
                introDialog = IntroDialogKind.SONGS_LISTENED
            },
            onDismiss = {
                actions.markPlayModeIntroSeen()
                introDialog = null
            }
        )
        IntroDialogKind.SONGS_LISTENED -> InfoBoxDialog(
            title = stringResource(Res.string.pm_songs_info_title),
            message = stringResource(Res.string.pm_songs_info_body),
            doodle = InfoboxDoodle.HISTORY,
            primaryLabel = stringResource(Res.string.pm_intro_got_it),
            onPrimary = {
                actions.markSongsIntroSeen()
                introDialog = null
            },
            secondaryLabel = if (!state.historyEnabled) stringResource(Res.string.pm_settings) else null,
            onSecondary = {
                actions.markSongsIntroSeen()
                introDialog = null
                actions.openSettings()
            },
            onDismiss = {
                actions.markSongsIntroSeen()
                introDialog = null
            }
        )
    }
}

@Composable
private fun PlayModeHeader(
    palette: PlayModePalette,
    onHelp: () -> Unit,
    onSearch: () -> Unit,
    onCreatePlaylist: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .padding(start = 16.dp, end = 6.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(palette.accent)
        ) {
            Icon(
                UiIcons.Music,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.92f),
                modifier = Modifier.size(13.dp)
            )
        }
        Spacer(Modifier.width(10.dp))
        Text(
            text = stringResource(Res.string.pm_title),
            color = palette.ink,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.3).sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .semantics { heading() }
        )
        IconAction(
            icon = UiIcons.About,
            description = stringResource(Res.string.pm_help),
            tint = palette.ink2,
            onClick = onHelp,
            size = 38.dp,
            iconSize = 18.dp
        )
        IconAction(
            icon = UiIcons.Search,
            description = stringResource(Res.string.pm_search),
            tint = palette.ink,
            onClick = onSearch,
            size = 38.dp,
            iconSize = 19.dp
        )
        IconAction(
            icon = UiIcons.Plus,
            description = stringResource(Res.string.pm_new_playlist),
            tint = palette.ink,
            onClick = onCreatePlaylist,
            size = 38.dp,
            iconSize = 19.dp
        )
    }
}

@Composable
private fun PlayModeSearchBar(
    query: String,
    placeholder: String,
    palette: PlayModePalette,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit
) {
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .padding(horizontal = 4.dp)
    ) {
        IconAction(
            icon = UiIcons.Back,
            description = stringResource(Res.string.pm_close_search),
            tint = palette.ink,
            onClick = onClose,
            size = 40.dp,
            iconSize = 20.dp
        )
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 4.dp)
        ) {
            if (query.isEmpty()) {
                Text(
                    text = placeholder,
                    color = palette.ink2,
                    fontSize = 14.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = TextStyle(color = palette.ink, fontSize = 14.5.sp),
                cursorBrush = SolidColor(palette.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
            )
        }
        if (query.isNotEmpty()) {
            IconAction(
                icon = UiIcons.Close,
                description = stringResource(Res.string.pm_clear_search),
                tint = palette.ink2,
                onClick = { onQueryChange("") },
                size = 40.dp,
                iconSize = 18.dp
            )
        }
    }
}

@Composable
private fun SectionChips(
    section: PlayModeSection,
    palette: PlayModePalette,
    onSelect: (PlayModeSection) -> Unit
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
    ) {
        SectionChip(
            label = stringResource(Res.string.pm_tab_playlists),
            selected = section == PlayModeSection.PLAYLISTS,
            palette = palette,
            onClick = { onSelect(PlayModeSection.PLAYLISTS) }
        )
        SectionChip(
            label = stringResource(Res.string.pm_tab_listened),
            selected = section == PlayModeSection.SONGS,
            palette = palette,
            onClick = { onSelect(PlayModeSection.SONGS) }
        )
    }
}

@Composable
private fun SectionChip(
    label: String,
    selected: Boolean,
    palette: PlayModePalette,
    onClick: () -> Unit
) {
    val bg by animateColorAsState(
        if (selected) palette.ink.copy(alpha = 0.90f) else palette.chip,
        MotionSpecs.stateFade(180),
        label = "pmChipBg"
    )
    val fg by animateColorAsState(
        if (selected) palette.bg else palette.ink,
        MotionSpecs.stateFade(180),
        label = "pmChipFg"
    )
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .pressScale(interactionSource, pressedScale = 0.94f)
            .height(30.dp)
            .clip(RoundedCornerShape(15.dp))
            .background(bg)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Tab,
                onClick = onClick
            )
            .padding(horizontal = 12.dp)
    ) {
        Text(
            text = label,
            color = fg,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun SortBar(
    section: PlayModeSection,
    playlistSort: PlaylistSort,
    songSort: SongSort,
    gridView: Boolean,
    palette: PlayModePalette,
    onCycleSort: () -> Unit,
    onToggleGrid: () -> Unit,
    onSongsHelp: () -> Unit
) {
    val label = if (section == PlayModeSection.PLAYLISTS) {
        when (playlistSort) {
            PlaylistSort.RECENTS -> stringResource(Res.string.pm_sort_recents)
            PlaylistSort.AZ -> stringResource(Res.string.pm_sort_az)
            PlaylistSort.TRACKS -> stringResource(Res.string.pm_sort_tracks)
        }
    } else {
        when (songSort) {
            SongSort.HISTORY -> stringResource(Res.string.pm_sort_history)
            SongSort.OLDEST -> stringResource(Res.string.pm_sort_oldest)
        }
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp)
            .padding(start = 16.dp, end = 6.dp)
    ) {
        if (section == PlayModeSection.PLAYLISTS) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .height(28.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.chip)
                    .clickable(role = Role.Button, onClick = onCycleSort)
                    .padding(start = 11.dp, end = 8.dp)
            ) {
                Text(
                    text = label,
                    color = palette.ink,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )
                Icon(
                    PmIcons.ChevronDown,
                    contentDescription = null,
                    tint = palette.ink.copy(alpha = 0.84f),
                    modifier = Modifier.size(13.dp)
                )
            }
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(role = Role.Button, onClick = onCycleSort)
                    .padding(horizontal = 4.dp, vertical = 6.dp)
            ) {
                Icon(
                    PmIcons.Sort,
                    contentDescription = null,
                    tint = palette.ink.copy(alpha = 0.84f),
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = label,
                    color = palette.ink,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )
            }
        }
        Spacer(Modifier.weight(1f))
        if (section == PlayModeSection.PLAYLISTS) {
            IconAction(
                icon = if (gridView) PmIcons.List else PmIcons.Grid,
                description = stringResource(Res.string.pm_switch_view),
                tint = palette.ink,
                onClick = onToggleGrid,
                size = 38.dp,
                iconSize = 18.dp
            )
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .padding(end = 6.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(role = Role.Button, onClick = onSongsHelp)
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Icon(
                    UiIcons.About,
                    contentDescription = null,
                    tint = palette.ink2,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = stringResource(Res.string.pm_songs_how_it_works),
                    color = palette.ink2,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun PlaylistsSection(
    playlists: List<PlayModePlaylistItem>?,
    query: String,
    sort: PlaylistSort,
    gridView: Boolean,
    listState: LazyListState,
    gridState: LazyGridState,
    palette: PlayModePalette,
    onCreate: () -> Unit,
    onPlay: (PlayModePlaylistItem) -> Unit,
    onOpen: (PlayModePlaylistItem) -> Unit,
    onRename: (PlayModePlaylistItem) -> Unit,
    onDelete: (PlayModePlaylistItem) -> Unit,
    modifier: Modifier = Modifier
) {
    if (playlists == null) {
        LazyColumn(modifier.fillMaxWidth(), contentPadding = PaddingValues(bottom = 88.dp)) {
            items(5) { PlaylistRowSkeleton() }
        }
        return
    }
    val trimmed = query.trim()
    val filtered = remember(playlists, trimmed, sort) {
        val matching = if (trimmed.isEmpty()) {
            playlists
        } else {
            playlists.filter { it.name.contains(trimmed, ignoreCase = true) }
        }
        when (sort) {
            PlaylistSort.RECENTS -> matching
            PlaylistSort.AZ -> matching.sortedBy { it.name.lowercase() }
            PlaylistSort.TRACKS -> matching.sortedByDescending { it.videoCount }
        }
    }

    if (filtered.isEmpty() && trimmed.isNotEmpty()) {
        Box(modifier.fillMaxWidth().padding(24.dp)) {
            Text(
                text = stringResource(Res.string.pm_no_match, trimmed),
                color = palette.ink2,
                fontSize = 14.sp
            )
        }
        return
    }

    AnimatedContent(
        targetState = gridView,
        transitionSpec = {
            fadeIn(MotionSpecs.stateFade(180)) togetherWith fadeOut(MotionSpecs.stateFade(110))
        },
        label = "pmPlaylistLayout",
        modifier = modifier.fillMaxWidth()
    ) { isGrid ->
        if (isGrid) {
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Fixed(2),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 88.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (trimmed.isEmpty()) {
                    item(key = "new-playlist-grid") {
                        NewPlaylistGridCard(palette, onCreate)
                    }
                }
                items(filtered, key = { "${it.isRemote}-${it.id}" }) { playlist ->
                    PlaylistGridCard(
                        playlist = playlist,
                        palette = palette,
                        onPlay = { onPlay(playlist) },
                        onOpen = { onOpen(playlist) },
                        onRename = { onRename(playlist) },
                        onDelete = { onDelete(playlist) }
                    )
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 88.dp)
            ) {
                if (trimmed.isEmpty()) {
                    item(key = "new-playlist") {
                        NewPlaylistRow(palette, onCreate)
                    }
                }
                if (filtered.isEmpty()) {
                    item(key = "playlists-empty") {
                        EmptyState(
                            icon = UiIcons.PlaylistStack,
                            title = stringResource(Res.string.pm_playlists_empty_title),
                            message = stringResource(Res.string.pm_playlists_empty_message),
                            modifier = Modifier.fillMaxWidth().padding(top = 48.dp)
                        )
                    }
                } else {
                    items(filtered, key = { "${it.isRemote}-${it.id}" }) { playlist ->
                        PlaylistRow(
                            playlist = playlist,
                            palette = palette,
                            onPlay = { onPlay(playlist) },
                            onOpen = { onOpen(playlist) },
                            onRename = { onRename(playlist) },
                            onDelete = { onDelete(playlist) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NewPlaylistRow(palette: PlayModePalette, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 7.dp)
    ) {
        DashedPlusBox(
            palette = palette,
            modifier = Modifier
                .width(152.dp)
                .height(86.dp)
        )
        Spacer(Modifier.width(14.dp))
        Text(
            text = stringResource(Res.string.pm_new_playlist),
            color = palette.ink,
            fontSize = 14.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun NewPlaylistGridCard(palette: PlayModePalette, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(role = Role.Button, onClick = onClick)
    ) {
        DashedPlusBox(
            palette = palette,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(Res.string.pm_new_playlist),
            color = palette.ink,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun DashedPlusBox(palette: PlayModePalette, modifier: Modifier = Modifier) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.drawBehind {
            val strokePx = 1.5.dp.toPx()
            val dash = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()), 0f)
            val radius = 8.dp.toPx()
            drawRoundRect(
                color = palette.ink2,
                style = Stroke(width = strokePx, pathEffect = dash),
                cornerRadius = CornerRadius(radius, radius)
            )
        }
    ) {
        Icon(
            UiIcons.Plus,
            contentDescription = null,
            tint = palette.ink2,
            modifier = Modifier.size(24.dp)
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlaylistRow(
    playlist: PlayModePlaylistItem,
    palette: PlayModePalette,
    onPlay: () -> Unit,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    val menuItems = playlistMenuItems(playlist, onPlay, onOpen, onRename, onDelete)
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        verticalAlignment = Alignment.Top,
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(interactionSource, pressedScale = 0.985f)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onPlay,
                onLongClick = onOpen
            )
            .padding(start = 16.dp, end = 4.dp, top = 7.dp, bottom = 7.dp)
    ) {
        PlaylistThumb(
            playlist = playlist,
            palette = palette,
            modifier = Modifier
                .width(152.dp)
                .height(86.dp)
        )
        Spacer(Modifier.width(14.dp))
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(top = 2.dp)
        ) {
            Text(
                text = playlist.name,
                color = palette.ink,
                fontSize = 14.5.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.Normal,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            val meta = playlistMetaText(playlist)
            if (meta.isNotEmpty()) {
                Text(
                    text = meta,
                    color = palette.ink2,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 3.dp)
                )
            }
        }
        OverflowMenu(items = menuItems)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlaylistGridCard(
    playlist: PlayModePlaylistItem,
    palette: PlayModePalette,
    onPlay: () -> Unit,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    val menuItems = playlistMenuItems(playlist, onPlay, onOpen, onRename, onDelete)
    val interactionSource = remember { MutableInteractionSource() }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(interactionSource, pressedScale = 0.97f)
            .clip(RoundedCornerShape(10.dp))
            .combinedClickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onPlay,
                onLongClick = onOpen
            )
    ) {
        PlaylistThumb(
            playlist = playlist,
            palette = palette,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
        )
        Row(
            verticalAlignment = Alignment.Top,
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
        ) {
            Column(Modifier.weight(1f).padding(top = 2.dp)) {
                Text(
                    text = playlist.name,
                    color = palette.ink,
                    fontSize = 13.sp,
                    lineHeight = 17.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val meta = playlistMetaText(playlist)
                if (meta.isNotEmpty()) {
                    Text(
                        text = meta,
                        color = palette.ink2,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }
            OverflowMenu(items = menuItems)
        }
    }
}

@Composable
private fun PlaylistThumb(
    playlist: PlayModePlaylistItem,
    palette: PlayModePalette,
    modifier: Modifier = Modifier
) {
    val hasThumbnail = !playlist.thumbnailUrl.isNullOrBlank()
    val isLovedPlaylist = !hasThumbnail && (
        playlist.name.contains("loved", ignoreCase = true) ||
            playlist.name.contains("liked", ignoreCase = true)
        )
    val countDescription = if (playlist.videoCount >= 0) {
        val bounded = playlist.videoCount.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        pluralStringResource(Res.plurals.pm_playlist_videos, bounded, bounded)
    } else {
        null
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(palette.ph)
    ) {
        if (hasThumbnail) {
            AsyncImage(
                model = playlist.thumbnailUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        if (isLovedPlaylist) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    PmIcons.ThumbUpFilled,
                    contentDescription = countDescription,
                    tint = palette.ink,
                    modifier = Modifier.size(22.dp)
                )
                if (playlist.videoCount >= 0) {
                    Text(
                        text = playlist.videoCount.toString(),
                        color = palette.ink,
                        fontSize = 12.sp,
                        lineHeight = 15.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(20.dp)
                    .background(Color.Black.copy(alpha = if (hasThumbnail) 0.65f else 0.42f))
            ) {
                Icon(
                    PmIcons.PlaylistPlay,
                    contentDescription = countDescription,
                    tint = Color.White.copy(alpha = 0.90f),
                    modifier = Modifier.size(13.dp)
                )
                if (playlist.videoCount >= 0) {
                    Text(
                        text = playlist.videoCount.toString(),
                        color = Color.White.copy(alpha = 0.90f),
                        fontSize = 11.sp,
                        lineHeight = 13.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun playlistMenuItems(
    playlist: PlayModePlaylistItem,
    onPlay: () -> Unit,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
): List<MenuItem> = buildList {
    add(MenuItem(stringResource(Res.string.pm_play_in_play_mode), onPlay))
    add(MenuItem(stringResource(Res.string.pm_open_playlist), onOpen))
    if (playlist.isRemote) {
        add(MenuItem(stringResource(Res.string.pm_remove_from_library), onDelete))
    } else {
        add(MenuItem(stringResource(Res.string.pm_rename), onRename))
        add(MenuItem(stringResource(Res.string.pm_delete_playlist), onDelete))
    }
}

@Composable
private fun playlistMetaText(playlist: PlayModePlaylistItem): String {
    val label = stringResource(Res.string.pm_playlist_label)
    val duration = if (playlist.totalDurationSeconds > 0) {
        totalDurationText(playlist.totalDurationSeconds)
    } else {
        null
    }
    return listOfNotNull(label, duration).joinToString(" • ")
}

@Composable
private fun ListenedSongsSection(
    songs: List<ListenedSongEntry>?,
    historyEnabled: Boolean,
    query: String,
    sort: SongSort,
    listState: LazyListState,
    palette: PlayModePalette,
    onPlay: (ListenedSongEntry) -> Unit,
    onMenu: (ListenedSongEntry) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val zone = remember { ZoneId.systemDefault() }
    val today = remember { LocalDate.now(zone) }
    val trimmed = query.trim()

    val grouped = remember(songs, trimmed, sort, zone) {
        if (songs == null) {
            null
        } else {
            val filtered = if (trimmed.isEmpty()) {
                songs
            } else {
                songs.filter {
                    it.video.title.contains(trimmed, ignoreCase = true) ||
                        it.video.channelName.contains(trimmed, ignoreCase = true)
                }
            }
            val ordered = if (sort == SongSort.HISTORY) filtered else filtered.asReversed()
            val byDay = LinkedHashMap<LocalDate, MutableList<ListenedSongEntry>>()
            for (entry in ordered) {
                val date = entry.listenedAt.atZone(zone).toLocalDate()
                byDay.getOrPut(date) { mutableListOf() }.add(entry)
            }
            byDay.entries.map { it.key to it.value.toList() }
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(bottom = 88.dp)
    ) {
        if (!historyEnabled) {
            item(key = "history-off") {
                InfoBanner(
                    icon = UiIcons.History,
                    title = stringResource(Res.string.pm_history_off_title),
                    message = stringResource(Res.string.pm_history_off_message),
                    actionLabel = stringResource(Res.string.pm_settings),
                    onAction = onOpenSettings,
                    doodle = InfoboxDoodle.HISTORY,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }
        }
        when {
            grouped == null -> items(6) { SongRowSkeleton() }
            songs.isNullOrEmpty() -> item(key = "songs-empty") {
                EmptyState(
                    icon = UiIcons.History,
                    title = stringResource(Res.string.pm_listened_empty_title),
                    message = stringResource(Res.string.pm_listened_empty_message),
                    modifier = Modifier.fillMaxWidth().padding(top = 64.dp)
                )
            }
            grouped.isEmpty() -> item(key = "songs-no-match") {
                Text(
                    text = stringResource(Res.string.pm_no_match, trimmed),
                    color = palette.ink2,
                    fontSize = 13.sp,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)
                )
            }
            else -> grouped.forEach { (date, entries) ->
                item(key = "day-$date", contentType = "day") {
                    Text(
                        text = dayHeading(date, today),
                        color = palette.ink2,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp)
                            .semantics { heading() }
                    )
                }
                items(
                    entries,
                    key = { "song-${it.video.localId}-${it.listenedAt.toEpochMilli()}" },
                    contentType = { "song" }
                ) { entry ->
                    ListenedSongRow(
                        entry = entry,
                        today = today,
                        zone = zone,
                        palette = palette,
                        onPlay = { onPlay(entry) },
                        onMenu = { onMenu(entry) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ListenedSongRow(
    entry: ListenedSongEntry,
    today: LocalDate,
    zone: ZoneId,
    palette: PlayModePalette,
    onPlay: () -> Unit,
    onMenu: () -> Unit
) {
    val video = entry.video
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(interactionSource, pressedScale = 0.985f)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onPlay,
                onLongClick = onMenu
            )
            .padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
    ) {
        Box(
            modifier = Modifier
                .width(96.dp)
                .height(54.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(palette.ph)
        ) {
            if (!video.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = video.thumbnailUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            val durationText = Formats.duration(video.durationSeconds)
            if (durationText.isNotEmpty()) {
                Text(
                    text = durationText,
                    color = Color.White.copy(alpha = 0.90f),
                    fontSize = 10.sp,
                    lineHeight = 13.sp,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color(0xB3111111))
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = video.title,
                color = palette.ink,
                fontSize = 13.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            val meta = songMetaText(entry, today, zone)
            if (meta.isNotEmpty()) {
                Text(
                    text = meta,
                    color = palette.ink2,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
                    .height(2.dp)
                    .background(palette.track)
            ) {
                val fraction = video.progress.coerceIn(0f, 1f)
                if (fraction > 0f) {
                    Box(
                        Modifier
                            .fillMaxWidth(fraction)
                            .fillMaxHeight()
                            .background(palette.accent)
                    )
                }
            }
        }
        IconAction(
            icon = UiIcons.More,
            description = stringResource(Res.string.pm_more_options),
            tint = palette.ink2,
            onClick = onMenu,
            size = 40.dp,
            iconSize = 20.dp
        )
    }
}

@Composable
private fun dayHeading(date: LocalDate, today: LocalDate): String = when (date) {
    today -> stringResource(Res.string.pm_today)
    today.minusDays(1) -> stringResource(Res.string.pm_yesterday)
    else -> Formats.shortDate(rememberPlatformContext(), date)
}

@Composable
private fun songMetaText(
    entry: ListenedSongEntry,
    today: LocalDate,
    zone: ZoneId
): String {
    val date = entry.listenedAt.atZone(zone).toLocalDate()
    val listened = if (date == today.minusDays(1)) {
        stringResource(Res.string.pm_listened_yesterday)
    } else {
        stringResource(Res.string.pm_listened_ago, relativeTimeText(entry.listenedAt))
    }
    return listOfNotNull(
        entry.video.channelName.takeIf { it.isNotBlank() },
        listened
    ).joinToString(" • ")
}

@Composable
private fun PlaylistRowSkeleton() {
    Row(
        verticalAlignment = Alignment.Top,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 7.dp)
    ) {
        Skeleton(Modifier.width(152.dp).height(86.dp), RoundedCornerShape(8.dp))
        Spacer(Modifier.width(14.dp))
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(top = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Skeleton(Modifier.fillMaxWidth(0.62f).height(15.dp))
            Skeleton(Modifier.fillMaxWidth(0.36f).height(12.dp))
        }
    }
}

@Composable
private fun SongRowSkeleton() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        Skeleton(Modifier.width(96.dp).height(54.dp), RoundedCornerShape(4.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Skeleton(Modifier.fillMaxWidth(0.85f).height(13.dp))
            Skeleton(Modifier.fillMaxWidth(0.55f).height(11.dp))
        }
    }
}

@Composable
private fun PlaylistDialogs(
    dialog: PlaylistDialogState?,
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit,
    onRename: (Long, String) -> Unit,
    onDelete: (PlayModePlaylistItem) -> Unit
) {
    when (dialog) {
        null -> Unit
        PlaylistDialogState.Create -> TextPromptDialog(
            title = stringResource(Res.string.pm_new_playlist),
            confirmLabel = stringResource(Res.string.pm_create),
            placeholder = stringResource(Res.string.pm_playlist_name),
            onConfirm = onCreate,
            onDismiss = onDismiss
        )
        is PlaylistDialogState.Rename -> TextPromptDialog(
            title = stringResource(Res.string.pm_rename_playlist),
            confirmLabel = stringResource(Res.string.pm_rename),
            initial = dialog.playlist.name,
            placeholder = stringResource(Res.string.pm_playlist_name),
            onConfirm = { name -> onRename(dialog.playlist.id, name) },
            onDismiss = onDismiss
        )
        is PlaylistDialogState.Delete -> ConfirmDialog(
            title = stringResource(Res.string.pm_delete_playlist_title),
            message = stringResource(Res.string.pm_delete_playlist_message, dialog.playlist.name),
            confirmLabel = stringResource(Res.string.pm_delete),
            onConfirm = { onDelete(dialog.playlist) },
            onDismiss = onDismiss
        )
    }
}

private object PmIcons {
    val Sort by lazy {
        stroke(
            "M3 9l4-4 4 4M7 5v14",
            "M21 15l-4 4-4-4M17 19V5"
        )
    }
    val ChevronDown by lazy {
        stroke("M6 9l6 6 6-6", width = 1.6f)
    }
    val Grid by lazy {
        stroke(
            "M4 4h6v6H4z",
            "M14 4h6v6h-6z",
            "M4 14h6v6H4z",
            "M14 14h6v6h-6z"
        )
    }
    val List by lazy {
        stroke("M4 6h16M4 12h16M4 18h16")
    }
    val PlaylistPlay by lazy {
        fill(
            "M3 6h14v1.8H3z",
            "M3 10.5h14v1.8H3z",
            "M3 15h9v1.8H3z",
            "M14.5 13.5v6.5l5.8-3.25z"
        )
    }
    val ThumbUpFilled by lazy {
        fill(
            "M3 10.5h3.5V20H3z",
            "M8 20h9.2a2 2 0 0 0 2-1.8l1.1-6.1a1.8 1.8 0 0 0-1.8-2.1h-5.9l0.9-4.4a1.5 1.5 0 0 0-2.7-1.2L8 10.5V20z"
        )
    }

    private fun stroke(vararg paths: String, width: Float = 1.65f): ImageVector {
        val builder = ImageVector.Builder(
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        )
        paths.forEach { path ->
            builder.addPath(
                pathData = PathParser().parsePathString(path).toNodes(),
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = width,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            )
        }
        return builder.build()
    }

    private fun fill(vararg paths: String): ImageVector {
        val builder = ImageVector.Builder(
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        )
        paths.forEach { path ->
            builder.addPath(
                pathData = PathParser().parsePathString(path).toNodes(),
                fill = SolidColor(Color.Black)
            )
        }
        return builder.build()
    }
}
