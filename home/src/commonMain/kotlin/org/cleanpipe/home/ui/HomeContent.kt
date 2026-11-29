package org.cleanpipe.home.ui

import org.cleanpipe.home.resources.Res
import org.cleanpipe.home.resources.hm_app_name
import org.cleanpipe.home.resources.hm_country_filtered_message
import org.cleanpipe.home.resources.hm_country_filtered_title
import org.cleanpipe.home.resources.hm_country_relax
import org.cleanpipe.home.resources.hm_feed_empty_message
import org.cleanpipe.home.resources.hm_feed_empty_title
import org.cleanpipe.home.resources.hm_feed_failed_message
import org.cleanpipe.home.resources.hm_feed_failed_title
import org.cleanpipe.home.resources.hm_feed_refresh_failed_message
import org.cleanpipe.home.resources.hm_feed_refresh_failed_title
import org.cleanpipe.home.resources.hm_go_to_explore
import org.cleanpipe.home.resources.hm_homeplays_choose
import org.cleanpipe.home.resources.hm_homeplays_edit
import org.cleanpipe.home.resources.hm_homeplays_message
import org.cleanpipe.home.resources.hm_homeplays_off_message
import org.cleanpipe.home.resources.hm_homeplays_off_title
import org.cleanpipe.home.resources.hm_homeplays_setup_message
import org.cleanpipe.home.resources.hm_homeplays_setup_title
import org.cleanpipe.home.resources.hm_homeplays_turn_off
import org.cleanpipe.home.resources.hm_homeplays_turn_on
import org.cleanpipe.home.resources.hm_homeplays_use_saved
import org.cleanpipe.home.resources.hm_legacy_dismiss
import org.cleanpipe.home.resources.hm_legacy_message
import org.cleanpipe.home.resources.hm_legacy_open
import org.cleanpipe.home.resources.hm_legacy_title
import org.cleanpipe.home.resources.hm_offline_saved_at
import org.cleanpipe.home.resources.hm_offline_saved_on
import org.cleanpipe.home.resources.hm_offline_title
import org.cleanpipe.home.resources.hm_refresh
import org.cleanpipe.home.resources.hm_retry
import org.cleanpipe.home.resources.hm_search
import org.cleanpipe.home.resources.hm_search_hint
import org.cleanpipe.home.resources.hm_settings
import org.cleanpipe.ui.resources.Res as UiRes
import org.cleanpipe.ui.resources.ic_cleanpipe_logo

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import org.cleanpipe.ui.platform.rememberPlatformContext
import androidx.compose.ui.platform.LocalDensity
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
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
import org.cleanpipe.ui.CountryLocationState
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
    val relaxCountryFilter: () -> Unit,
    val settings: () -> Unit,
    val explore: () -> Unit,
    val turnOn: () -> Unit,
    val startSetup: () -> Unit,
    val editInterests: () -> Unit,
    val useSavedInterests: () -> Unit,
    val turnOff: () -> Unit,
    val resetInterests: () -> Unit,
    val dismissLegacyNotice: () -> Unit,
    val openSubscriptions: () -> Unit,
    val refresh: () -> Unit,
    val loadMore: () -> Unit,
    val videos: VideoRowActions,
    val survey: SurveyActions
)

/** What the user can do while the survey is open. */
internal class SurveyActions(
    val selectBroad: (String) -> Unit,
    val search: (String) -> Unit,
    val moreInterests: () -> Unit,
    val toggleArea: (String) -> Unit,
    val allAreas: () -> Unit,
    val toggleTopic: (areaId: String, topicId: String) -> Unit,
    val allTopics: (String) -> Unit,
    val phrase: (String) -> Unit,
    val next: () -> Unit,
    val back: () -> Unit,
    val removePath: (Int) -> Unit,
    val addAnother: () -> Unit,
    val confirm: () -> Unit,
    val cancel: () -> Unit
)

@Composable
internal fun HomeContent(
    state: HomeUiState,
    survey: SurveyState?,
    country: CountryLocationState,
    actions: HomeActions
) {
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
    val hasList = state is HomeUiState.Feed && survey == null
    LaunchedEffect(hasList) { if (!hasList) barOffset.floatValue = 0f }

    Box(
        Modifier
            .fillMaxSize()
            .background(colors.page)
            .then(if (hasList) Modifier.nestedScroll(tuckBar) else Modifier)
    ) {
        val belowBar = Modifier.fillMaxSize().padding(top = BAR_HEIGHT)
        when {
            survey != null -> HomeplaysSurveyContent(survey, actions, belowBar)
            state is HomeUiState.Starting -> Unit
            state is HomeUiState.Off -> HomeLanding(state, actions, belowBar)
            state is HomeUiState.Loading -> Column(belowBar.padding(top = 8.dp)) {
                repeat(3) { VideoCardSkeleton() }
            }
            state is HomeUiState.Feed -> FeedList(state, country, actions)
            state is HomeUiState.Empty -> EmptyState(
                icon = UiIcons.Compass,
                title = stringResource(Res.string.hm_feed_empty_title),
                message = if (state.filteredOutCount > 0) {
                    pluralStringResource(
                        Res.plurals.hm_country_filtered_message,
                        state.filteredOutCount,
                        state.filteredOutCount
                    )
                } else {
                    stringResource(Res.string.hm_feed_empty_message)
                },
                primaryLabel = if (state.filteredOutCount > 0) {
                    stringResource(Res.string.hm_country_relax)
                } else {
                    stringResource(Res.string.hm_homeplays_edit)
                },
                onPrimary = if (state.filteredOutCount > 0) actions.relaxCountryFilter else actions.editInterests,
                secondaryLabel = stringResource(Res.string.hm_refresh),
                onSecondary = actions.refresh,
                modifier = belowBar
            )
            state is HomeUiState.Failed -> EmptyState(
                icon = UiIcons.Error,
                title = stringResource(Res.string.hm_feed_failed_title),
                message = stringResource(Res.string.hm_feed_failed_message),
                primaryLabel = stringResource(Res.string.hm_retry),
                onPrimary = actions.refresh,
                secondaryLabel = stringResource(Res.string.hm_homeplays_edit),
                onSecondary = actions.editInterests,
                modifier = belowBar
            )
        }

        Column(
            Modifier
                .offset { IntOffset(0, barOffset.floatValue.roundToInt()) }
                .background(colors.page)
        ) {
            HomeTopBar(state, actions, surveying = survey != null)
            when (state) {
                is HomeUiState.Loading -> ProgressLine(state.progress)
                is HomeUiState.Feed -> if (state.refreshing) ProgressLine(null)
                else -> Unit
            }
        }
    }
}

/** Homeplays off: a search field and a compact card to turn the feed on. */
@Composable
private fun HomeLanding(state: HomeUiState.Off, actions: HomeActions, modifier: Modifier) {
    val colors = LocalUiColors.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 24.dp)
    ) {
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
                    .clickable(onClickLabel = stringResource(Res.string.hm_go_to_explore), role = Role.Button, onClick = actions.explore)
            ) {
                Icon(UiIcons.Compass, contentDescription = stringResource(Res.string.hm_go_to_explore), tint = colors.textPrimary, modifier = Modifier.size(24.dp))
            }
            Box(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clip(CircleShape)
                    .background(colors.card)
                    .clickable(onClickLabel = stringResource(Res.string.hm_search), role = Role.Button, onClick = actions.search)
                    .padding(horizontal = 20.dp)
            ) {
                Text(stringResource(Res.string.hm_search_hint), color = colors.textTertiary, fontSize = 16.sp, maxLines = 1)
            }
        }
        Spacer(Modifier.height(20.dp))
        if (state.legacy) {
            LegacyNotice(actions)
            Spacer(Modifier.height(12.dp))
        }
        HomeplaysCard(state, actions)
    }
}

@Composable
private fun LegacyNotice(actions: HomeActions) {
    val colors = LocalUiColors.current
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(colors.card)
            .padding(start = 20.dp, end = 8.dp, top = 18.dp, bottom = 6.dp)
    ) {
        Text(
            stringResource(Res.string.hm_legacy_title),
            color = colors.textPrimary,
            fontSize = 15.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(4.dp))
        Text(
            stringResource(Res.string.hm_legacy_message),
            color = colors.textSecondary,
            fontSize = 13.5.sp,
            lineHeight = 19.sp,
            modifier = Modifier.padding(end = 12.dp)
        )
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextAction(stringResource(Res.string.hm_legacy_open), actions.openSubscriptions)
            TextAction(stringResource(Res.string.hm_legacy_dismiss), actions.dismissLegacyNotice)
        }
    }
}

@Composable
private fun HomeplaysCard(state: HomeUiState.Off, actions: HomeActions) {
    val colors = LocalUiColors.current
    val configured = state.hasSavedInterests
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth(0.74f)
            .widthIn(max = 260.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(colors.card)
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        val title = when {
            configured && !state.enabled -> stringResource(Res.string.hm_homeplays_off_title)
            state.enabled -> stringResource(Res.string.hm_homeplays_setup_title)
            else -> null
        }
        if (title != null) {
            Text(
                title,
                color = colors.textPrimary,
                fontSize = 15.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
        }
        Text(
            when {
                configured && !state.enabled -> stringResource(Res.string.hm_homeplays_off_message)
                state.enabled -> stringResource(Res.string.hm_homeplays_setup_message)
                else -> stringResource(Res.string.hm_homeplays_message)
            },
            color = colors.textSecondary,
            fontSize = 12.5.sp,
            lineHeight = 17.sp,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(12.dp))
        HomeplaysButton(
            label = when {
                configured && !state.enabled -> stringResource(Res.string.hm_homeplays_use_saved)
                state.enabled -> stringResource(Res.string.hm_homeplays_choose)
                else -> stringResource(Res.string.hm_homeplays_turn_on)
            },
            onClick = when {
                configured && !state.enabled -> actions.useSavedInterests
                state.enabled -> actions.startSetup
                else -> actions.turnOn
            }
        )
        if (configured) {
            Spacer(Modifier.height(2.dp))
            TextAction(stringResource(Res.string.hm_homeplays_edit), actions.editInterests, fontSize = 13)
        } else if (!state.enabled) {
            Spacer(Modifier.height(2.dp))
            TextAction(stringResource(Res.string.hm_homeplays_choose), actions.startSetup, fontSize = 13)
        }
    }
}

@Composable
private fun HomeplaysButton(label: String, onClick: () -> Unit) {
    val colors = LocalUiColors.current
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .height(38.dp)
            .clip(CircleShape)
            .background(colors.accent)
            .clickable(role = Role.Button, onClick = onClick)
    ) {
        Text(label, color = colors.onAccent, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun HomeTopBar(
    state: HomeUiState,
    actions: HomeActions,
    surveying: Boolean
) {
    val colors = LocalUiColors.current
    val menu = buildList {
        if (!surveying) {
            when (state) {
                is HomeUiState.Feed, is HomeUiState.Empty, HomeUiState.Failed -> {
                    add(MenuItem(stringResource(Res.string.hm_homeplays_edit), actions.editInterests))
                    add(MenuItem(stringResource(Res.string.hm_refresh), actions.refresh))
                    add(MenuItem(stringResource(Res.string.hm_homeplays_turn_off), actions.turnOff))
                }
                is HomeUiState.Loading -> {
                    add(MenuItem(stringResource(Res.string.hm_homeplays_edit), actions.editInterests))
                    add(MenuItem(stringResource(Res.string.hm_homeplays_turn_off), actions.turnOff))
                }
                is HomeUiState.Off -> {
                    if (state.hasSavedInterests) add(MenuItem(stringResource(Res.string.hm_homeplays_edit), actions.editInterests))
                    if (state.enabled) add(MenuItem(stringResource(Res.string.hm_homeplays_turn_off), actions.turnOff))
                }
                HomeUiState.Starting -> Unit
            }
            add(MenuItem(stringResource(Res.string.hm_settings), actions.settings))
        }
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().height(BAR_HEIGHT).padding(start = 16.dp, end = 4.dp)
    ) {
        Image(
            painterResource(UiRes.drawable.ic_cleanpipe_logo),
            contentDescription = null,
            modifier = Modifier.size(24.dp)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            stringResource(Res.string.hm_app_name),
            color = colors.textPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.2).sp,
            maxLines = 1,
            modifier = Modifier.weight(1f).semantics { heading() }
        )
        if (!surveying) {
            IconAction(UiIcons.Search, stringResource(Res.string.hm_search), colors.textPrimary, actions.search)
            OverflowMenu(menu)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FeedList(state: HomeUiState.Feed, country: CountryLocationState, actions: HomeActions) {
    val colors = LocalUiColors.current
    val pullState = rememberPullToRefreshState()
    PullToRefreshBox(
        isRefreshing = state.refreshing,
        onRefresh = actions.refresh,
        state = pullState,
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = pullState,
                isRefreshing = state.refreshing,
                containerColor = colors.sheet,
                color = colors.accent,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = BAR_HEIGHT)
            )
        },
        modifier = Modifier.fillMaxSize()
    ) {
        LazyColumn(
            contentPadding = PaddingValues(top = BAR_HEIGHT, bottom = 8.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            state.notice?.let { notice ->
                item(key = "notice", contentType = "notice") {
                    NoticeBanner(notice, actions.refresh)
                }
            }
            if (state.filteredOutCount > 0) {
                item(key = "country-filter", contentType = "notice") {
                    InfoBanner(
                        icon = UiIcons.Globe,
                        title = stringResource(Res.string.hm_country_filtered_title, country.displayName),
                        message = pluralStringResource(
                            Res.plurals.hm_country_filtered_message,
                            state.filteredOutCount,
                            state.filteredOutCount
                        ),
                        actionLabel = stringResource(Res.string.hm_country_relax),
                        onAction = actions.relaxCountryFilter,
                        modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 8.dp)
                    )
                }
            }
            items(state.videos, key = { it.url }, contentType = { "video" }) { video ->
                VideoCard(video, actions.videos)
            }
            if (state.more != More.NONE) {
                item(key = "more", contentType = "more") {
                    MoreFooter(state.more, actions.loadMore)
                }
            }
        }
    }
}

/** The end of the feed: asks for the next page when shown, or offers to try again. */
@Composable
private fun MoreFooter(more: More, loadMore: () -> Unit) {
    val colors = LocalUiColors.current
    LaunchedEffect(more) {
        if (more == More.AVAILABLE) loadMore()
    }
    Box(Modifier.fillMaxWidth().height(56.dp), contentAlignment = Alignment.Center) {
        if (more == More.FAILED) {
            TextButton(onClick = loadMore) {
                Text(stringResource(Res.string.hm_retry), color = colors.accent)
            }
        } else {
            CircularProgressIndicator(color = colors.accent, strokeWidth = 2.5.dp, modifier = Modifier.size(28.dp))
        }
    }
}

@Composable
private fun NoticeBanner(notice: Notice, retry: () -> Unit) {
    val modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 8.dp)
    when (notice) {
        is Notice.Offline -> InfoBanner(
            icon = UiIcons.Offline,
            title = stringResource(Res.string.hm_offline_title),
            message = notice.savedAt?.let { savedAt ->
                val context = rememberPlatformContext()
                val day = savedAt.atZone(ZoneId.systemDefault()).toLocalDate()
                if (day == LocalDate.now()) {
                    stringResource(Res.string.hm_offline_saved_at, Formats.clockTime(context, savedAt))
                } else {
                    stringResource(Res.string.hm_offline_saved_on, Formats.shortDate(context, day))
                }
            },
            actionLabel = stringResource(Res.string.hm_retry),
            onAction = retry,
            modifier = modifier
        )
        Notice.RefreshFailed -> InfoBanner(
            icon = UiIcons.Error,
            title = stringResource(Res.string.hm_feed_refresh_failed_title),
            message = stringResource(Res.string.hm_feed_refresh_failed_message),
            actionLabel = stringResource(Res.string.hm_retry),
            onAction = retry,
            modifier = modifier
        )
    }
}
