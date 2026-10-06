package org.cleanpipe.home.ui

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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import org.cleanpipe.home.R
import org.cleanpipe.ui.Formats
import org.cleanpipe.ui.components.EmptyState
import org.cleanpipe.ui.components.IconAction
import org.cleanpipe.ui.components.InfoBanner
import org.cleanpipe.ui.components.MenuItem
import org.cleanpipe.ui.components.OverflowMenu
import org.cleanpipe.ui.components.ProgressLine
import org.cleanpipe.ui.components.TextAction
import org.cleanpipe.ui.components.VideoCard
import org.cleanpipe.ui.components.VideoCardSkeleton
import org.cleanpipe.ui.components.VideoRowActions
import org.cleanpipe.ui.theme.LocalUiColors
import org.cleanpipe.ui.theme.UiIcons

private val BAR_HEIGHT = 56.dp

/** What the user can do on Home. */
internal class HomeActions(
    val search: () -> Unit,
    val settings: () -> Unit,
    val explore: () -> Unit,
    val import: () -> Unit,
    val setFeedOnHome: (Boolean) -> Unit,
    val refresh: () -> Unit,
    val videos: VideoRowActions
)

@Composable
internal fun HomeContent(state: HomeUiState, actions: HomeActions) {
    val colors = LocalUiColors.current
    val barPx = with(LocalDensity.current) { BAR_HEIGHT.toPx() }
    // 0 while the bar shows, -barPx once scrolling down has tucked it away.
    val barOffset = remember { mutableFloatStateOf(0f) }
    val tuckBar = remember(barPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                barOffset.floatValue = (barOffset.floatValue + available.y).coerceIn(-barPx, 0f)
                return Offset.Zero
            }
        }
    }
    val hasList = state is HomeUiState.Feed
    LaunchedEffect(hasList) { if (!hasList) barOffset.floatValue = 0f }

    Box(
        Modifier
            .fillMaxSize()
            .background(colors.page)
            .then(if (hasList) Modifier.nestedScroll(tuckBar) else Modifier)
    ) {
        val belowBar = Modifier.fillMaxSize().padding(top = BAR_HEIGHT)
        when (state) {
            HomeUiState.Starting -> Unit
            HomeUiState.FeedOff -> HomeLanding(actions, belowBar)
            HomeUiState.NoChannels -> EmptyState(
                icon = UiIcons.AddChannel,
                title = stringResource(R.string.hm_no_channels_title),
                message = stringResource(R.string.hm_no_channels_message),
                primaryLabel = stringResource(R.string.hm_find_channels),
                onPrimary = actions.explore,
                secondaryLabel = stringResource(R.string.hm_import_subscriptions),
                onSecondary = actions.import,
                modifier = belowBar
            )
            is HomeUiState.Loading -> Column(belowBar.padding(top = 8.dp)) {
                repeat(3) { VideoCardSkeleton() }
            }
            is HomeUiState.Feed -> FeedList(state, actions)
        }

        Column(
            Modifier
                .offset { IntOffset(0, barOffset.floatValue.roundToInt()) }
                .background(colors.page)
        ) {
            HomeTopBar(state, actions)
            when (state) {
                is HomeUiState.Loading -> ProgressLine(state.progress)
                is HomeUiState.Feed -> state.updating?.let { ProgressLine(it.fraction) }
                else -> Unit
            }
        }
    }
}

/** Home without the subscription feed: the app mark, a big search field and a way to Explore. */
@Composable
private fun HomeLanding(actions: HomeActions, modifier: Modifier) {
    val colors = LocalUiColors.current
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier.padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(56.dp))
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(width = 100.dp, height = 70.dp).clip(RoundedCornerShape(20.dp)).background(colors.accent)
        ) {
            Icon(UiIcons.Play, contentDescription = null, tint = colors.onAccent, modifier = Modifier.size(34.dp))
        }
        Spacer(Modifier.height(24.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(colors.card)
                    .clickable(onClickLabel = stringResource(R.string.hm_go_to_explore), role = Role.Button, onClick = actions.explore)
            ) {
                Icon(UiIcons.Compass, contentDescription = stringResource(R.string.hm_go_to_explore), tint = colors.textPrimary, modifier = Modifier.size(24.dp))
            }
            Box(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clip(CircleShape)
                    .background(colors.card)
                    .clickable(onClickLabel = stringResource(R.string.hm_search), role = Role.Button, onClick = actions.search)
                    .padding(horizontal = 20.dp)
            ) {
                Text(stringResource(R.string.hm_search_hint), color = colors.textTertiary, fontSize = 16.sp, maxLines = 1)
            }
        }
        Spacer(Modifier.height(32.dp))
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(colors.card)
                .padding(horizontal = 20.dp, vertical = 24.dp)
        ) {
            Text(
                stringResource(R.string.hm_clean_title),
                color = colors.textPrimary,
                fontSize = 20.sp,
                lineHeight = 26.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.hm_clean_message),
                color = colors.textSecondary,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            TextAction(stringResource(R.string.hm_show_subscriptions_here), { actions.setFeedOnHome(true) }, fontSize = 15)
        }
    }
}

@Composable
private fun HomeTopBar(state: HomeUiState, actions: HomeActions) {
    val colors = LocalUiColors.current
    val feedOn = state !is HomeUiState.FeedOff && state !is HomeUiState.Starting
    val menu = buildList {
        if (state is HomeUiState.Feed) add(MenuItem(stringResource(R.string.hm_refresh), actions.refresh))
        if (state !is HomeUiState.Starting) {
            add(
                if (feedOn) {
                    MenuItem(stringResource(R.string.hm_hide_subscriptions)) { actions.setFeedOnHome(false) }
                } else {
                    MenuItem(stringResource(R.string.hm_show_subscriptions)) { actions.setFeedOnHome(true) }
                }
            )
        }
        add(MenuItem(stringResource(R.string.hm_settings), actions.settings))
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().height(BAR_HEIGHT).padding(start = 16.dp, end = 4.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(22.dp).clip(RoundedCornerShape(6.dp)).background(colors.accent)
        ) {
            Icon(UiIcons.Play, contentDescription = null, tint = colors.onAccent, modifier = Modifier.size(11.dp))
        }
        Spacer(Modifier.width(6.dp))
        Text(
            stringResource(R.string.hm_app_name),
            color = colors.textPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.2).sp,
            maxLines = 1,
            modifier = Modifier.weight(1f).semantics { heading() }
        )
        IconAction(UiIcons.Search, stringResource(R.string.hm_search), colors.textPrimary, actions.search)
        OverflowMenu(menu)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FeedList(state: HomeUiState.Feed, actions: HomeActions) {
    val colors = LocalUiColors.current
    val listState = rememberLazyListState()
    val pullState = rememberPullToRefreshState()

    // The spinner belongs to a pull: it stays until the check it started is over.
    var pulled by remember { mutableStateOf(false) }
    var sawUpdate by remember { mutableStateOf(false) }
    val updating = state.updating != null
    LaunchedEffect(pulled, updating) {
        when {
            !pulled -> Unit
            updating -> sawUpdate = true
            sawUpdate -> {
                pulled = false
                sawUpdate = false
            }
            else -> {
                // Nothing needed checking, so no update ever started.
                delay(PULL_GRACE_MS)
                pulled = false
            }
        }
    }

    PullToRefreshBox(
        isRefreshing = pulled,
        onRefresh = {
            pulled = true
            sawUpdate = false
            actions.refresh()
        },
        state = pullState,
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = pullState,
                isRefreshing = pulled,
                containerColor = colors.sheet,
                color = colors.accent,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = BAR_HEIGHT)
            )
        },
        modifier = Modifier.fillMaxSize()
    ) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(top = BAR_HEIGHT, bottom = 8.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            state.notice?.let { notice ->
                item(key = "notice", contentType = "notice") {
                    NoticeBanner(notice, actions.refresh)
                }
            }
            if (state.videos.isEmpty()) {
                item(key = "empty", contentType = "empty") {
                    EmptyState(
                        icon = UiIcons.Subscriptions,
                        title = stringResource(R.string.hm_no_new_videos_title),
                        message = stringResource(R.string.hm_no_new_videos_message),
                        modifier = Modifier.fillMaxWidth().padding(top = 96.dp)
                    )
                }
            }
            items(state.videos, key = { it.url }, contentType = { "video" }) { video ->
                VideoCard(video, actions.videos)
            }
        }
    }
}

@Composable
private fun NoticeBanner(notice: Notice, retry: () -> Unit) {
    val modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 8.dp)
    when (notice) {
        is Notice.Offline -> InfoBanner(
            icon = UiIcons.Offline,
            title = stringResource(R.string.hm_offline_title),
            message = notice.savedAt?.let { savedAt ->
                val context = LocalContext.current
                val day = savedAt.atZone(ZoneId.systemDefault()).toLocalDate()
                if (day == LocalDate.now()) {
                    stringResource(R.string.hm_offline_saved_at, Formats.clockTime(context, savedAt))
                } else {
                    stringResource(R.string.hm_offline_saved_on, Formats.shortDate(context, day))
                }
            },
            actionLabel = stringResource(R.string.hm_retry),
            onAction = retry,
            modifier = modifier
        )
        Notice.UpdateFailed -> InfoBanner(
            icon = UiIcons.Error,
            title = stringResource(R.string.hm_update_failed_title),
            message = stringResource(R.string.hm_update_failed_message),
            actionLabel = stringResource(R.string.hm_retry),
            onAction = retry,
            modifier = modifier
        )
    }
}

private const val PULL_GRACE_MS = 1_500L
