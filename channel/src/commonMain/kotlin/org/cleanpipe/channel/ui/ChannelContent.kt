package org.cleanpipe.channel.ui

import org.cleanpipe.channel.resources.Res
import org.cleanpipe.channel.resources.ch_about_country
import org.cleanpipe.channel.resources.ch_about_description
import org.cleanpipe.channel.resources.ch_about_details
import org.cleanpipe.channel.resources.ch_about_links
import org.cleanpipe.channel.resources.ch_about_no_description
import org.cleanpipe.channel.resources.ch_about_subscribers
import org.cleanpipe.channel.resources.ch_about_topics
import org.cleanpipe.channel.resources.ch_about_videos
import org.cleanpipe.channel.resources.ch_about_views
import org.cleanpipe.channel.resources.ch_empty_playlists
import org.cleanpipe.channel.resources.ch_empty_videos
import org.cleanpipe.channel.resources.ch_failed_message
import org.cleanpipe.channel.resources.ch_failed_title
import org.cleanpipe.channel.resources.ch_list_failed
import org.cleanpipe.channel.resources.ch_notifications
import org.cleanpipe.channel.resources.ch_open_in_browser
import org.cleanpipe.channel.resources.ch_play_all
import org.cleanpipe.channel.resources.ch_playlist_videos
import org.cleanpipe.channel.resources.ch_retry
import org.cleanpipe.channel.resources.ch_search
import org.cleanpipe.channel.resources.ch_search_clear
import org.cleanpipe.channel.resources.ch_search_empty
import org.cleanpipe.channel.resources.ch_search_hint
import org.cleanpipe.channel.resources.ch_search_prompt
import org.cleanpipe.channel.resources.ch_share_channel
import org.cleanpipe.channel.resources.ch_sort_latest
import org.cleanpipe.channel.resources.ch_sort_oldest
import org.cleanpipe.channel.resources.ch_sort_popular
import org.cleanpipe.channel.resources.ch_subscribe
import org.cleanpipe.channel.resources.ch_subscribed
import org.cleanpipe.channel.resources.ch_subscribers
import org.cleanpipe.channel.resources.ch_tab_about
import org.cleanpipe.channel.resources.ch_tab_live
import org.cleanpipe.channel.resources.ch_tab_playlists
import org.cleanpipe.channel.resources.ch_tab_shorts
import org.cleanpipe.channel.resources.ch_tab_videos
import org.cleanpipe.channel.resources.ch_verified
import org.cleanpipe.channel.resources.ch_video_count
import org.cleanpipe.ui.resources.Res as UiRes
import org.cleanpipe.ui.resources.ui_back

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalUriHandler
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import org.cleanpipe.channel.ChannelAboutDetails
import org.cleanpipe.channel.ChannelProfile
import org.cleanpipe.channel.ChannelSort
import org.cleanpipe.channel.ChannelTabKind
import org.cleanpipe.channel.PlaylistItem
import org.cleanpipe.ui.Formats
import org.cleanpipe.ui.VideoItem
import org.cleanpipe.ui.components.ActionPill
import org.cleanpipe.ui.components.Avatar
import org.cleanpipe.ui.components.Divider
import org.cleanpipe.ui.components.EmptyState
import org.cleanpipe.ui.components.IconAction
import org.cleanpipe.ui.components.MenuItem
import org.cleanpipe.ui.components.OverflowMenu
import org.cleanpipe.ui.components.PlaylistCover
import org.cleanpipe.ui.components.ScreenTopBar
import org.cleanpipe.ui.components.Skeleton
import org.cleanpipe.ui.components.TextAction
import org.cleanpipe.ui.components.VideoRow
import org.cleanpipe.ui.components.VideoRowActions
import org.cleanpipe.ui.components.VideoRowSkeleton
import org.cleanpipe.ui.theme.LibronFontFamily
import org.cleanpipe.ui.theme.LocalUiColors
import org.cleanpipe.ui.theme.UiIcons
import org.cleanpipe.ui.theme.colorfulSmokeBackground
import org.cleanpipe.ui.theme.rememberVideoPalette
import org.cleanpipe.ui.isWebUri
import org.cleanpipe.ui.videoDetailsText

/** What the page's controls do. */
internal class ChannelActions(
    val back: () -> Unit,
    val share: () -> Unit,
    val openInBrowser: () -> Unit,
    val reload: () -> Unit,
    val select: (ChannelTabKind) -> Unit,
    val loadMore: (ChannelTabKind) -> Unit,
    val retryList: (ChannelTabKind) -> Unit,
    val subscribe: (notify: Boolean) -> Unit,
    val manageSubscription: () -> Unit,
    val playAll: (List<VideoItem>) -> Unit,
    val openPlaylist: (PlaylistItem) -> Unit,
    val setSort: (ChannelTabKind, ChannelSort) -> Unit,
    val retryAbout: () -> Unit,
    val openSearch: () -> Unit,
    val closeSearch: () -> Unit,
    val updateQuery: (String) -> Unit,
    val submitSearch: () -> Unit,
    val loadMoreSearch: () -> Unit,
    val retrySearch: () -> Unit
)

private val BAR_HEIGHT = 56.dp
private val BANNER_HEIGHT = 124.dp
private val TAB_HEIGHT = 48.dp

/** How many items from the end of a list the next page is asked for. */
private const val PAGE_AHEAD = 4

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ChannelContent(state: ChannelState, videos: VideoRowActions, actions: ChannelActions) {
    val colors = LocalUiColors.current
    if (state.profile is ProfileState.Failed) {
        Column(Modifier.fillMaxSize().background(colors.page)) {
            ScreenTopBar(title = "", onBack = actions.back)
            EmptyState(
                icon = UiIcons.Error,
                title = stringResource(Res.string.ch_failed_title),
                message = stringResource(Res.string.ch_failed_message),
                primaryLabel = stringResource(Res.string.ch_retry),
                onPrimary = actions.reload,
                modifier = Modifier.fillMaxSize()
            )
        }
        return
    }

    if (state.search != null) {
        ChannelSearch(state, state.search, videos, actions)
        return
    }

    val profile = (state.profile as? ProfileState.Loaded)?.profile
    val kind = state.selected
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val bannerPx = with(density) { BANNER_HEIGHT.toPx() }
    val barPx = with(density) { BAR_HEIGHT.toPx() }

    // The bar turns from floating buttons into a solid bar as the banner scrolls out from under it.
    val barProgress by remember(bannerPx, barPx) {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) {
                1f
            } else {
                ((listState.firstVisibleItemScrollOffset - (bannerPx - 2 * barPx)) / barPx).coerceIn(0f, 1f)
            }
        }
    }

    // A tab with a shorter list would leave the page scrolled past its end.
    LaunchedEffect(kind) {
        if (listState.firstVisibleItemIndex > 0) listState.scrollToItem(1)
    }
    LaunchedEffect(kind, listState) {
        if (kind == null) return@LaunchedEffect
        snapshotFlow {
            val info = listState.layoutInfo
            info.totalItemsCount > 0 && (info.visibleItemsInfo.lastOrNull()?.index ?: 0) >= info.totalItemsCount - PAGE_AHEAD
        }
            .distinctUntilChanged()
            .filter { it }
            .collect { actions.loadMore(kind) }
    }

    val channelArtUrl = profile?.bannerUrl ?: profile?.avatarUrl
    val channelPalette = rememberVideoPalette(channelArtUrl, profile?.url ?: state.name)

    Box(
        Modifier
            .fillMaxSize()
            .colorfulSmokeBackground(
                baseColor = colors.page,
                isDark = colors.isDark,
                paletteOverride = channelPalette,
                intensityScale = 0.88f
            )
    ) {
        LazyColumn(
            state = listState,
            // The page's own bar floats over the first item and holds the tabs below it.
            contentPadding = PaddingValues(top = BAR_HEIGHT, bottom = 16.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item(key = "header", contentType = "header") {
                ChannelHeader(state, profile, actions, Modifier.pullUp(BAR_HEIGHT))
            }
            if (state.tabs.isNotEmpty()) {
                stickyHeader(key = "tabs", contentType = "tabs") {
                    TabStrip(state.tabs, kind, actions.select)
                }
            }
            when {
                profile == null -> items(SKELETON_ROWS, key = { "loading-$it" }) { VideoRowSkeleton() }
                kind == ChannelTabKind.ABOUT -> item(key = "about", contentType = "about") { AboutSection(profile, state.about, actions) }
                kind == ChannelTabKind.PLAYLISTS -> playlistItems(state.tab, actions)
                kind != null -> videoItems(kind, state.sort, state.tab, videos, actions)
                else -> Unit
            }
        }
        TopBar(state, profile, barProgress, actions)
    }
}

private const val SKELETON_ROWS = 5

/** The lists whose order can be chosen. */
private val SORTABLE = setOf(ChannelTabKind.VIDEOS, ChannelTabKind.SHORTS, ChannelTabKind.LIVE)

/** Latest, Popular and Oldest, the chips of YouTube's own page. */
@Composable
private fun SortChips(selected: ChannelSort, onSelect: (ChannelSort) -> Unit) {
    val colors = LocalUiColors.current
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        ChannelSort.values().forEach { sort ->
            val isSelected = sort == selected
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .height(32.dp)
                    .clip(CircleShape)
                    .background(if (isSelected) colors.textPrimary else colors.chip)
                    .clickable(role = Role.RadioButton) { onSelect(sort) }
                    .semantics { this.selected = isSelected }
                    .padding(horizontal = 14.dp)
            ) {
                Text(
                    stringResource(
                        when (sort) {
                            ChannelSort.LATEST -> Res.string.ch_sort_latest
                            ChannelSort.POPULAR -> Res.string.ch_sort_popular
                            ChannelSort.OLDEST -> Res.string.ch_sort_oldest
                        }
                    ),
                    color = if (isSelected) colors.page else colors.chipText,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }
    }
}

/** Draws the item [amount] higher while it takes that much less room, so it can start under a bar. */
private fun Modifier.pullUp(amount: Dp): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val up = amount.roundToPx()
    layout(placeable.width, (placeable.height - up).coerceAtLeast(0)) { placeable.place(0, -up) }
}

/** The bar over the page: floating buttons on the banner, the channel's name and a Subscribe pill once scrolled. */
@Composable
private fun TopBar(state: ChannelState, profile: ChannelProfile?, progress: Float, actions: ChannelActions) {
    val colors = LocalUiColors.current
    val name = profile?.name ?: state.name
    val backdrop = colors.page.copy(alpha = 0.6f * (1f - progress))
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .height(BAR_HEIGHT)
            .background(colors.page.copy(alpha = progress))
            .padding(horizontal = 4.dp)
    ) {
        Box(Modifier.clip(CircleShape).background(backdrop)) {
            IconAction(UiIcons.Back, stringResource(UiRes.string.ui_back), colors.textPrimary, actions.back)
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp).graphicsLayer { alpha = progress }
        ) {
            Avatar(profile?.avatarUrl, name, 30.dp)
            Text(
                name,
                color = colors.textPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (progress > 0.5f) SubscribePill(state.follow, actions, small = true)
        }
        if (profile != null) {
            Box(Modifier.clip(CircleShape).background(backdrop)) {
                IconAction(UiIcons.Search, stringResource(Res.string.ch_search), colors.textPrimary, actions.openSearch)
            }
            Spacer(Modifier.width(4.dp))
        }
        Box(Modifier.clip(CircleShape).background(backdrop)) {
            OverflowMenu(
                listOf(
                    MenuItem(stringResource(Res.string.ch_share_channel), actions.share),
                    MenuItem(stringResource(Res.string.ch_open_in_browser), actions.openInBrowser)
                )
            )
        }
    }
}

@Composable
private fun ChannelHeader(state: ChannelState, profile: ChannelProfile?, actions: ChannelActions, modifier: Modifier) {
    val colors = LocalUiColors.current
    val name = profile?.name ?: state.name
    Column(modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(BANNER_HEIGHT).background(colors.skeleton)) {
            if (profile == null) {
                Skeleton(Modifier.fillMaxSize(), RoundedCornerShape(0.dp))
            } else if (profile.bannerUrl != null) {
                AsyncImage(
                    model = profile.bannerUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp)
        ) {
            Avatar(profile?.avatarUrl, name, 72.dp)
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        name,
                        color = colors.textPrimary,
                        fontSize = 20.sp,
                        lineHeight = 25.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (profile?.isVerified == true) {
                        Icon(
                            UiIcons.Check,
                            contentDescription = stringResource(Res.string.ch_verified),
                            tint = colors.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                if (profile == null) {
                    Skeleton(Modifier.padding(top = 6.dp).size(width = 140.dp, height = 14.dp))
                } else {
                    profile.handle?.let { handle ->
                        Text(
                            handle,
                            color = colors.textSecondary,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                    val counts = listOfNotNull(
                        profile.subscriberCount.takeIf { it >= 0 }?.let { subscribersText(it) },
                        profile.videoCount.takeIf { it >= 0 }?.let { videosText(it) }
                    )
                    if (counts.isNotEmpty()) {
                        Text(
                            counts.joinToString(" \u2022 "),
                            color = colors.textSecondary,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                }
            }
        }
        if (profile != null && profile.description.isNotBlank()) {
            Text(
                profile.description.trim(),
                fontFamily = LibronFontFamily,
                color = colors.textSecondary,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button) { actions.select(ChannelTabKind.ABOUT) }
                    .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            SubscribePill(state.follow, actions, small = false, modifier = Modifier.weight(1f))
            BellButton(state.follow, actions)
        }
    }
}

@Composable
private fun videosText(count: Long): String =
    pluralStringResource(Res.plurals.ch_video_count, count.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), Formats.compactCount(count))

@Composable
private fun subscribersText(count: Long): String =
    pluralStringResource(Res.plurals.ch_subscribers, count.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), Formats.compactCount(count))

/** "Subscribe", or "Subscribed" once the user follows; the latter opens the subscription sheet. */
@Composable
private fun SubscribePill(follow: FollowStatus, actions: ChannelActions, small: Boolean, modifier: Modifier = Modifier) {
    val colors = LocalUiColors.current
    val height = if (small) 32.dp else 44.dp
    if (follow == FollowStatus.Unknown) {
        Skeleton(modifier.height(height).then(if (small) Modifier.width(88.dp) else Modifier), CircleShape)
        return
    }
    val following = follow is FollowStatus.Following
    val content = if (following) colors.chipText else colors.onAccent
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        modifier = modifier
            .height(height)
            .clip(CircleShape)
            .background(if (following) colors.chip else colors.accent)
            .clickable(role = Role.Button) { if (following) actions.manageSubscription() else actions.subscribe(false) }
            .padding(horizontal = if (small) 14.dp else 20.dp)
    ) {
        if (following) Icon(UiIcons.Check, contentDescription = null, tint = content, modifier = Modifier.size(if (small) 14.dp else 18.dp))
        Text(
            stringResource(if (following) Res.string.ch_subscribed else Res.string.ch_subscribe),
            color = content,
            fontSize = if (small) 13.sp else 15.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

/** Filled while notifications are on. Tapping it manages the subscription, or subscribes with notifications on. */
@Composable
private fun BellButton(follow: FollowStatus, actions: ChannelActions) {
    val colors = LocalUiColors.current
    if (follow == FollowStatus.Unknown) {
        Skeleton(Modifier.size(44.dp), CircleShape)
        return
    }
    val following = follow as? FollowStatus.Following
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(colors.chip)
            .clickable(
                onClickLabel = stringResource(Res.string.ch_notifications),
                role = Role.Button
            ) { if (following != null) actions.manageSubscription() else actions.subscribe(true) }
    ) {
        Icon(
            if (following?.notify == true) UiIcons.BellFilled else UiIcons.Bell,
            contentDescription = stringResource(Res.string.ch_notifications),
            tint = colors.chipText,
            modifier = Modifier.size(22.dp)
        )
    }
}

/** Equal-width tabs with an accent line under the chosen one. */
@Composable
private fun TabStrip(tabs: List<ChannelTabKind>, selected: ChannelTabKind?, onSelect: (ChannelTabKind) -> Unit) {
    val colors = LocalUiColors.current
    Column(Modifier.fillMaxWidth().background(colors.page)) {
        Row(Modifier.fillMaxWidth().height(TAB_HEIGHT)) {
            tabs.forEach { tab ->
                val isSelected = tab == selected
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .clickable(role = Role.Tab) { onSelect(tab) }
                        .semantics { this.selected = isSelected }
                ) {
                    Text(
                        tab.label(),
                        color = if (isSelected) colors.textPrimary else colors.textSecondary,
                        fontSize = 14.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (isSelected) {
                        Box(
                            Modifier
                                .align(Alignment.BottomCenter)
                                .padding(horizontal = 10.dp)
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                                .background(colors.accent)
                        )
                    }
                }
            }
        }
        Divider()
    }
}

@Composable
private fun ChannelTabKind.label(): String = stringResource(
    when (this) {
        ChannelTabKind.VIDEOS -> Res.string.ch_tab_videos
        ChannelTabKind.SHORTS -> Res.string.ch_tab_shorts
        ChannelTabKind.LIVE -> Res.string.ch_tab_live
        ChannelTabKind.PLAYLISTS -> Res.string.ch_tab_playlists
        ChannelTabKind.ABOUT -> Res.string.ch_tab_about
    }
)

private fun LazyListScope.videoItems(kind: ChannelTabKind, sort: ChannelSort, tab: TabState, videos: VideoRowActions, actions: ChannelActions) {
    if (kind in SORTABLE) {
        item(key = "sort", contentType = "sort") { SortChips(sort) { actions.setSort(kind, it) } }
    }
    if (kind == ChannelTabKind.VIDEOS && tab.videos.isNotEmpty()) {
        item(key = "play-all", contentType = "play-all") {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                ActionPill(stringResource(Res.string.ch_play_all), UiIcons.Play, primary = true, onClick = { actions.playAll(tab.videos) })
            }
        }
    }
    items(tab.videos, key = { it.url }, contentType = { "video" }) { video ->
        VideoRow(video, videoDetailsText(video, withChannel = false), videos, withChannel = false)
    }
    listEnd(kind, tab, actions, isEmpty = tab.videos.isEmpty(), emptyText = Res.string.ch_empty_videos)
}

private fun LazyListScope.playlistItems(tab: TabState, actions: ChannelActions) {
    items(tab.playlists.chunked(2), key = { it.first().url }, contentType = { "playlists" }) { pair ->
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            pair.forEach { playlist -> PlaylistCell(playlist, { actions.openPlaylist(playlist) }, Modifier.weight(1f)) }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
    }
    listEnd(ChannelTabKind.PLAYLISTS, tab, actions, isEmpty = tab.playlists.isEmpty(), emptyText = Res.string.ch_empty_playlists)
}

/** What closes a list: placeholders while it loads, a retry after a failure, or a note when it is empty. */
private fun LazyListScope.listEnd(kind: ChannelTabKind, tab: TabState, actions: ChannelActions, isEmpty: Boolean, emptyText: StringResource) {
    when {
        tab.failed -> item(key = "failed", contentType = "note") {
            val colors = LocalUiColors.current
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp)
            ) {
                Text(stringResource(Res.string.ch_list_failed), color = colors.textSecondary, fontSize = 14.sp, modifier = Modifier.weight(1f))
                TextAction(stringResource(Res.string.ch_retry), { actions.retryList(kind) })
            }
        }
        !tab.loaded || tab.loading -> items(if (tab.loaded) 2 else SKELETON_ROWS, key = { "skeleton-$it" }, contentType = { "skeleton" }) {
            VideoRowSkeleton()
        }
        isEmpty -> item(key = "empty", contentType = "note") {
            Text(
                stringResource(emptyText),
                color = LocalUiColors.current.textSecondary,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                modifier = Modifier.fillMaxWidth().padding(16.dp)
            )
        }
    }
}

/** A playlist of the channel: a stacked cover with the number of videos on it, and the name. */
@Composable
private fun PlaylistCell(playlist: PlaylistItem, onClick: () -> Unit, modifier: Modifier) {
    val colors = LocalUiColors.current
    Column(modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClick = onClick)) {
        Box {
            PlaylistCover(playlist.thumbnailUrl, Modifier.fillMaxWidth().aspectRatio(16f / 9f), corner = 10.dp, strip = 6.dp, stripInset = 12.dp)
            if (playlist.videoCount >= 0) {
                Text(
                    pluralStringResource(
                        Res.plurals.ch_playlist_videos,
                        playlist.videoCount.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
                        Formats.compactCount(playlist.videoCount)
                    ),
                    color = Color.White,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 6.dp, bottom = 6.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Black.copy(alpha = 0.8f))
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                )
            }
        }
        Text(
            playlist.name,
            color = colors.textPrimary,
            fontSize = 14.sp,
            lineHeight = 19.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AboutSection(profile: ChannelProfile, about: AboutState?, actions: ChannelActions) {
    val colors = LocalUiColors.current
    // What the About tells is the exact version of what the header says, so it replaces it where it is there
    val details = (about as? AboutState.Loaded)?.details
    val description = profile.description
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AboutLabel(stringResource(Res.string.ch_about_description))
            if (description.isBlank()) {
                Text(stringResource(Res.string.ch_about_no_description), color = colors.textSecondary, fontSize = 14.sp, lineHeight = 20.sp)
            } else {
                Text(linkified(description.trim()), fontFamily = LibronFontFamily, color = colors.textPrimary, fontSize = 14.sp, lineHeight = 20.sp)
            }
        }
        if (profile.tags.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AboutLabel(stringResource(Res.string.ch_about_topics))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    profile.tags.forEach { tag ->
                        Text(
                            tag,
                            color = colors.chipText,
                            fontSize = 13.sp,
                            maxLines = 1,
                            modifier = Modifier.clip(CircleShape).background(colors.chip).padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }
        val rows = detailRows(profile, details)
        if (rows.isNotEmpty() || details?.joined != null) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AboutLabel(stringResource(Res.string.ch_about_details))
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(colors.card).padding(horizontal = 16.dp)) {
                    rows.forEach { (label, value) -> DetailRow(label, value) }
                    details?.joined?.let { joined ->
                        Text(joined, color = colors.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(vertical = 14.dp))
                    }
                }
            }
        }
        when (about) {
            AboutState.Loading -> Skeleton(Modifier.fillMaxWidth().height(64.dp), RoundedCornerShape(14.dp))
            AboutState.Failed -> Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(Res.string.ch_list_failed), color = colors.textSecondary, fontSize = 14.sp, modifier = Modifier.weight(1f))
                TextAction(stringResource(Res.string.ch_retry), actions.retryAbout)
            }
            else -> Unit
        }
        if (!details?.links.isNullOrEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AboutLabel(stringResource(Res.string.ch_about_links))
                val uriHandler = LocalUriHandler.current
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(colors.card)) {
                    details?.links?.forEach { link ->
                        Column(
                            Modifier
                                .fillMaxWidth()
                                // The about links come from the server; only web ones are opened.
                                .clickable(role = Role.Button) {
                                    if (isWebUri(link.url)) {
                                        runCatching { uriHandler.openUri(link.url) }
                                    }
                                }
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            Text(link.title, color = colors.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(link.url.removePrefix("https://").removePrefix("http://").removeSuffix("/"), color = colors.link, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            ActionPill(stringResource(Res.string.ch_share_channel), UiIcons.Share, primary = false, onClick = actions.share)
            ActionPill(stringResource(Res.string.ch_open_in_browser), UiIcons.Link, primary = false, onClick = actions.openInBrowser)
        }
    }
}

/** The rows of the Details card: the exact counts of the About where there are, the rounded ones of the page otherwise. */
@Composable
private fun detailRows(profile: ChannelProfile, details: ChannelAboutDetails?): List<Pair<String, String>> = buildList {
    if (profile.subscriberCount >= 0) add(stringResource(Res.string.ch_about_subscribers) to Formats.compactCount(profile.subscriberCount))
    val views = details?.viewCount ?: -1
    if (views >= 0) add(stringResource(Res.string.ch_about_views) to Formats.compactCount(views))
    val videos = details?.videoCount?.takeIf { it >= 0 } ?: profile.videoCount
    if (videos >= 0) add(stringResource(Res.string.ch_about_videos) to Formats.compactCount(videos))
    details?.country?.let { add(stringResource(Res.string.ch_about_country) to it) }
}

@Composable
private fun AboutLabel(text: String) {
    Text(text, color = LocalUiColors.current.textSecondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun DetailRow(label: String, value: String) {
    val colors = LocalUiColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth().height(48.dp)
    ) {
        Text(label, color = colors.textSecondary, fontSize = 14.sp)
        Text(value, color = colors.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

private val URL_PATTERN = Regex("""https?://[^\s<>"]+[^\s<>".,;:!?)\]]""")

/** [text] with its web addresses made into links. */
@Composable
private fun linkified(text: String): AnnotatedString {
    val link = LocalUiColors.current.link
    return remember(text, link) {
        val styles = TextLinkStyles(SpanStyle(color = link))
        buildAnnotatedString {
            var last = 0
            for (match in URL_PATTERN.findAll(text)) {
                append(text.substring(last, match.range.first))
                pushLink(LinkAnnotation.Url(match.value, styles))
                append(match.value)
                pop()
                last = match.range.last + 1
            }
            append(text.substring(last))
        }
    }
}

/** Searching the channel: the field, and the videos and playlists of the channel which match. */
@Composable
private fun ChannelSearch(state: ChannelState, search: SearchState, videos: VideoRowActions, actions: ChannelActions) {
    val colors = LocalUiColors.current
    val listState = rememberLazyListState()
    LaunchedEffect(search.submitted, listState) {
        snapshotFlow {
            val info = listState.layoutInfo
            info.totalItemsCount > 0 && (info.visibleItemsInfo.lastOrNull()?.index ?: 0) >= info.totalItemsCount - PAGE_AHEAD
        }
            .distinctUntilChanged()
            .filter { it }
            .collect { actions.loadMoreSearch() }
    }
    val name = (state.profile as? ProfileState.Loaded)?.profile?.name ?: state.name
    Column(Modifier.fillMaxSize().background(colors.page)) {
        SearchBar(search, name, actions)
        val list = search.list
        when {
            search.submitted == null -> Text(
                stringResource(Res.string.ch_search_prompt, name),
                color = colors.textSecondary,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                modifier = Modifier.fillMaxWidth().padding(16.dp)
            )
            else -> LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 16.dp), modifier = Modifier.fillMaxSize()) {
                items(list.videos, key = { it.url }, contentType = { "video" }) { video ->
                    VideoRow(video, videoDetailsText(video, withChannel = false), videos, withChannel = false)
                }
                items(list.playlists.chunked(2), key = { "playlist-" + it.first().url }, contentType = { "playlists" }) { pair ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        pair.forEach { playlist -> PlaylistCell(playlist, { actions.openPlaylist(playlist) }, Modifier.weight(1f)) }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
                when {
                    list.failed -> item(key = "failed", contentType = "note") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp)
                        ) {
                            Text(stringResource(Res.string.ch_list_failed), color = colors.textSecondary, fontSize = 14.sp, modifier = Modifier.weight(1f))
                            TextAction(stringResource(Res.string.ch_retry), actions.retrySearch)
                        }
                    }
                    !list.loaded || list.loading -> items(if (list.loaded) 2 else SKELETON_ROWS, key = { "skeleton-$it" }, contentType = { "skeleton" }) {
                        VideoRowSkeleton()
                    }
                    list.videos.isEmpty() && list.playlists.isEmpty() -> item(key = "empty", contentType = "note") {
                        Text(
                            stringResource(Res.string.ch_search_empty, search.submitted.orEmpty()),
                            color = colors.textSecondary,
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            modifier = Modifier.fillMaxWidth().padding(16.dp)
                        )
                    }
                }
            }
        }
    }
}

private val SEARCH_FIELD_SHAPE = RoundedCornerShape(22.dp)

/** Back, and the rounded field the text to search for is typed in. */
@Composable
private fun SearchBar(search: SearchState, channelName: String, actions: ChannelActions) {
    val colors = LocalUiColors.current
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    // Opening the search is about typing, so the field takes the focus and brings the keyboard up
    LaunchedEffect(Unit) {
        if (search.submitted == null) {
            focusRequester.requestFocus()
            keyboard?.show()
        }
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().height(BAR_HEIGHT).padding(start = 4.dp, end = 12.dp)
    ) {
        IconAction(UiIcons.Back, stringResource(UiRes.string.ui_back), colors.textPrimary, actions.closeSearch)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .weight(1f)
                .height(44.dp)
                .clip(SEARCH_FIELD_SHAPE)
                .background(colors.chip)
                .padding(start = 16.dp, end = 2.dp)
        ) {
            BasicTextField(
                value = search.query,
                onValueChange = actions.updateQuery,
                singleLine = true,
                textStyle = TextStyle(color = colors.textPrimary, fontSize = 16.sp),
                cursorBrush = SolidColor(colors.accent),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                    imeAction = ImeAction.Search
                ),
                keyboardActions = KeyboardActions(onSearch = {
                    if (search.query.isNotBlank()) {
                        focusManager.clearFocus()
                        keyboard?.hide()
                        actions.submitSearch()
                    }
                }),
                modifier = Modifier.weight(1f).focusRequester(focusRequester),
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (search.query.isEmpty()) {
                            Text(stringResource(Res.string.ch_search_hint, channelName), color = colors.textSecondary, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        inner()
                    }
                }
            )
            if (search.query.isNotEmpty()) {
                IconAction(
                    UiIcons.Close,
                    stringResource(Res.string.ch_search_clear),
                    colors.textSecondary,
                    { actions.updateQuery("") },
                    size = 40.dp,
                    iconSize = 20.dp
                )
            }
        }
    }
}
