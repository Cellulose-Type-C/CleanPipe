package org.cleanpipe.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.cleanpipe.ui.VideoItem
import org.cleanpipe.ui.resources.Res
import org.cleanpipe.ui.resources.ui_go_to_channel
import org.cleanpipe.ui.resources.ui_more_options
import org.cleanpipe.ui.theme.LocalUiColors
import org.cleanpipe.ui.theme.UiIcons
import org.cleanpipe.ui.videoDetailsText
import org.jetbrains.compose.resources.stringResource

/** Size of the thumbnails in compact rows and shelves, as in the designs. */
val SMALL_THUMB_WIDTH = 168.dp
val SMALL_THUMB_HEIGHT = 94.dp
private val SMALL_THUMB_SHAPE = RoundedCornerShape(10.dp)
private val CARD_THUMB_SHAPE = RoundedCornerShape(12.dp)

/** What a tap on a video can do. */
class VideoRowActions(
    val open: (VideoItem) -> Unit,
    val menu: (VideoItem) -> Unit,
    /** Called the moment a finger touches the video, so its page can start loading early. */
    val press: (VideoItem) -> Unit = {},
    val openChannel: (VideoItem) -> Unit = {}
)

/** Opens on tap, shows the menu on a long press, reports first touch, and gives subtle GPU press feedback. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Modifier.videoClicks(
    video: VideoItem,
    actions: VideoRowActions,
    pressedScale: Float = 0.985f
): Modifier {
    val current = rememberUpdatedState(video)
    val interactionSource = remember { MutableInteractionSource() }
    return this
        .pressScale(interactionSource, pressedScale = pressedScale)
        .pointerInput(actions) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                actions.press(current.value)
            }
        }
        .combinedClickable(
            interactionSource = interactionSource,
            indication = LocalIndication.current,
            role = Role.Button,
            onLongClick = { actions.menu(current.value) },
            onClick = { actions.open(current.value) }
        )
}

/**
 * A full-width feed video card: rounded 16:9 thumbnail with clean horizontal inset, channel avatar,
 * crisp two-line title, metadata line, and overflow menu.
 */
@Composable
fun VideoCard(video: VideoItem, actions: VideoRowActions, modifier: Modifier = Modifier) {
    val colors = LocalUiColors.current
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .clip(CARD_THUMB_SHAPE)
            .videoClicks(video, actions, pressedScale = 0.982f)
    ) {
        VideoThumbnail(
            video,
            Modifier.fillMaxWidth().aspectRatio(16f / 9f),
            shape = CARD_THUMB_SHAPE,
            scale = ThumbnailScale.LARGE
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth().padding(start = 2.dp, end = 0.dp, top = 11.dp, bottom = 12.dp)
        ) {
            Avatar(
                video.channelAvatarUrl,
                video.channelName,
                38.dp,
                Modifier
                    .clip(CircleShape)
                    .clickable(
                        onClickLabel = stringResource(Res.string.ui_go_to_channel),
                        role = Role.Button,
                        onClick = { actions.openChannel(video) }
                    )
            )
            Column(Modifier.weight(1f)) {
                Text(
                    video.title,
                    color = colors.textPrimary,
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    videoDetailsText(video, withChannel = true),
                    color = colors.textSecondary,
                    fontSize = 12.5.sp,
                    lineHeight = 17.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconAction(
                UiIcons.More,
                stringResource(Res.string.ui_more_options),
                colors.textSecondary,
                onClick = { actions.menu(video) },
                size = 38.dp,
                iconSize = 20.dp
            )
        }
    }
}

/**
 * A compact video row: the thumbnail on the left, the title, the channel (unless [withChannel] is
 * false) and one line of [details] on the right, and the menu button.
 */
@Composable
fun VideoRow(
    video: VideoItem,
    details: String?,
    actions: VideoRowActions,
    modifier: Modifier = Modifier,
    withChannel: Boolean = true
) {
    val colors = LocalUiColors.current
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .videoClicks(video, actions)
            .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
    ) {
        VideoThumbnail(video, Modifier.size(SMALL_THUMB_WIDTH, SMALL_THUMB_HEIGHT), SMALL_THUMB_SHAPE)
        Column(Modifier.weight(1f).padding(top = 1.dp)) {
            Text(
                video.title,
                color = colors.textPrimary,
                fontSize = 14.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            if (withChannel && video.channelName.isNotBlank()) {
                Text(
                    video.channelName,
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!details.isNullOrEmpty()) {
                Text(details, color = colors.textSecondary, fontSize = 12.sp, lineHeight = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        IconAction(
            UiIcons.More,
            stringResource(Res.string.ui_more_options),
            colors.textSecondary,
            onClick = { actions.menu(video) },
            size = 40.dp,
            iconSize = 20.dp
        )
    }
}

/** A small video in a sideways shelf: thumbnail, two lines of title with overflow menu, and the channel. */
@Composable
fun VideoTile(video: VideoItem, actions: VideoRowActions, modifier: Modifier = Modifier) {
    val colors = LocalUiColors.current
    Column(modifier.width(SMALL_THUMB_WIDTH).clip(SMALL_THUMB_SHAPE).videoClicks(video, actions, pressedScale = 0.97f)) {
        VideoThumbnail(video, Modifier.size(SMALL_THUMB_WIDTH, SMALL_THUMB_HEIGHT), SMALL_THUMB_SHAPE)
        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            Text(
                video.title,
                color = colors.textPrimary.copy(alpha = 0.90f),
                fontSize = 14.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconAction(
                UiIcons.MoreHoriz,
                stringResource(Res.string.ui_more_options),
                colors.textSecondary.copy(alpha = 0.85f),
                onClick = { actions.menu(video) },
                size = 28.dp,
                iconSize = 16.dp
            )
        }
        Spacer(Modifier.height(2.dp))
        Text(
            video.channelName,
            color = colors.textSecondary,
            fontSize = 12.5.sp,
            lineHeight = 16.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** A placeholder for one [VideoCard] while the list loads. */
@Composable
fun VideoCardSkeleton() {
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
        Skeleton(Modifier.fillMaxWidth().aspectRatio(16f / 9f), CARD_THUMB_SHAPE)
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth().padding(start = 2.dp, end = 8.dp, top = 11.dp, bottom = 12.dp)
        ) {
            Skeleton(Modifier.size(38.dp), CircleShape)
            Column(Modifier.weight(1f)) {
                Skeleton(Modifier.fillMaxWidth(0.85f).height(13.dp), RoundedCornerShape(7.dp))
                Spacer(Modifier.height(9.dp))
                Skeleton(Modifier.fillMaxWidth(0.58f).height(11.dp), RoundedCornerShape(6.dp))
            }
        }
    }
}

/** A placeholder for one [VideoRow] while the list loads. */
@Composable
fun VideoRowSkeleton() {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 16.dp, top = 6.dp, bottom = 6.dp)
    ) {
        Skeleton(Modifier.size(SMALL_THUMB_WIDTH, SMALL_THUMB_HEIGHT), SMALL_THUMB_SHAPE)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f).padding(top = 4.dp)) {
            Skeleton(Modifier.fillMaxWidth().height(12.dp))
            Skeleton(Modifier.fillMaxWidth(0.75f).height(12.dp))
            Skeleton(Modifier.fillMaxWidth(0.5f).height(10.dp))
        }
    }
}
