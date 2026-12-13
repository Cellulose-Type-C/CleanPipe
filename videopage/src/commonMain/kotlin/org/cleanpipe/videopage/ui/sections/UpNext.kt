package org.cleanpipe.videopage.ui.sections

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import org.cleanpipe.ui.components.pressScale
import org.cleanpipe.videopage.resources.Res
import org.cleanpipe.videopage.resources.vp_live
import org.cleanpipe.videopage.resources.vp_views
import org.cleanpipe.videopage.data.Formats
import org.cleanpipe.videopage.data.Images
import org.cleanpipe.videopage.ui.components.Skeleton
import org.cleanpipe.videopage.ui.theme.LocalPageColors
import org.cleanpipe.extractor.stream.StreamInfoItem
import org.cleanpipe.extractor.stream.StreamType

private val UP_NEXT_THUMB_SHAPE = RoundedCornerShape(10.dp)

@Composable
internal fun UpNextRow(item: StreamInfoItem, onClick: () -> Unit) {
    val colors = LocalPageColors.current
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(interactionSource, pressedScale = 0.985f)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Box(
            Modifier
                .size(width = 156.dp, height = 88.dp)
                .clip(UP_NEXT_THUMB_SHAPE)
                .background(colors.skeleton)
                .border(1.dp, colors.tileBorder.copy(alpha = 0.5f), UP_NEXT_THUMB_SHAPE)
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
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (isLive) Color(0xFFCC2F2F) else Color.Black.copy(alpha = 0.82f))
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f).padding(top = 2.dp)) {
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
                Text(
                    item.uploaderName,
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            val meta = listOfNotNull(
                item.viewCount.takeIf { it >= 0 }?.let { stringResource(Res.string.vp_views, Formats.compactCount(it)) },
                item.textualUploadDate?.takeIf { it.isNotEmpty() }
            ).joinToString(" · ")
            if (meta.isNotEmpty()) {
                Text(
                    meta,
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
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
