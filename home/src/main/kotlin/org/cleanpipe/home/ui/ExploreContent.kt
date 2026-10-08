package org.cleanpipe.home.ui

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
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.cleanpipe.home.ExploreChannel
import org.cleanpipe.home.R
import org.cleanpipe.ui.Formats
import org.cleanpipe.ui.components.Avatar
import org.cleanpipe.ui.components.SectionHeader
import org.cleanpipe.ui.components.EmptyState
import org.cleanpipe.ui.components.IconAction
import org.cleanpipe.ui.components.ScreenTopBar
import org.cleanpipe.ui.components.VideoCard
import org.cleanpipe.ui.components.VideoCardSkeleton
import org.cleanpipe.ui.components.VideoRowActions
import org.cleanpipe.ui.theme.LocalUiColors
import org.cleanpipe.ui.theme.UiIcons

@Composable
internal fun ExploreContent(
    state: ExploreState,
    search: () -> Unit,
    select: (String) -> Unit,
    retry: () -> Unit,
    loadMore: () -> Unit,
    openChannel: (ExploreChannel) -> Unit,
    videos: VideoRowActions
) {
    val colors = LocalUiColors.current
    Column(Modifier.fillMaxSize().background(colors.page)) {
        ScreenTopBar(stringResource(R.string.ex_title)) {
            IconAction(UiIcons.Search, stringResource(R.string.ex_search), colors.textPrimary, search)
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
                            kiosk.label,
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
                title = stringResource(R.string.ex_failed_title),
                message = stringResource(R.string.ex_failed_message),
                primaryLabel = stringResource(R.string.ex_retry),
                onPrimary = retry,
                modifier = Modifier.fillMaxSize()
            )
            is ExploreList.Channels -> if (list.groups.isEmpty()) {
                EmptyState(
                    icon = UiIcons.Compass,
                    title = stringResource(R.string.ex_empty_title),
                    message = stringResource(R.string.ex_empty_channels_message),
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                LazyColumn(contentPadding = PaddingValues(bottom = 8.dp), modifier = Modifier.fillMaxSize()) {
                    list.groups.forEach { group ->
                        item(key = "group-" + group.title, contentType = "group") { SectionHeader(group.title) }
                        items(group.channels, key = { group.title + "/" + it.url }, contentType = { "channel" }) { channel ->
                            ChannelRow(channel) { openChannel(channel) }
                        }
                    }
                }
            }
            is ExploreList.Loaded -> if (list.videos.isEmpty()) {
                EmptyState(
                    icon = UiIcons.Compass,
                    title = stringResource(R.string.ex_empty_title),
                    message = stringResource(R.string.ex_empty_message),
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                LazyColumn(contentPadding = PaddingValues(top = 8.dp, bottom = 8.dp), modifier = Modifier.fillMaxSize()) {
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
                Text(stringResource(R.string.ex_retry), color = colors.accent)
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
                        R.plurals.ex_subscribers,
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
