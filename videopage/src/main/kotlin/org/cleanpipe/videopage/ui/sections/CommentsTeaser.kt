package org.cleanpipe.videopage.ui.sections

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.cleanpipe.ui.theme.LibronFontFamily
import org.cleanpipe.videopage.R
import org.cleanpipe.videopage.data.Formats
import org.cleanpipe.videopage.ui.CommentsUi
import org.cleanpipe.videopage.ui.components.Avatar
import org.cleanpipe.videopage.ui.components.Skeleton
import org.cleanpipe.videopage.ui.components.SkeletonLine
import org.cleanpipe.videopage.ui.theme.LocalPageColors

/** The classic "Comments 3.2K" box with the top comment. Tapping opens the full thread. */
@Composable
internal fun CommentsTeaser(state: CommentsUi, onOpen: () -> Unit, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    if (state.status == CommentsUi.Status.HIDDEN) return
    val colors = LocalPageColors.current
    val canOpen = state.status == CommentsUi.Status.LOADED && state.comments.isNotEmpty()
    Column(
        modifier
            .padding(start = 12.dp, end = 12.dp, top = 12.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.tile)
            .border(1.dp, colors.tileBorder, RoundedCornerShape(16.dp))
            .clickable(
                enabled = canOpen || state.status == CommentsUi.Status.FAILED,
                role = Role.Button,
                onClick = if (canOpen) onOpen else onRetry
            )
            .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 14.dp)
    ) {
        when (state.status) {
            CommentsUi.Status.LOADING -> {
                SkeletonLine(118.dp, 14.dp)
                Spacer(Modifier.height(12.dp))
                Row {
                    Skeleton(Modifier.size(24.dp), CircleShape)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Skeleton(Modifier.fillMaxWidth().height(11.dp))
                        Skeleton(Modifier.fillMaxWidth(0.62f).height(11.dp))
                    }
                }
            }
            CommentsUi.Status.DISABLED -> Heading(stringResource(R.string.vp_comments_disabled), null)
            CommentsUi.Status.FAILED -> Heading(stringResource(R.string.vp_comments_failed), stringResource(R.string.vp_retry))
            else -> {
                val count = if (state.totalCount >= 0) Formats.compactCount(state.totalCount.toLong()) else null
                Heading(stringResource(R.string.vp_comments), count)
                val top = state.comments.firstOrNull()
                if (top == null) {
                    Spacer(Modifier.height(6.dp))
                    Text(stringResource(R.string.vp_comments_empty), color = colors.textSecondary, fontSize = 13.sp)
                } else {
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.Top) {
                        Avatar(top.authorAvatarUrl, top.author, 24.dp)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            plainText(top.text, top.isHtml),
                            color = colors.textBody,
                            fontFamily = LibronFontFamily,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Heading(title: String, trailing: String?) {
    val colors = LocalPageColors.current
    Row(verticalAlignment = Alignment.Bottom) {
        Text(title, color = colors.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            Text(trailing, color = colors.textSecondary, fontSize = 13.sp)
        }
    }
}

/** Comment HTML reduced to plain text, for one-line previews. */
internal fun plainText(text: String, isHtml: Boolean): String = if (!isHtml) {
    text
} else {
    androidx.core.text.HtmlCompat.fromHtml(text, androidx.core.text.HtmlCompat.FROM_HTML_MODE_LEGACY)
        .toString()
        .trim()
}
