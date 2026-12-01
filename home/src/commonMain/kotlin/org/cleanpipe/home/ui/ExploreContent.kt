package org.cleanpipe.home.ui

import org.cleanpipe.home.resources.Res
import org.cleanpipe.home.resources.ex_empty_channels_message
import org.cleanpipe.home.resources.ex_empty_message
import org.cleanpipe.home.resources.ex_empty_title
import org.cleanpipe.home.resources.ex_failed_message
import org.cleanpipe.home.resources.ex_failed_title
import org.cleanpipe.home.resources.ex_retry
import org.cleanpipe.home.resources.ex_search
import org.cleanpipe.home.resources.ex_subscribers
import org.cleanpipe.home.resources.ex_tab_channels
import org.cleanpipe.home.resources.ex_tab_documentaries
import org.cleanpipe.home.resources.ex_tab_lofi
import org.cleanpipe.home.resources.ex_tab_news
import org.cleanpipe.home.resources.ex_tab_podcasts
import org.cleanpipe.home.resources.ex_tab_travel
import org.cleanpipe.home.resources.ex_title
import org.cleanpipe.home.resources.hm_country_filtered_channels_message
import org.cleanpipe.home.resources.hm_country_filtered_message
import org.cleanpipe.home.resources.hm_country_filtered_title
import org.cleanpipe.home.resources.hm_country_relax

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.cleanpipe.home.ExploreCatalog
import org.cleanpipe.home.ExploreChannel
import org.cleanpipe.home.ExploreKiosk
import org.cleanpipe.ui.Formats
import org.cleanpipe.ui.components.Avatar
import org.cleanpipe.ui.components.CountryPillButton
import org.cleanpipe.ui.components.SectionHeader
import org.cleanpipe.ui.components.EmptyState
import org.cleanpipe.ui.components.IconAction
import org.cleanpipe.ui.components.InfoBanner
import org.cleanpipe.ui.components.ScreenTopBar
import org.cleanpipe.ui.components.VideoCard
import org.cleanpipe.ui.components.VideoCardSkeleton
import org.cleanpipe.ui.components.VideoRowActions
import org.cleanpipe.ui.theme.LocalUiColors
import org.cleanpipe.ui.theme.UiIcons
import org.cleanpipe.ui.theme.colorfulSmokeBackground

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ExploreContent(
    state: ExploreState,
    search: () -> Unit,
    openCountry: () -> Unit,
    relaxCountryFilter: () -> Unit,
    select: (String) -> Unit,
    retry: () -> Unit,
    refresh: () -> Unit,
    loadMore: () -> Unit,
    openChannel: (ExploreChannel) -> Unit,
    videos: VideoRowActions
) {
    val colors = LocalUiColors.current
    Column(Modifier.fillMaxSize().colorfulSmokeBackground(colors.page, colors.isDark)) {
        ScreenTopBar(stringResource(Res.string.ex_title)) {
            if (state.country.enabled) {
                CountryPillButton(
                    state = state.country,
                    onClick = openCountry,
                    compactLabel = true,
                    modifier = Modifier.padding(end = 4.dp)
                )
            }
            IconAction(UiIcons.Search, stringResource(Res.string.ex_search), colors.textPrimary, search)
        }
        if (state.kiosks.size > 1) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(state.kiosks, key = { it.id }) { kiosk ->
                    val isSelected = kiosk.id == state.selected
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .height(36.dp)
                            .clip(CircleShape)
                            .background(if (isSelected) colors.textPrimary else colors.chip)
                            .clickable(role = Role.Tab) { select(kiosk.id) }
                            .semantics { selected = isSelected }
                            .padding(horizontal = 16.dp)
                    ) {
                        Text(
                            kioskLabel(kiosk),
                            color = if (isSelected) colors.page else colors.chipText,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
        when (val list = state.list) {
            ExploreList.Loading -> Column(Modifier.padding(top = 8.dp)) { repeat(3) { VideoCardSkeleton() } }
            ExploreList.Failed -> EmptyState(
                icon = UiIcons.Error,
                title = stringResource(Res.string.ex_failed_title),
                message = stringResource(Res.string.ex_failed_message),
                primaryLabel = stringResource(Res.string.ex_retry),
                onPrimary = retry,
                modifier = Modifier.fillMaxSize()
            )
            is ExploreList.Channels -> if (list.groups.isEmpty()) {
                EmptyState(
                    icon = UiIcons.Compass,
                    title = stringResource(Res.string.ex_empty_title),
                    message = if (list.filteredOutCount > 0) {
                        pluralStringResource(
                            Res.plurals.hm_country_filtered_channels_message,
                            list.filteredOutCount,
                            list.filteredOutCount
                        )
                    } else {
                        stringResource(Res.string.ex_empty_channels_message)
                    },
                    primaryLabel = if (list.filteredOutCount > 0) stringResource(Res.string.hm_country_relax) else null,
                    onPrimary = relaxCountryFilter,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                val pullState = rememberPullToRefreshState()
                PullToRefreshBox(
                    isRefreshing = list.refreshing,
                    onRefresh = refresh,
                    state = pullState,
                    indicator = {
                        PullToRefreshDefaults.Indicator(
                            state = pullState,
                            isRefreshing = list.refreshing,
                            containerColor = colors.sheet,
                            color = colors.accent,
                            modifier = Modifier.align(Alignment.TopCenter)
                        )
                    },
                    modifier = Modifier.fillMaxSize()
                ) {
                    LazyColumn(contentPadding = PaddingValues(bottom = 8.dp), modifier = Modifier.fillMaxSize()) {
                        if (list.filteredOutCount > 0) {
                            item(key = "country-filter", contentType = "banner") {
                                InfoBanner(
                                    icon = UiIcons.Globe,
                                    title = stringResource(Res.string.hm_country_filtered_title, state.country.displayName),
                                    message = pluralStringResource(
                                        Res.plurals.hm_country_filtered_channels_message,
                                        list.filteredOutCount,
                                        list.filteredOutCount
                                    ),
                                    actionLabel = stringResource(Res.string.hm_country_relax),
                                    onAction = relaxCountryFilter,
                                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 4.dp)
                                )
                            }
                        }
                        list.groups.forEach { group ->
                            item(key = "group-" + group.title, contentType = "group") { SectionHeader(group.title) }
                            items(group.channels, key = { group.title + "/" + it.url }, contentType = { "channel" }) { channel ->
                                ChannelRow(channel) { openChannel(channel) }
                            }
                        }
                    }
                }
            }
            is ExploreList.Loaded -> if (list.videos.isEmpty()) {
                EmptyState(
                    icon = UiIcons.Compass,
                    title = stringResource(Res.string.ex_empty_title),
                    message = if (list.filteredOutCount > 0) {
                        pluralStringResource(
                            Res.plurals.hm_country_filtered_message,
                            list.filteredOutCount,
                            list.filteredOutCount
                        )
                    } else {
                        stringResource(Res.string.ex_empty_message)
                    },
                    primaryLabel = if (list.filteredOutCount > 0) stringResource(Res.string.hm_country_relax) else null,
                    onPrimary = relaxCountryFilter,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                val pullState = rememberPullToRefreshState()
                PullToRefreshBox(
                    isRefreshing = list.refreshing,
                    onRefresh = refresh,
                    state = pullState,
                    indicator = {
                        PullToRefreshDefaults.Indicator(
                            state = pullState,
                            isRefreshing = list.refreshing,
                            containerColor = colors.sheet,
                            color = colors.accent,
                            modifier = Modifier.align(Alignment.TopCenter)
                        )
                    },
                    modifier = Modifier.fillMaxSize()
                ) {
                    LazyColumn(contentPadding = PaddingValues(top = 8.dp, bottom = 8.dp), modifier = Modifier.fillMaxSize()) {
                        if (list.filteredOutCount > 0) {
                            item(key = "country-filter", contentType = "banner") {
                                InfoBanner(
                                    icon = UiIcons.Globe,
                                    title = stringResource(Res.string.hm_country_filtered_title, state.country.displayName),
                                    message = pluralStringResource(
                                        Res.plurals.hm_country_filtered_message,
                                        list.filteredOutCount,
                                        list.filteredOutCount
                                    ),
                                    actionLabel = stringResource(Res.string.hm_country_relax),
                                    onAction = relaxCountryFilter,
                                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp)
                                )
                            }
                        }
                        items(list.videos, key = { it.url }, contentType = { "video" }) { video ->
                            VideoCard(video, videos)
                        }
                        if (list.more != More.NONE) {
                            item(key = "more", contentType = "more") {
                                MoreFooter(list.more, loadMore)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun kioskLabel(kiosk: ExploreKiosk): String = when (kiosk.id) {
    ExploreCatalog.PODCASTS_ID -> stringResource(Res.string.ex_tab_podcasts)
    ExploreCatalog.NEWS_ID -> stringResource(Res.string.ex_tab_news)
    ExploreCatalog.TRAVEL_ID -> stringResource(Res.string.ex_tab_travel)
    ExploreCatalog.LOFI_ID -> stringResource(Res.string.ex_tab_lofi)
    ExploreCatalog.DOCUMENTARIES_ID -> stringResource(Res.string.ex_tab_documentaries)
    ExploreCatalog.CHANNELS_ID -> stringResource(Res.string.ex_tab_channels)
    else -> kiosk.label
}

/**
 * The end of a list which has more: it asks for the next page when it is shown, and offers to try
 * again when getting it failed.
 */
@Composable
private fun MoreFooter(more: More, loadMore: () -> Unit) {
    val colors = LocalUiColors.current
    // Keyed on the state, so that each page which is available asks for the next one
    LaunchedEffect(more) {
        if (more == More.AVAILABLE) loadMore()
    }
    Box(Modifier.fillMaxWidth().height(56.dp), contentAlignment = Alignment.Center) {
        if (more == More.FAILED) {
            TextButton(onClick = loadMore) {
                Text(stringResource(Res.string.ex_retry), color = colors.accent)
            }
        } else {
            CircularProgressIndicator(color = colors.accent, strokeWidth = 2.5.dp, modifier = Modifier.size(28.dp))
        }
    }
}

/** A channel of the list: its avatar, its name with the check of the verified ones, and its subscribers. */
@Composable
private fun ChannelRow(channel: ExploreChannel, onClick: () -> Unit) {
    val colors = LocalUiColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Avatar(channel.avatarUrl, channel.name, 48.dp)
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    channel.name,
                    color = colors.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (channel.isVerified) {
                    Icon(UiIcons.Check, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(14.dp))
                }
            }
            if (channel.subscriberCount >= 0) {
                Text(
                    pluralStringResource(
                        Res.plurals.ex_subscribers,
                        channel.subscriberCount.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
                        Formats.compactCount(channel.subscriberCount)
                    ),
                    color = colors.textSecondary,
                    fontSize = 13.sp,
                    maxLines = 1
                )
            }
        }
    }
}
