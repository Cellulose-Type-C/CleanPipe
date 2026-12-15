package org.cleanpipe.search.ui.sections

import org.cleanpipe.search.resources.Res
import org.cleanpipe.search.resources.sp_live
import org.cleanpipe.search.resources.sp_more_options
import org.cleanpipe.search.resources.sp_playlist
import org.cleanpipe.search.resources.sp_shorts
import org.cleanpipe.search.resources.sp_subscribe
import org.cleanpipe.search.resources.sp_subscribed
import org.cleanpipe.search.resources.sp_subscribers
import org.cleanpipe.search.resources.sp_verified
import org.cleanpipe.search.resources.sp_videos_count
import org.cleanpipe.search.resources.sp_views
import org.cleanpipe.search.resources.sp_watching

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import kotlin.math.abs
import kotlinx.coroutines.flow.StateFlow
import org.cleanpipe.search.data.Formats
import org.cleanpipe.search.data.Images
import org.cleanpipe.search.ui.components.IconAction
import org.cleanpipe.search.ui.components.Pill
import org.cleanpipe.search.ui.components.Skeleton
import org.cleanpipe.search.ui.theme.LIVE_RED
import org.cleanpipe.search.ui.theme.LocalSearchColors
import org.cleanpipe.search.ui.theme.SearchIcons
import org.cleanpipe.ui.components.MotionSpecs
import org.cleanpipe.ui.components.pressScale
import org.cleanpipe.ui.components.springPop
import org.cleanpipe.extractor.channel.ChannelInfoItem
import org.cleanpipe.extractor.playlist.PlaylistInfoItem
import org.cleanpipe.extractor.stream.StreamInfoItem
import org.cleanpipe.extractor.stream.StreamType

private val THUMB_WIDTH = 168.dp
private val THUMB_HEIGHT = 94.dp
private val THUMB_SHAPE = RoundedCornerShape(10.dp)

/** What a tap on a result row can do. */
internal class ResultActions(
    val openVideo: (StreamInfoItem) -> Unit,
    val pressVideo: (StreamInfoItem) -> Unit,
    val videoMenu: (StreamInfoItem) -> Unit = {},
    val openChannel: (ChannelInfoItem) -> Unit,
    val openChannelUrl: (serviceId: Int, url: String, name: String) -> Unit = { _, _, _ -> },
    val openPlaylist: (PlaylistInfoItem) -> Unit,
    val subscribed: (ChannelInfoItem) -> StateFlow<Boolean?>,
    val toggleSubscription: (ChannelInfoItem) -> Unit
)

/** A video (or live stream): thumbnail on the left, title and details on the right. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun VideoRow(item: StreamInfoItem, progress: Float, actions: ResultActions) {
    val colors = LocalSearchColors.current
    val isLive = item.streamType == StreamType.LIVE_STREAM || item.streamType == StreamType.AUDIO_LIVE_STREAM
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(interactionSource, pressedScale = 0.985f)
            .pointerInput(item) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    actions.pressVideo(item)
                }
            }
            .combinedClickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Button,
                onLongClick = { actions.videoMenu(item) },
                onClick = { actions.openVideo(item) }
            )
            .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
    ) {
        Box(
            Modifier
                .size(THUMB_WIDTH, THUMB_HEIGHT)
                .clip(THUMB_SHAPE)
                .background(colors.skeleton)
                .border(1.dp, colors.divider.copy(alpha = 0.55f), THUMB_SHAPE)
        ) {
            AsyncImage(
                model = Images.thumbnail(item.thumbnails),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(THUMB_WIDTH, THUMB_HEIGHT)
            )
            val badge = when {
                isLive -> stringResource(Res.string.sp_live)
                item.duration > 0 -> Formats.duration(item.duration)
                item.isShortFormContent -> stringResource(Res.string.sp_shorts)
                else -> null
            }
            if (badge != null) {
                Text(
                    badge,
                    color = Color.White,
                    fontSize = 11.5.sp,
                    fontWeight = if (isLive) FontWeight.Bold else FontWeight.SemiBold,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(5.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (isLive) LIVE_RED else Color.Black.copy(alpha = 0.82f))
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                )
            }
            if (progress > 0f) WatchedBar(progress, Modifier.align(Alignment.BottomStart))
        }
        Column(Modifier.weight(1f).padding(top = 1.dp)) {
            Text(
                item.name,
                color = colors.textPrimary,
                fontSize = 14.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            if (!item.uploaderName.isNullOrEmpty()) {
                NameWithBadge(item.uploaderName, item.isUploaderVerified, fontSize = 12, color = colors.textSecondary)
            }
            val details = listOfNotNull(
                item.viewCount.takeIf { it >= 0 }?.let {
                    stringResource(if (isLive) Res.string.sp_watching else Res.string.sp_views, Formats.compactCount(it))
                },
                item.textualUploadDate?.takeIf { it.isNotBlank() && !isLive }
            ).joinToString(" · ")
            if (details.isNotEmpty()) {
                Text(details, color = colors.textSecondary, fontSize = 12.sp, lineHeight = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        IconAction(
            SearchIcons.More,
            stringResource(Res.string.sp_more_options),
            colors.textSecondary,
            onClick = { actions.videoMenu(item) },
            size = 40.dp,
            iconSize = 20.dp
        )
    }
}

/** YouTube-style large full-width search card: edge-to-edge 16:9 thumbnail, avatar, title, metadata, and horizontal menu. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun VideoCard(item: StreamInfoItem, progress: Float, actions: ResultActions) {
    val colors = LocalSearchColors.current
    val isLive = item.streamType == StreamType.LIVE_STREAM || item.streamType == StreamType.AUDIO_LIVE_STREAM
    val interactionSource = remember { MutableInteractionSource() }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(item) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    actions.pressVideo(item)
                }
            }
            .combinedClickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Button,
                onLongClick = { actions.videoMenu(item) },
                onClick = { actions.openVideo(item) }
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(colors.skeleton)
        ) {
            AsyncImage(
                model = Images.thumbnail(item.thumbnails),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            val badge = when {
                isLive -> stringResource(Res.string.sp_live)
                item.duration > 0 -> Formats.duration(item.duration)
                item.isShortFormContent -> stringResource(Res.string.sp_shorts)
                else -> null
            }
            if (badge != null) {
                Text(
                    badge,
                    color = Color.White.copy(alpha = 0.94f),
                    fontSize = 12.sp,
                    fontWeight = if (isLive) FontWeight.Bold else FontWeight.SemiBold,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (isLive) LIVE_RED.copy(alpha = 0.92f) else Color.Black.copy(alpha = 0.78f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
            if (progress > 0f) WatchedBar(progress, Modifier.align(Alignment.BottomStart))
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 12.dp, bottom = 18.dp)
        ) {
            val uploaderUrl = item.uploaderUrl?.takeIf { it.isNotBlank() }
            val uploaderName = item.uploaderName.orEmpty()
            val avatarModifier = if (uploaderUrl != null) {
                Modifier
                    .clip(CircleShape)
                    .clickable(role = Role.Button) {
                        actions.openChannelUrl(item.serviceId, uploaderUrl, uploaderName)
                    }
            } else {
                Modifier
            }
            Box(avatarModifier) {
                Avatar(Images.avatar(item.uploaderAvatars), uploaderName, 38.dp)
            }
            Column(Modifier.weight(1f)) {
                Text(
                    item.name,
                    color = colors.textPrimary,
                    fontSize = 15.5.sp,
                    lineHeight = 20.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                val viewsText = item.viewCount.takeIf { it >= 0 }?.let {
                    stringResource(if (isLive) Res.string.sp_watching else Res.string.sp_views, Formats.compactCount(it))
                }
                val dateText = item.textualUploadDate?.takeIf { it.isNotBlank() && !isLive }
                val trailingParts = listOfNotNull(viewsText, dateText)
                val verifiedDesc = stringResource(Res.string.sp_verified)
                val metaAnnotated = buildAnnotatedString {
                    var hasContent = false
                    if (uploaderName.isNotEmpty()) {
                        append(uploaderName)
                        if (item.isUploaderVerified) {
                            append(" ")
                            appendInlineContent("verified", "[v]")
                        }
                        hasContent = true
                    }
                    trailingParts.forEach { part ->
                        if (hasContent) append("  ·  ")
                        append(part)
                        hasContent = true
                    }
                }
                if (metaAnnotated.isNotEmpty()) {
                    val inlineContent = remember(colors.textSecondary, verifiedDesc) {
                        mapOf(
                            "verified" to InlineTextContent(
                                Placeholder(
                                    width = 12.sp,
                                    height = 12.sp,
                                    placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter
                                )
                            ) {
                                Icon(
                                    SearchIcons.Verified,
                                    contentDescription = verifiedDesc,
                                    tint = colors.textSecondary,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        )
                    }
                    Text(
                        text = metaAnnotated,
                        inlineContent = inlineContent,
                        color = colors.textSecondary,
                        fontSize = 12.5.sp,
                        lineHeight = 17.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconAction(
                SearchIcons.MoreHoriz,
                stringResource(Res.string.sp_more_options),
                colors.textSecondary,
                onClick = { actions.videoMenu(item) },
                size = 36.dp,
                iconSize = 20.dp
            )
        }
    }
}

/** How much of the video was already watched, along the bottom of its thumbnail. */
@Composable
private fun WatchedBar(progress: Float, modifier: Modifier) {
    val colors = LocalSearchColors.current
    Box(modifier.fillMaxWidth().height(3.dp).background(Color.White.copy(alpha = 0.3f))) {
        Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).fillMaxHeight().background(colors.accent))
    }
}

/** A channel: avatar, name, subscriber count and a Subscribe button. */
@Composable
internal fun ChannelRow(item: ChannelInfoItem, actions: ResultActions) {
    val colors = LocalSearchColors.current
    val subscribed by actions.subscribed(item).collectAsStateWithLifecycle()
    val interactionSource = remember { MutableInteractionSource() }
    Column {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .pressScale(interactionSource, pressedScale = 0.985f)
                .clickable(
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    role = Role.Button
                ) { actions.openChannel(item) }
                .padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp)
        ) {
            Avatar(Images.avatar(item.thumbnails), item.name, 56.dp)
            Column(Modifier.weight(1f)) {
                NameWithBadge(item.name, item.isVerified, fontSize = 15, color = colors.textPrimary, bold = true)
                val details = when {
                    item.subscriberCount >= 0 -> stringResource(Res.string.sp_subscribers, Formats.compactCount(item.subscriberCount))
                    item.streamCount >= 0 -> stringResource(Res.string.sp_videos_count, Formats.compactCount(item.streamCount))
                    else -> null
                }
                if (details != null) {
                    Text(
                        details,
                        color = colors.textSecondary,
                        fontSize = 12.5.sp,
                        lineHeight = 17.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            // Unknown until the database answers; no button beats a button that flips.
            AnimatedVisibility(
                visible = subscribed != null,
                enter = fadeIn(MotionSpecs.stateFade(160)) + scaleIn(initialScale = 0.92f)
            ) {
                val isSubscribed = subscribed ?: return@AnimatedVisibility
                Pill(
                    onClick = { actions.toggleSubscription(item) },
                    background = if (isSubscribed) colors.chip else colors.accent,
                    modifier = Modifier.springPop(isSubscribed, peakScale = 1.08f)
                ) {
                    Text(
                        stringResource(if (isSubscribed) Res.string.sp_subscribed else Res.string.sp_subscribe),
                        color = if (isSubscribed) colors.chipText else colors.onAccent,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }
        Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 6.dp).fillMaxWidth().height(1.dp).background(colors.divider))
    }
}

/** A playlist: its thumbnail carries a strip with the number of videos. */
@Composable
internal fun PlaylistRow(item: PlaylistInfoItem, actions: ResultActions) {
    val colors = LocalSearchColors.current
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(interactionSource, pressedScale = 0.985f)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Button
            ) { actions.openPlaylist(item) }
            .padding(start = 12.dp, end = 16.dp, top = 6.dp, bottom = 6.dp)
    ) {
        Box(
            Modifier
                .size(THUMB_WIDTH, THUMB_HEIGHT)
                .clip(THUMB_SHAPE)
                .background(colors.skeleton)
                .border(1.dp, colors.divider.copy(alpha = 0.55f), THUMB_SHAPE)
        ) {
            AsyncImage(
                model = Images.thumbnail(item.thumbnails),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(THUMB_WIDTH, THUMB_HEIGHT)
            )
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(56.dp)
                    .fillMaxHeight()
                    .background(Color.Black.copy(alpha = 0.74f))
            ) {
                if (item.streamCount >= 0) {
                    Text(Formats.compactCount(item.streamCount), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
                Icon(SearchIcons.PlaylistStack, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
            }
        }
        Column(Modifier.weight(1f).padding(top = 1.dp)) {
            Text(
                item.name,
                color = colors.textPrimary,
                fontSize = 14.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            if (!item.uploaderName.isNullOrEmpty()) {
                NameWithBadge(item.uploaderName, item.isUploaderVerified, fontSize = 12, color = colors.textSecondary)
            }
            Text(stringResource(Res.string.sp_playlist), color = colors.textSecondary, fontSize = 12.sp, lineHeight = 16.sp, maxLines = 1)
        }
    }
}

/** YouTube-style large full-width playlist card for YouTube search mode. */
@Composable
internal fun PlaylistCard(item: PlaylistInfoItem, actions: ResultActions) {
    val colors = LocalSearchColors.current
    val interactionSource = remember { MutableInteractionSource() }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Button
            ) { actions.openPlaylist(item) }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(colors.skeleton)
        ) {
            AsyncImage(
                model = Images.thumbnail(item.thumbnails),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.78f))
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            ) {
                Icon(SearchIcons.PlaylistStack, contentDescription = null, tint = Color.White.copy(alpha = 0.94f), modifier = Modifier.size(15.dp))
                val countLabel = if (item.streamCount >= 0) {
                    stringResource(Res.string.sp_videos_count, Formats.compactCount(item.streamCount))
                } else {
                    stringResource(Res.string.sp_playlist)
                }
                Text(countLabel, color = Color.White.copy(alpha = 0.94f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 16.dp, top = 12.dp, bottom = 18.dp)
        ) {
            Text(
                item.name,
                color = colors.textPrimary,
                fontSize = 15.5.sp,
                lineHeight = 20.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(3.dp))
            val subtitle = listOfNotNull(
                item.uploaderName?.takeIf { it.isNotBlank() },
                stringResource(Res.string.sp_playlist)
            ).joinToString("  ·  ")
            Text(
                subtitle,
                color = colors.textSecondary,
                fontSize = 12.5.sp,
                lineHeight = 17.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** A name, with a small check after it for verified channels. */
@Composable
private fun NameWithBadge(name: String, verified: Boolean, fontSize: Int, color: Color, bold: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            name,
            color = color,
            fontSize = fontSize.sp,
            lineHeight = (fontSize + 5).sp,
            fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        if (verified) {
            Spacer(Modifier.width(4.dp))
            Icon(
                SearchIcons.Verified,
                contentDescription = stringResource(Res.string.sp_verified),
                tint = color,
                modifier = Modifier.size((fontSize - 1).dp)
            )
        }
    }
}

/** A round avatar showing the name's initials on a stable color until (or instead of) the image. */
@Composable
private fun Avatar(url: String?, name: String, size: Dp) {
    val colors = LocalSearchColors.current
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(avatarColor(name))
            .border(1.dp, colors.divider.copy(alpha = 0.6f), CircleShape)
    ) {
        Text(
            initialsOf(name),
            color = Color.White.copy(alpha = 0.92f),
            fontSize = (size.value * 0.36f).sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
        if (url != null) {
            AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(size))
        }
    }
}

private fun initialsOf(name: String): String = name.removePrefix("@")
    .split(' ', '-', '_')
    .filter { it.isNotEmpty() }
    .take(2)
    .joinToString("") { it.first().uppercase() }
    .ifEmpty { "?" }

private val AVATAR_COLORS = listOf(
    Color(0xFF3E6B5A), Color(0xFF7A5A8C), Color(0xFF4F6A3A), Color(0xFF8C5A3E),
    Color(0xFF3E5E8C), Color(0xFF6B6B3A), Color(0xFF5A4A7A), Color(0xFF7A4A55)
)

private fun avatarColor(name: String) = AVATAR_COLORS[abs(name.hashCode() % AVATAR_COLORS.size)]

/** A placeholder for one video row while the first page loads. */
@Composable
internal fun VideoRowSkeleton() {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 16.dp, top = 6.dp, bottom = 6.dp)
    ) {
        Skeleton(Modifier.size(THUMB_WIDTH, THUMB_HEIGHT), THUMB_SHAPE)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f).padding(top = 4.dp)) {
            Skeleton(Modifier.fillMaxWidth().height(12.dp))
            Skeleton(Modifier.fillMaxWidth(0.75f).height(12.dp))
            Skeleton(Modifier.fillMaxWidth(0.5f).height(10.dp))
        }
    }
}

/** A placeholder for one YouTube-style large video card while the first page loads. */
@Composable
internal fun VideoCardSkeleton() {
    Column(Modifier.fillMaxWidth()) {
        Skeleton(Modifier.fillMaxWidth().aspectRatio(16f / 9f), RectangleShape)
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 16.dp, top = 12.dp, bottom = 18.dp)
        ) {
            Skeleton(Modifier.size(38.dp), CircleShape)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f).padding(top = 2.dp)) {
                Skeleton(Modifier.fillMaxWidth(0.9f).height(13.dp))
                Skeleton(Modifier.fillMaxWidth(0.55f).height(11.dp))
            }
        }
    }
}
