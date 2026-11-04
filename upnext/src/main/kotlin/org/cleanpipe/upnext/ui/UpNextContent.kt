package org.cleanpipe.upnext.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import org.cleanpipe.ui.Formats
import org.cleanpipe.ui.R
import org.cleanpipe.ui.components.EmptyState
import org.cleanpipe.ui.components.IconAction
import org.cleanpipe.ui.components.ScreenTopBar
import org.cleanpipe.ui.playmode.PlayModeQueueItem
import org.cleanpipe.ui.playmode.PlayModeRepeat
import org.cleanpipe.ui.theme.LocalUiColors
import org.cleanpipe.ui.theme.UiIcons
import org.cleanpipe.upnext.UpNextState

/** What the user can do on the Up next tab. */
internal class UpNextActions(
    val select: (Int) -> Unit,
    val remove: (Int) -> Unit,
    val toggleShuffle: () -> Unit,
    val cycleRepeat: () -> Unit,
    val openPlayMode: () -> Unit
)

@Composable
internal fun UpNextContent(state: UpNextState, actions: UpNextActions) {
    val colors = LocalUiColors.current
    Column(Modifier.fillMaxSize().background(colors.page)) {
        ScreenTopBar(stringResource(R.string.ui_up_next)) {
            IconAction(
                icon = UiIcons.Shuffle,
                description = stringResource(org.cleanpipe.upnext.R.string.un_shuffle),
                tint = if (state.shuffled) colors.accent else colors.textPrimary,
                onClick = actions.toggleShuffle
            )
            IconAction(
                icon = UiIcons.Repeat,
                description = stringResource(org.cleanpipe.upnext.R.string.un_repeat),
                tint = if (state.repeat != PlayModeRepeat.OFF) colors.accent else colors.textPrimary,
                onClick = actions.cycleRepeat
            )
        }
        if (state.queue.isEmpty()) {
            EmptyState(
                icon = UiIcons.AddToQueue,
                title = stringResource(org.cleanpipe.upnext.R.string.un_empty_title),
                message = stringResource(org.cleanpipe.upnext.R.string.un_empty_message),
                primaryLabel = stringResource(org.cleanpipe.upnext.R.string.un_open_play_mode),
                onPrimary = actions.openPlayMode,
                modifier = Modifier.fillMaxWidth().weight(1f)
            )
        } else {
            QueueList(state, actions)
        }
    }
}

@Composable
private fun QueueList(state: UpNextState, actions: UpNextActions) {
    val listState = rememberLazyListState()
    // Keep the track that is playing in view when the queue moves on.
    LaunchedEffect(state.index, state.queue.size) {
        if (state.index in state.queue.indices) {
            listState.animateScrollToItem(state.index)
        }
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxWidth(),
        // The now-playing card floats above the list, so the last rows stay reachable.
        contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 88.dp)
    ) {
        itemsIndexed(state.queue) { index, item ->
            QueueRow(
                item = item,
                index = index,
                current = index == state.index,
                actions = actions
            )
        }
    }
}

/** One row of the queue, in the tab theme. The playing track is marked with the accent. */
@Composable
private fun QueueRow(
    item: PlayModeQueueItem,
    index: Int,
    current: Boolean,
    actions: UpNextActions
) {
    val colors = LocalUiColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (current) colors.accent.copy(alpha = 0.08f) else Color.Transparent)
            .clickable(onClickLabel = item.title) { actions.select(index) }
            .padding(horizontal = 8.dp, vertical = 8.dp)
    ) {
        Box(
            Modifier
                .width(3.dp)
                .height(40.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(if (current) colors.accent else Color.Transparent)
        )
        Spacer(Modifier.width(9.dp))
        Box(
            Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(colors.card)
        ) {
            if (item.thumbnailUrl != null) {
                AsyncImage(
                    model = item.thumbnailUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    UiIcons.Cover,
                    contentDescription = null,
                    tint = colors.textTertiary,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(20.dp)
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                item.title,
                color = if (current) colors.accent else colors.textPrimary,
                fontSize = 14.sp,
                lineHeight = 18.sp,
                fontWeight = if (current) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (item.uploader.isNotBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(
                    item.uploader,
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (item.durationSeconds > 0) {
            Spacer(Modifier.width(8.dp))
            Text(
                Formats.duration(item.durationSeconds),
                color = colors.textSecondary,
                fontSize = 11.sp,
                lineHeight = 14.sp
            )
        }
        IconAction(
            icon = UiIcons.Remove,
            description = stringResource(R.string.ui_remove_from_queue),
            tint = colors.textSecondary,
            onClick = { actions.remove(index) },
            size = 40.dp,
            iconSize = 20.dp
        )
    }
}
