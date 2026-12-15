package org.cleanpipe.videopage.ui.sections

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.cleanpipe.ui.components.MotionSpecs
import org.cleanpipe.ui.components.pressScale
import org.cleanpipe.videopage.data.Formats
import org.cleanpipe.videopage.resources.Res
import org.cleanpipe.videopage.resources.vp_comments
import org.cleanpipe.videopage.resources.vp_comments_disabled
import org.cleanpipe.videopage.resources.vp_comments_empty
import org.cleanpipe.videopage.resources.vp_comments_failed
import org.cleanpipe.videopage.resources.vp_pinned
import org.cleanpipe.videopage.resources.vp_retry
import org.cleanpipe.videopage.ui.CommentsUi
import org.cleanpipe.videopage.ui.components.Avatar
import org.cleanpipe.videopage.ui.components.Skeleton
import org.cleanpipe.videopage.ui.components.SkeletonLine
import org.cleanpipe.videopage.ui.components.htmlToPlainText
import org.cleanpipe.videopage.ui.theme.LocalPageColors
import org.cleanpipe.videopage.ui.theme.PageIcons
import org.jetbrains.compose.resources.stringResource

private val TEASER_SHAPE = RoundedCornerShape(16.dp)

/** The classic "Comments 3.2K" box with the top comment. Tapping opens the full thread. */
@Composable
internal fun CommentsTeaser(state: CommentsUi, onOpen: () -> Unit, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    if (state.status == CommentsUi.Status.HIDDEN) return
    val colors = LocalPageColors.current
    val canOpen = state.status == CommentsUi.Status.LOADED && state.comments.isNotEmpty()
    val interactive = canOpen || state.status == CommentsUi.Status.FAILED
    val interactionSource = remember { MutableInteractionSource() }
    Column(
        modifier
            .padding(start = 12.dp, end = 12.dp, top = 12.dp)
            .fillMaxWidth()
            .pressScale(interactionSource, pressedScale = 0.985f, enabled = interactive)
            .clip(TEASER_SHAPE)
            .background(colors.miniCard)
            .border(1.dp, colors.tileBorder, TEASER_SHAPE)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                enabled = interactive,
                role = Role.Button,
                onClick = if (canOpen) onOpen else onRetry
            )
            .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 14.dp)
    ) {
        AnimatedContent(
            targetState = state.status,
            transitionSpec = {
                fadeIn(MotionSpecs.stateFade(200)) togetherWith fadeOut(MotionSpecs.stateFade(120))
            },
            label = "commentsTeaserStatus"
        ) { status ->
            Column(Modifier.fillMaxWidth()) {
                when (status) {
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
                    CommentsUi.Status.DISABLED -> Heading(stringResource(Res.string.vp_comments_disabled), null, false)
                    CommentsUi.Status.FAILED -> Heading(stringResource(Res.string.vp_comments_failed), stringResource(Res.string.vp_retry), false)
                    else -> {
                        val count = if (state.totalCount >= 0) Formats.compactCount(state.totalCount.toLong()) else null
                        Heading(stringResource(Res.string.vp_comments), count, canOpen)
                        val top = state.comments.firstOrNull()
                        if (top == null) {
                            Spacer(Modifier.height(6.dp))
                            Text(stringResource(Res.string.vp_comments_empty), color = colors.textSecondary, fontSize = 13.sp)
                        } else {
                            Spacer(Modifier.height(10.dp))
                            Row(verticalAlignment = Alignment.Top) {
                                Avatar(
                                    top.authorAvatarUrl,
                                    top.author,
                                    24.dp
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    val author = "@" + top.author.removePrefix("@")
                                    val metadata = if (top.isPinned) {
                                        "$author  ·  ${stringResource(Res.string.vp_pinned)}"
                                    } else {
                                        author
                                    }
                                    Text(
                                        metadata,
                                        color = colors.textSecondary,
                                        fontSize = 11.sp,
                                        lineHeight = 14.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    // Parsing the HTML preview is not free, and this row recomposes
                                    // with the rest of the page body.
                                    val preview = remember(top.id, top.text, top.isHtml) { plainText(top.text, top.isHtml) }
                                    Text(
                                        preview,
                                        color = colors.textBody,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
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
        }
    }
}

@Composable
private fun Heading(title: String, trailing: String?, showChevron: Boolean) {
    val colors = LocalPageColors.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = colors.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            Text(
                trailing,
                color = colors.chipText,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.chip)
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }
        Spacer(Modifier.weight(1f))
        if (showChevron) {
            Icon(
                PageIcons.CommentsChevron,
                contentDescription = null,
                tint = colors.iconSecondary,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

/** Comment HTML reduced to plain text, for one-line previews. */
internal fun plainText(text: String, isHtml: Boolean): String = if (!isHtml) {
    text
} else {
    htmlToPlainText(text)
}
