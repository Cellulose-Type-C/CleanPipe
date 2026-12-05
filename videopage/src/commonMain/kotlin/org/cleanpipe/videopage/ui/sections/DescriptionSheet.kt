package org.cleanpipe.videopage.ui.sections

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import org.cleanpipe.ui.theme.LibronFontFamily
import org.cleanpipe.videopage.resources.Res
import org.cleanpipe.videopage.resources.vp_chapters
import org.cleanpipe.videopage.resources.vp_description
import org.cleanpipe.videopage.resources.vp_dislikes
import org.cleanpipe.videopage.resources.vp_label_views
import org.cleanpipe.videopage.resources.vp_label_watching
import org.cleanpipe.videopage.resources.vp_likes
import org.cleanpipe.videopage.resources.vp_no_description
import org.cleanpipe.videopage.data.Formats
import org.cleanpipe.videopage.ui.components.rememberRichText
import org.cleanpipe.videopage.ui.theme.LocalPageColors
import org.cleanpipe.extractor.stream.Description
import org.cleanpipe.extractor.stream.StreamInfo
import org.cleanpipe.extractor.stream.StreamType

@Composable
internal fun DescriptionSheet(
    info: StreamInfo,
    dislikeCount: Long = -1L,
    onClose: () -> Unit,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalPageColors.current
    PageSheet(title = stringResource(Res.string.vp_description), subtitle = null, onClose = onClose, modifier = modifier) {
        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Text(info.name, color = colors.textPrimary, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(16.dp))
            Stats(info, dislikeCount)
            Spacer(Modifier.height(16.dp))

            val description = info.description ?: Description.EMPTY_DESCRIPTION
            if (description.content.isNullOrBlank()) {
                Text(stringResource(Res.string.vp_no_description), color = colors.textSecondary, fontSize = 14.sp)
            } else {
                SelectionContainer {
                    Text(
                        rememberRichText(description.content, description.type == Description.Type.HTML, info.url, onSeekTo),
                        color = colors.textBody,
                        fontFamily = LibronFontFamily,
                        fontSize = 14.sp,
                        lineHeight = 21.sp
                    )
                }
            }

            val chapters = info.streamSegments.orEmpty()
            if (chapters.isNotEmpty()) {
                Spacer(Modifier.height(20.dp))
                Text(stringResource(Res.string.vp_chapters), color = colors.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                chapters.forEach { chapter ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(role = Role.Button) { onSeekTo(chapter.startTimeSeconds * 1000L) }
                            .padding(vertical = 6.dp)
                    ) {
                        if (!chapter.previewUrl.isNullOrEmpty()) {
                            AsyncImage(
                                model = chapter.previewUrl,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(width = 96.dp, height = 54.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(colors.skeleton)
                            )
                            Spacer(Modifier.width(12.dp))
                        }
                        Column {
                            Text(chapter.title, color = colors.textPrimary, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(Formats.duration(chapter.startTimeSeconds.toLong()), color = colors.link, fontSize = 12.sp)
                        }
                    }
                }
            }

            val tags = info.tags.orEmpty().filter { it.isNotBlank() }
            if (tags.isNotEmpty()) {
                Spacer(Modifier.height(20.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    tags.forEach { tag ->
                        Text(
                            "#$tag",
                            color = colors.chipText,
                            fontSize = 12.sp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.chip)
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            val meta = listOfNotNull(
                info.category?.takeIf { it.isNotBlank() },
                info.licence?.takeIf { it.isNotBlank() }
            )
            if (meta.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                Text(meta.joinToString(" · "), color = colors.textSecondary, fontSize = 12.sp)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun Stats(info: StreamInfo, dislikeCount: Long) {
    val colors = LocalPageColors.current
    val isLive = info.streamType == StreamType.LIVE_STREAM || info.streamType == StreamType.AUDIO_LIVE_STREAM
    val stats = listOfNotNull(
        info.likeCount.takeIf { it >= 0 }?.let { Formats.compactCount(it) to stringResource(Res.string.vp_likes) },
        dislikeCount.takeIf { it >= 0 }?.let { Formats.compactCount(it) to stringResource(Res.string.vp_dislikes) },
        info.viewCount.takeIf { it >= 0 }?.let {
            Formats.compactCount(it) to stringResource(if (isLive) Res.string.vp_label_watching else Res.string.vp_label_views)
        },
        (Formats.date(info.uploadDate) ?: info.textualUploadDate)?.takeIf { it.isNotBlank() }?.let { date ->
            val parts = date.split(", ", limit = 2)
            if (parts.size == 2) parts[0] to parts[1] else date to ""
        }
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        stats.forEach { (value, label) ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                Text(value, color = colors.textPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Text(label, color = colors.textSecondary, fontSize = 12.sp, textAlign = TextAlign.Center)
            }
        }
    }
}
