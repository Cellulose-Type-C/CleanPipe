package org.cleanpipe.videopage.ui.sections

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import org.cleanpipe.videopage.resources.Res
import org.cleanpipe.videopage.resources.vp_autoplay
import org.cleanpipe.videopage.resources.vp_back_to_top
import org.cleanpipe.videopage.resources.vp_live
import org.cleanpipe.videopage.resources.vp_up_next
import org.cleanpipe.videopage.resources.vp_views
import org.cleanpipe.videopage.data.Formats
import org.cleanpipe.videopage.data.Images
import org.cleanpipe.videopage.ui.components.Skeleton
import org.cleanpipe.videopage.ui.theme.LocalPageColors
import org.cleanpipe.videopage.ui.theme.PageIcons
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType

/**
 * The "Up next" header. It sticks under the player while the list scrolls; once stuck it also
 * names the current video and offers a way back up to its details.
 */
@Composable
internal fun UpNextHeader(
    autoplay: Boolean,
    onAutoplayChange: (Boolean) -> Unit,
    stuck: Boolean,
    currentTitle: String,
    onBackToTop: () -> Unit
) {
    val colors = LocalPageColors.current
    val elevation by animateDpAsState(if (stuck) 6.dp else 0.dp, label = "headerElevation")
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .shadow(elevation)
            .background(colors.page)
            .height(52.dp)
            .padding(start = 16.dp, end = 4.dp)
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(Res.string.vp_up_next), color = colors.textPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            AnimatedVisibility(visible = stuck, enter = fadeIn(), exit = fadeOut()) {
                Text(
                    currentTitle,
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        AutoplaySwitch(autoplay, onAutoplayChange)
        AnimatedVisibility(visible = stuck, enter = fadeIn(), exit = fadeOut()) {
            StripIconButton(
                PageIcons.ChevronUp,
                stringResource(Res.string.vp_back_to_top),
                iconSize = 20,
                tint = colors.textSecondary,
                onClick = onBackToTop
            )
        }
        if (!stuck) Spacer(Modifier.width(12.dp))
    }
}

@Composable
private fun AutoplaySwitch(checked: Boolean, onChange: (Boolean) -> Unit) {
    val colors = LocalPageColors.current
    val track by animateColorAsState(if (checked) colors.accent else colors.threadLine, label = "autoplayTrack")
    val knobOffset by animateDpAsState(if (checked) 16.dp else 0.dp, label = "autoplayKnob")
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(22.dp))
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 8.dp, vertical = 10.dp)
    ) {
        Text(stringResource(Res.string.vp_autoplay), color = colors.textSecondary, fontSize = 13.sp)
        Spacer(Modifier.width(10.dp))
        Box(
            Modifier
                .size(width = 40.dp, height = 24.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(track)
                .padding(3.dp)
        ) {
            Box(
                Modifier
                    .offset(x = knobOffset)
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(Color.White)
            )
        }
    }
}

@Composable
internal fun UpNextRow(item: StreamInfoItem, onClick: () -> Unit) {
    val colors = LocalPageColors.current
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Box(
            Modifier
                .size(width = 156.dp, height = 88.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.skeleton)
        ) {
            AsyncImage(
                model = Images.best(item.thumbnails, maxHeight = 360),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(width = 156.dp, height = 88.dp)
            )
            val isLive = item.streamType == StreamType.LIVE_STREAM || item.streamType == StreamType.AUDIO_LIVE_STREAM
            if (isLive || item.duration > 0) {
                Text(
                    if (isLive) stringResource(Res.string.vp_live) else Formats.duration(item.duration),
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (isLive) Color(0xFFCC2F2F) else Color.Black.copy(alpha = 0.8f))
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 2.dp)) {
            Text(
                item.name,
                color = colors.textPrimary,
                fontSize = 14.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (!item.uploaderName.isNullOrEmpty()) {
                Text(item.uploaderName, color = colors.textSecondary, fontSize = 12.sp, lineHeight = 16.sp, maxLines = 1)
            }
            val meta = listOfNotNull(
                item.viewCount.takeIf { it >= 0 }?.let { stringResource(Res.string.vp_views, Formats.compactCount(it)) },
                item.textualUploadDate?.takeIf { it.isNotEmpty() }
            ).joinToString(" · ")
            if (meta.isNotEmpty()) {
                Text(meta, color = colors.textSecondary, fontSize = 12.sp, lineHeight = 16.sp, maxLines = 1)
            }
        }
    }
}

@Composable
internal fun UpNextRowSkeleton() {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Skeleton(Modifier.size(width = 156.dp, height = 88.dp), RoundedCornerShape(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f).padding(top = 4.dp)) {
            Skeleton(Modifier.fillMaxWidth().height(12.dp))
            Skeleton(Modifier.fillMaxWidth(0.72f).height(12.dp))
            Skeleton(Modifier.fillMaxWidth(0.48f).height(10.dp).padding(top = 0.dp))
        }
    }
}
