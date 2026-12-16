package org.cleanpipe.subscriptions.ui

import org.cleanpipe.subscriptions.resources.Res
import org.cleanpipe.subscriptions.resources.sb_all
import org.cleanpipe.subscriptions.resources.sb_channel_new_videos
import org.cleanpipe.subscriptions.resources.sb_channels
import org.cleanpipe.subscriptions.resources.sb_empty_message
import org.cleanpipe.subscriptions.resources.sb_empty_title
import org.cleanpipe.subscriptions.resources.sb_find_channels
import org.cleanpipe.subscriptions.resources.sb_import_subscriptions
import org.cleanpipe.subscriptions.resources.sb_new_count
import org.cleanpipe.subscriptions.resources.sb_no_new_videos_message
import org.cleanpipe.subscriptions.resources.sb_no_new_videos_title
import org.cleanpipe.subscriptions.resources.sb_not_updated
import org.cleanpipe.subscriptions.resources.sb_offline_saved_at
import org.cleanpipe.subscriptions.resources.sb_offline_saved_on
import org.cleanpipe.subscriptions.resources.sb_offline_title
import org.cleanpipe.subscriptions.resources.sb_refresh
import org.cleanpipe.subscriptions.resources.sb_retry
import org.cleanpipe.subscriptions.resources.sb_search
import org.cleanpipe.subscriptions.resources.sb_title
import org.cleanpipe.subscriptions.resources.sb_update_failed_message
import org.cleanpipe.subscriptions.resources.sb_update_failed_title
import org.cleanpipe.subscriptions.resources.sb_updated
import org.cleanpipe.subscriptions.resources.sb_updating_message
import org.cleanpipe.subscriptions.resources.sb_updating_progress
import org.cleanpipe.subscriptions.resources.sb_updating_title

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import org.cleanpipe.ui.platform.rememberPlatformContext
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.ZoneId
import org.cleanpipe.subscriptions.Channel
import org.cleanpipe.ui.Formats
import org.cleanpipe.ui.components.Avatar
import org.cleanpipe.ui.components.EmptyState
import org.cleanpipe.ui.components.IconAction
import org.cleanpipe.ui.components.InfoBanner
import org.cleanpipe.ui.components.LocalScrollAwayHeader
import org.cleanpipe.ui.components.LocalTabReselectTicks
import org.cleanpipe.ui.components.MotionSpecs
import org.cleanpipe.ui.components.ScreenTopBar
import org.cleanpipe.ui.components.VideoCard
import org.cleanpipe.ui.components.VideoCardSkeleton
import org.cleanpipe.ui.components.VideoRowActions
import org.cleanpipe.ui.components.pressScale
import org.cleanpipe.ui.relativeTimeText
import org.cleanpipe.ui.theme.LocalUiColors
import org.cleanpipe.ui.theme.UiIcons
import org.cleanpipe.ui.theme.colorfulSmokeBackground

private val SUBS_BOTTOM_CLEARANCE = 84.dp

/** What the user can do on the Subscriptions tab. */
internal class SubscriptionsActions(
    val search: () -> Unit,
    val openChannels: () -> Unit,
    val openChannel: (Channel) -> Unit,
    val explore: () -> Unit,
    val import: () -> Unit,
    val refresh: () -> Unit,
    val videos: VideoRowActions
)

@Composable
internal fun SubscriptionsContent(state: SubscriptionsUiState, actions: SubscriptionsActions) {
    val colors = LocalUiColors.current
    val headerState = LocalScrollAwayHeader.current
    val reselectTicks = LocalTabReselectTicks.current
    val stripListState = rememberLazyListState()
    val feedListState = rememberLazyListState()

    val strip = when (state) {
        is SubscriptionsUiState.Loading -> state.strip
        is SubscriptionsUiState.Feed -> state.strip
        else -> null
    }
    val hasChannels = strip != null

    LaunchedEffect(reselectTicks) {
        if (reselectTicks > 0) {
            headerState.expand()
            if (feedListState.firstVisibleItemIndex > 0 || feedListState.firstVisibleItemScrollOffset > 0) {
                feedListState.animateScrollToItem(0)
            }
            if (stripListState.firstVisibleItemIndex > 0 || stripListState.firstVisibleItemScrollOffset > 0) {
                stripListState.animateScrollToItem(0)
            }
        }
    }

    Column(Modifier.fillMaxSize().colorfulSmokeBackground(colors.page, colors.isDark)) {
        ScreenTopBar(stringResource(Res.string.sb_title)) {
            IconAction(UiIcons.Search, stringResource(Res.string.sb_search), colors.textPrimary, actions.search)
            if (hasChannels) {
                IconAction(UiIcons.People, stringResource(Res.string.sb_channels), colors.textPrimary, actions.openChannels)
            }
        }
        // Keep the channel strip hoisted above AnimatedContent so Loading -> Feed never
        // flashes the avatars or resets horizontal scroll position.
        if (strip != null) {
            ChannelStrip(strip, stripListState, actions)
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(colors.divider.copy(alpha = 0.55f))
            )
        }
        AnimatedContent(
            targetState = state,
            contentKey = { it::class },
            transitionSpec = {
                val fromStarting = initialState is SubscriptionsUiState.Starting
                if (fromStarting) {
                    fadeIn(MotionSpecs.stateFade(120)) togetherWith fadeOut(MotionSpecs.stateFade(80))
                } else {
                    fadeIn(MotionSpecs.stateFade(200)) togetherWith fadeOut(MotionSpecs.stateFade(130))
                }
            },
            label = "subscriptionsState",
            modifier = Modifier.fillMaxWidth().weight(1f)
        ) { current ->
            when (current) {
                SubscriptionsUiState.Starting -> Box(Modifier.fillMaxSize())
                SubscriptionsUiState.NoChannels -> EmptyState(
                    icon = UiIcons.AddChannel,
                    title = stringResource(Res.string.sb_empty_title),
                    message = stringResource(Res.string.sb_empty_message),
                    primaryLabel = stringResource(Res.string.sb_find_channels),
                    onPrimary = actions.explore,
                    secondaryLabel = stringResource(Res.string.sb_import_subscriptions),
                    onSecondary = actions.import,
                    modifier = Modifier.fillMaxSize().padding(bottom = SUBS_BOTTOM_CLEARANCE)
                )
                is SubscriptionsUiState.Loading -> Column(Modifier.fillMaxSize().padding(top = 10.dp)) {
                    UpdatingCard(current.updating)
                    Spacer(Modifier.height(10.dp))
                    repeat(2) { VideoCardSkeleton() }
                }
                is SubscriptionsUiState.Feed -> FeedBody(current, actions, feedListState, Modifier.fillMaxSize())
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FeedBody(
    state: SubscriptionsUiState.Feed,
    actions: SubscriptionsActions,
    listState: LazyListState,
    modifier: Modifier
) {
    val colors = LocalUiColors.current
    val pullState = rememberPullToRefreshState()
    val feedAlpha by animateFloatAsState(
        targetValue = if (state.updating != null) UPDATING_ALPHA else 1f,
        animationSpec = MotionSpecs.stateFade(220),
        label = "subsFeedAlpha"
    )
    Column(modifier) {
        Box(
            Modifier
                .fillMaxWidth()
                .animateContentSize(MotionSpecs.smoothSpring())
        ) {
            AnimatedContent(
                targetState = state.updating != null,
                transitionSpec = {
                    fadeIn(MotionSpecs.stateFade(180)) togetherWith fadeOut(MotionSpecs.stateFade(120))
                },
                label = "subsStatusHeader"
            ) { isUpdating ->
                if (isUpdating) {
                    Box(Modifier.padding(top = 10.dp, bottom = 10.dp)) {
                        UpdatingCard(state.updating)
                    }
                } else {
                    StatusRow(state, actions.refresh)
                }
            }
        }
        PullToRefreshBox(
            // The progress card above already shows the check; the pull only starts it.
            isRefreshing = false,
            onRefresh = actions.refresh,
            state = pullState,
            indicator = {
                PullToRefreshDefaults.Indicator(
                    state = pullState,
                    isRefreshing = false,
                    containerColor = colors.sheet,
                    color = colors.accent,
                    modifier = Modifier.align(Alignment.TopCenter)
                )
            },
            modifier = Modifier.fillMaxSize()
        ) {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(top = 4.dp, bottom = SUBS_BOTTOM_CLEARANCE),
                // The old videos stay while the new ones arrive, smoothly dimmed on GPU.
                modifier = Modifier.fillMaxSize().graphicsLayer { alpha = feedAlpha }
            ) {
                state.notice?.let { notice ->
                    item(key = "notice", contentType = "notice") { NoticeBanner(notice, actions.refresh) }
                }
                if (state.videos.isEmpty()) {
                    item(key = "empty", contentType = "empty") {
                        EmptyState(
                            icon = UiIcons.Subscriptions,
                            title = stringResource(Res.string.sb_no_new_videos_title),
                            message = stringResource(Res.string.sb_no_new_videos_message),
                            modifier = Modifier.fillMaxWidth().padding(top = 72.dp)
                        )
                    }
                }
                items(state.videos, key = { it.url }, contentType = { "video" }) { video ->
                    VideoCard(video, actions.videos)
                }
            }
        }
    }
}

private const val UPDATING_ALPHA = 0.6f

/** The channels as round profile pictures; an accent ring marks the ones with new videos. */
@Composable
private fun ChannelStrip(
    strip: List<StripChannel>,
    listState: LazyListState,
    actions: SubscriptionsActions
) {
    LazyRow(
        state = listState,
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        item(key = "all", contentType = "all") { AllChannelsTile(actions.openChannels) }
        items(strip, key = { it.channel.id }, contentType = { "channel" }) { item ->
            ChannelTile(item, onClick = { actions.openChannel(item.channel) })
        }
    }
}

private val TILE_WIDTH = 70.dp

@Composable
private fun AllChannelsTile(onClick: () -> Unit) {
    val colors = LocalUiColors.current
    val interactionSource = remember { MutableInteractionSource() }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(TILE_WIDTH)
            .pressScale(interactionSource, pressedScale = 0.93f)
            .clip(RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick
            )
            .padding(vertical = 4.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(58.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(48.dp)
                    .shadow(4.dp, CircleShape, clip = false)
                    .clip(CircleShape)
                    .background(colors.chip)
            ) {
                Icon(UiIcons.People, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(22.dp))
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            stringResource(Res.string.sb_all),
            color = colors.textPrimary,
            fontSize = 11.5.sp,
            lineHeight = 15.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
private fun ChannelTile(item: StripChannel, onClick: () -> Unit) {
    val colors = LocalUiColors.current
    val name = item.channel.name
    val description = if (item.hasNew) stringResource(Res.string.sb_channel_new_videos, name) else name
    val interactionSource = remember { MutableInteractionSource() }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(TILE_WIDTH)
            .pressScale(interactionSource, pressedScale = 0.93f)
            .clip(RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick
            )
            .semantics { contentDescription = description }
            .padding(vertical = 4.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(58.dp)
        ) {
            Box(
                modifier = Modifier
                    .shadow(if (item.hasNew) 6.dp else 3.dp, CircleShape, clip = false)
                    .clip(CircleShape)
            ) {
                Avatar(item.channel.avatarUrl, name, 48.dp)
            }
            if (item.hasNew) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                        .size(11.dp)
                        .shadow(2.dp, CircleShape, clip = false)
                        .clip(CircleShape)
                        .background(colors.accent)
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            name,
            color = if (item.hasNew) colors.textPrimary else colors.textSecondary,
            fontSize = 11.5.sp,
            lineHeight = 15.sp,
            fontWeight = if (item.hasNew) FontWeight.SemiBold else FontWeight.Normal,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(64.dp)
        )
    }
}

/** "Updated 5 minutes ago · 14 new" and the refresh button. */
@Composable
private fun StatusRow(state: SubscriptionsUiState.Feed, refresh: () -> Unit) {
    val colors = LocalUiColors.current
    val updated = state.lastUpdated?.let { stringResource(Res.string.sb_updated, relativeTimeText(it)) }
        ?: stringResource(Res.string.sb_not_updated)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().height(44.dp).padding(start = 16.dp, end = 4.dp)
    ) {
        Text(
            updated,
            color = colors.textSecondary,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        if (state.newCount > 0) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(colors.accent.copy(alpha = if (colors.isDark) 0.18f else 0.12f))
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(
                    stringResource(Res.string.sb_new_count, state.newCount),
                    color = colors.accent,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
        Spacer(Modifier.weight(1f))
        IconAction(UiIcons.Refresh, stringResource(Res.string.sb_refresh), colors.textSecondary, refresh, size = 44.dp, iconSize = 20.dp)
    }
}

/** How many channels have been checked so far ([updating] is null while that isn't known). */
@Composable
private fun UpdatingCard(updating: Updating?) {
    val colors = LocalUiColors.current
    Column(
        Modifier
            .padding(horizontal = 12.dp)
            .fillMaxWidth()
            .shadow(6.dp, RoundedCornerShape(16.dp), clip = false)
            .clip(RoundedCornerShape(16.dp))
            .background(colors.card)
            .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(Res.string.sb_updating_title),
                color = colors.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            if (updating != null && updating.total > 0) {
                Text(
                    stringResource(Res.string.sb_updating_progress, updating.done.coerceAtMost(updating.total), updating.total),
                    color = colors.textSecondary,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        val barModifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp))
        val fraction = updating?.fraction
        if (fraction == null) {
            LinearProgressIndicator(color = colors.accent, trackColor = colors.chip, strokeCap = StrokeCap.Round, gapSize = 0.dp, modifier = barModifier)
        } else {
            val animatedFraction by animateFloatAsState(
                targetValue = fraction,
                animationSpec = MotionSpecs.stateFade(220),
                label = "subsUpdateProgress"
            )
            LinearProgressIndicator(
                progress = { animatedFraction },
                color = colors.accent,
                trackColor = colors.chip,
                strokeCap = StrokeCap.Round,
                gapSize = 0.dp,
                drawStopIndicator = {},
                modifier = barModifier
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(stringResource(Res.string.sb_updating_message), color = colors.textSecondary, fontSize = 12.5.sp, lineHeight = 17.sp)
    }
}

@Composable
private fun NoticeBanner(notice: Notice, retry: () -> Unit) {
    val modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 8.dp)
    when (notice) {
        is Notice.Offline -> InfoBanner(
            icon = UiIcons.Offline,
            title = stringResource(Res.string.sb_offline_title),
            message = notice.savedAt?.let { savedAt ->
                val context = rememberPlatformContext()
                val day = savedAt.atZone(ZoneId.systemDefault()).toLocalDate()
                if (day == LocalDate.now()) {
                    stringResource(Res.string.sb_offline_saved_at, Formats.clockTime(context, savedAt))
                } else {
                    stringResource(Res.string.sb_offline_saved_on, Formats.shortDate(context, day))
                }
            },
            actionLabel = stringResource(Res.string.sb_retry),
            onAction = retry,
            modifier = modifier
        )
        Notice.UpdateFailed -> InfoBanner(
            icon = UiIcons.Error,
            title = stringResource(Res.string.sb_update_failed_title),
            message = stringResource(Res.string.sb_update_failed_message),
            actionLabel = stringResource(Res.string.sb_retry),
            onAction = retry,
            modifier = modifier
        )
    }
}
