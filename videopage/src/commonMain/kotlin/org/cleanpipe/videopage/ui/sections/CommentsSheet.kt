package org.cleanpipe.videopage.ui.sections

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.cleanpipe.ui.theme.LibronFontFamily
import org.cleanpipe.videopage.resources.Res
import org.cleanpipe.videopage.resources.vp_collapse_reply
import org.cleanpipe.videopage.resources.vp_collapsed
import org.cleanpipe.videopage.resources.vp_comments
import org.cleanpipe.videopage.resources.vp_expand_reply
import org.cleanpipe.videopage.resources.vp_expanded
import org.cleanpipe.videopage.resources.vp_fold_replies
import org.cleanpipe.videopage.resources.vp_hearted
import org.cleanpipe.videopage.resources.vp_hide_replies
import org.cleanpipe.videopage.resources.vp_likes
import org.cleanpipe.videopage.resources.vp_pinned
import org.cleanpipe.videopage.resources.vp_replies_hidden
import org.cleanpipe.videopage.resources.vp_retry
import org.cleanpipe.videopage.resources.vp_show_replies
import org.cleanpipe.videopage.resources.vp_unfold_replies
import org.cleanpipe.videopage.resources.vp_view_more_replies
import org.cleanpipe.videopage.resources.vp_view_replies
import org.cleanpipe.videopage.data.Comment
import org.cleanpipe.videopage.data.Formats
import org.cleanpipe.videopage.ui.CommentsUi
import org.cleanpipe.videopage.ui.components.Avatar
import org.cleanpipe.videopage.ui.components.rememberRichText
import org.cleanpipe.videopage.ui.directChildIds
import org.cleanpipe.videopage.ui.theme.LocalPageColors
import org.cleanpipe.videopage.ui.theme.PageIcons

// Geometry of the thread lines: every level is indented by INDENT, and a level's line runs under
// the center of that level's avatar.
private val START = 12.dp
private val INDENT = 18.dp
private val AVATAR = 20.dp
private val LINE_WIDTH = 2.dp

@Composable
internal fun CommentsSheet(
    state: CommentsUi,
    videoUrl: String?,
    onClose: () -> Unit,
    onLoadMore: () -> Unit,
    onToggleCollapsed: (String) -> Unit,
    onToggleChildren: (String) -> Unit,
    onToggleReplies: (Comment) -> Unit,
    onLoadMoreReplies: (Comment) -> Unit,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val rows = remember(state) { buildRows(state) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val foldReplies = stringResource(Res.string.vp_fold_replies)
    val unfoldReplies = stringResource(Res.string.vp_unfold_replies)

    fun commentIndex(commentId: String): Int = rows.indexOfFirst {
        it is ThreadRow.CommentRow && it.comment.id == commentId
    }

    /** Runs [action], then scrolls back to the affected comment when it is above the viewport. */
    fun anchored(commentId: String, action: () -> Unit) {
        val index = commentIndex(commentId)
        val aboveViewport = index >= 0 && listState.firstVisibleItemIndex > index
        action()
        if (aboveViewport) scope.launch { listState.animateScrollToItem(index) }
    }

    // A tap on a thread line folds or unfolds the replies of that line's owner.
    val toggleLine: (String) -> Unit = { ownerId -> anchored(ownerId) { onToggleChildren(ownerId) } }
    val lineTapLabel: (String) -> String = { ownerId ->
        val anyOpen = directChildIds(state, ownerId).any { it !in state.collapsed }
        if (anyOpen) foldReplies else unfoldReplies
    }

    PageSheet(
        title = stringResource(Res.string.vp_comments),
        subtitle = state.totalCount.takeIf { it >= 0 }?.let { Formats.compactCount(it.toLong()) },
        onClose = onClose,
        modifier = modifier
    ) {
        LazyColumn(state = listState, modifier = Modifier.fillMaxWidth().weight(1f)) {
            items(rows, key = { it.key }, contentType = { it::class }) { row ->
                Box(Modifier.animateItem()) {
                    when (row) {
                        is ThreadRow.CommentRow -> CommentItem(
                            row = row,
                            videoUrl = videoUrl,
                            lineTapLabel = lineTapLabel,
                            onToggleCollapsed = onToggleCollapsed,
                            onToggleChildren = toggleLine,
                            onToggleReplies = onToggleReplies,
                            onSeekTo = onSeekTo
                        )
                        is ThreadRow.MoreReplies -> MoreRepliesItem(row, lineTapLabel, toggleLine) {
                            onLoadMoreReplies(row.parent)
                        }
                        is ThreadRow.HideReplies -> HideRepliesItem(row, lineTapLabel, toggleLine) {
                            anchored(row.parent.id) { onToggleReplies(row.parent) }
                        }
                        is ThreadRow.Loading -> LoadingItem(row, lineTapLabel, toggleLine)
                    }
                }
            }
            if (state.nextPage != null) {
                item(key = "more") {
                    LaunchedEffect(state.comments.size) { onLoadMore() }
                    if (state.loadingMore || !state.moreFailed) {
                        LoadingItem(0)
                    } else {
                        // A page load can fail; without this the spinner would never end.
                        val colors = LocalPageColors.current
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .clickable(role = Role.Button, onClick = onLoadMore),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(stringResource(Res.string.vp_retry), color = colors.textSecondary, fontSize = 13.sp)
                        }
                    }
                }
            }
            item(key = "end") { Spacer(Modifier.height(24.dp)) }
        }
    }
}

/** Draws the lines of all ancestors through the row, plus this comment's own line under its avatar. */
private fun Modifier.threadLines(depth: Int, ownLineFrom: Dp?, color: Color): Modifier = drawBehind {
    val width = LINE_WIDTH.toPx()
    for (level in 0 until depth) {
        val x = (START + INDENT * level + AVATAR / 2).toPx()
        drawLine(color, Offset(x, 0f), Offset(x, size.height), width)
    }
    if (ownLineFrom != null) {
        val x = (START + INDENT * depth + AVATAR / 2).toPx()
        drawLine(color, Offset(x, ownLineFrom.toPx()), Offset(x, size.height), width, cap = StrokeCap.Round)
    }
}

/**
 * Wraps one row and overlays a transparent hit target on every ancestor line that runs through it,
 * so tapping a line anywhere beside a child folds that ancestor's replies (screenshot 2).
 */
@Composable
private fun ThreadRowFrame(
    lineOwners: List<String>,
    lineTapLabel: (String) -> String,
    onToggleChildren: (String) -> Unit,
    content: @Composable () -> Unit
) {
    Box(Modifier.fillMaxWidth()) {
        content()
        for ((level, ownerId) in lineOwners.withIndex()) {
            Box(Modifier.matchParentSize()) {
                Box(
                    Modifier
                        .offset(x = START + INDENT * level + AVATAR / 2 - INDENT / 2)
                        .width(INDENT)
                        .fillMaxHeight()
                        .clickable(
                            onClickLabel = lineTapLabel(ownerId),
                            role = Role.Button
                        ) { onToggleChildren(ownerId) }
                )
            }
        }
    }
}

@Composable
private fun CommentItem(
    row: ThreadRow.CommentRow,
    videoUrl: String?,
    lineTapLabel: (String) -> String,
    onToggleCollapsed: (String) -> Unit,
    onToggleChildren: (String) -> Unit,
    onToggleReplies: (Comment) -> Unit,
    onSeekTo: (Long) -> Unit
) {
    ThreadRowFrame(row.lineOwners, lineTapLabel, onToggleChildren) {
        if (row.collapsed) {
            FoldedComment(row, onToggleCollapsed)
        } else {
            OpenComment(row, videoUrl, lineTapLabel, onToggleCollapsed, onToggleChildren, onToggleReplies, onSeekTo)
        }
    }
}

@Composable
private fun OpenComment(
    row: ThreadRow.CommentRow,
    videoUrl: String?,
    lineTapLabel: (String) -> String,
    onToggleCollapsed: (String) -> Unit,
    onToggleChildren: (String) -> Unit,
    onToggleReplies: (Comment) -> Unit,
    onSeekTo: (Long) -> Unit
) {
    val colors = LocalPageColors.current
    val comment = row.comment
    val topPadding = if (row.depth == 0) 14.dp else 8.dp
    // The header is 28dp tall and the avatar is centered on it.
    val avatarTop = topPadding + 4.dp
    val collapseLabel = stringResource(Res.string.vp_collapse_reply)
    val expandedState = stringResource(Res.string.vp_expanded)

    Row(
        Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .threadLines(row.depth, if (row.hasLine) avatarTop + AVATAR + 4.dp else null, colors.threadLine)
            .padding(start = START + INDENT * row.depth)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .width(AVATAR)
                .fillMaxHeight()
                .padding(top = avatarTop)
        ) {
            Avatar(comment.authorAvatarUrl, comment.author, AVATAR)
            if (row.hasLine) {
                // Tapping the line folds the replies under this comment, not the comment itself.
                Box(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clickable(
                            onClickLabel = lineTapLabel(comment.id),
                            role = Role.Button
                        ) { onToggleChildren(comment.id) }
                )
            } else if (row.canFold) {
                Spacer(Modifier.weight(1f))
            }
            if (row.canFold) {
                Box(
                    Modifier
                        .requiredSize(32.dp)
                        .clickable(onClickLabel = collapseLabel, role = Role.Button) {
                            onToggleCollapsed(comment.id)
                        }
                ) {
                    Icon(
                        PageIcons.MinusCircle,
                        contentDescription = null,
                        tint = colors.iconSecondary,
                        modifier = Modifier.align(Alignment.Center).size(16.dp)
                    )
                }
            }
        }
        Column(
            Modifier
                .weight(1f)
                .padding(start = 8.dp, end = 16.dp, top = topPadding, bottom = 2.dp)
        ) {
            val header = Modifier
                .fillMaxWidth()
                .heightIn(min = 28.dp)
                .clip(RoundedCornerShape(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = if (row.canFold) {
                    header
                        .semantics { stateDescription = expandedState }
                        .clickable(onClickLabel = collapseLabel, role = Role.Button) {
                            onToggleCollapsed(comment.id)
                        }
                } else {
                    header
                }
            ) {
                AuthorName(comment)
                Text(
                    " · ${comment.age}",
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    maxLines = 1
                )
                Spacer(Modifier.weight(1f))
                if (comment.isPinned) {
                    Icon(PageIcons.Pin, stringResource(Res.string.vp_pinned), tint = colors.textSecondary, modifier = Modifier.size(14.dp))
                }
            }
            Text(
                rememberRichText(comment.text, comment.isHtml, videoUrl, onSeekTo),
                color = colors.textBody,
                fontFamily = LibronFontFamily,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                modifier = Modifier.padding(top = 2.dp)
            )
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(32.dp)) {
                if (comment.likes != null) {
                    Icon(PageIcons.ThumbUp, stringResource(Res.string.vp_likes), tint = colors.iconSecondary, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(comment.likes, color = colors.iconSecondary, fontSize = 12.sp)
                }
                if (comment.isHearted) {
                    Spacer(Modifier.width(12.dp))
                    Icon(PageIcons.Heart, stringResource(Res.string.vp_hearted), tint = Color(0xFFE5484D), modifier = Modifier.size(14.dp))
                }
            }
            if (row.depth == 0) {
                val toggle = row.repliesToggle
                if (toggle != null) RepliesToggleRow(toggle, comment, onToggleReplies)
            }
        }
    }
}

@Composable
private fun FoldedComment(
    row: ThreadRow.CommentRow,
    onToggleCollapsed: (String) -> Unit
) {
    val colors = LocalPageColors.current
    val comment = row.comment
    val collapsedState = stringResource(Res.string.vp_collapsed)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 36.dp)
            .threadLines(row.depth, null, colors.threadLine)
            .semantics { stateDescription = collapsedState }
            .clickable(onClickLabel = stringResource(Res.string.vp_expand_reply), role = Role.Button) {
                onToggleCollapsed(comment.id)
            }
            .padding(start = START + INDENT * row.depth, end = 16.dp)
    ) {
        Box(Modifier.width(AVATAR), contentAlignment = Alignment.Center) {
            Icon(PageIcons.PlusCircle, contentDescription = null, tint = colors.iconSecondary, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(8.dp))
        Text(
            comment.author,
            color = colors.textPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 180.dp)
        )
        Text(
            " · ${comment.age}",
            color = colors.textSecondary,
            fontSize = 12.sp,
            maxLines = 1
        )
        if (row.hiddenReplies > 0) {
            Text(
                " · " + pluralStringResource(Res.plurals.vp_replies_hidden, row.hiddenReplies, row.hiddenReplies),
                color = colors.textSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
        } else {
            Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun RepliesToggleRow(
    toggle: RepliesToggle,
    comment: Comment,
    onToggleReplies: (Comment) -> Unit
) {
    val colors = LocalPageColors.current
    when (toggle) {
        RepliesToggle.Loading -> Box(
            Modifier.heightIn(min = 40.dp).padding(start = 4.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            CircularProgressIndicator(color = colors.textSecondary, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
        }
        is RepliesToggle.View -> {
            val label = if (toggle.count <= 0) {
                stringResource(Res.string.vp_view_more_replies)
            } else {
                pluralStringResource(Res.plurals.vp_view_replies, toggle.count, toggle.count)
            }
            RepliesLink(PageIcons.Elbow, label, label) { onToggleReplies(comment) }
        }
        is RepliesToggle.Show -> {
            val label = pluralStringResource(Res.plurals.vp_show_replies, toggle.count, toggle.count)
            RepliesLink(PageIcons.ChevronDown, label, label) { onToggleReplies(comment) }
        }
        RepliesToggle.Open -> Unit
    }
}

@Composable
private fun MoreRepliesItem(
    row: ThreadRow.MoreReplies,
    lineTapLabel: (String) -> String,
    onToggleChildren: (String) -> Unit,
    onClick: () -> Unit
) {
    val colors = LocalPageColors.current
    ThreadRowFrame(row.lineOwners, lineTapLabel, onToggleChildren) {
        Row(
            Modifier
                .fillMaxWidth()
                .threadLines(row.depth, null, colors.threadLine)
                .padding(start = START + INDENT * row.depth, end = 16.dp)
        ) {
            val label = stringResource(Res.string.vp_view_more_replies)
            RepliesLink(PageIcons.Elbow, label, label, onClick)
        }
    }
}

@Composable
private fun HideRepliesItem(
    row: ThreadRow.HideReplies,
    lineTapLabel: (String) -> String,
    onToggleChildren: (String) -> Unit,
    onClick: () -> Unit
) {
    val colors = LocalPageColors.current
    ThreadRowFrame(row.lineOwners, lineTapLabel, onToggleChildren) {
        Row(
            Modifier
                .fillMaxWidth()
                .threadLines(row.depth, null, colors.threadLine)
                .padding(start = START + INDENT * row.depth, end = 16.dp)
        ) {
            val label = stringResource(Res.string.vp_hide_replies)
            RepliesLink(PageIcons.ChevronUp, label, label, onClick)
        }
    }
}

@Composable
private fun RepliesLink(
    icon: ImageVector,
    label: String,
    onClickLabel: String,
    onClick: () -> Unit
) {
    val colors = LocalPageColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClickLabel = onClickLabel, role = Role.Button, onClick = onClick)
            .padding(horizontal = 4.dp)
    ) {
        Icon(icon, contentDescription = null, tint = colors.link, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, color = colors.link, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun AuthorName(comment: Comment) {
    val colors = LocalPageColors.current
    val modifier = if (comment.isByUploader) {
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(colors.chip)
            .padding(horizontal = 6.dp, vertical = 1.dp)
    } else {
        Modifier
    }
    Text(
        comment.author,
        color = colors.textPrimary,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.widthIn(max = 180.dp)
    )
}

@Composable
private fun LoadingItem(
    row: ThreadRow.Loading,
    lineTapLabel: (String) -> String,
    onToggleChildren: (String) -> Unit
) {
    val colors = LocalPageColors.current
    ThreadRowFrame(row.lineOwners, lineTapLabel, onToggleChildren) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(48.dp)
                .threadLines(row.depth, null, colors.threadLine),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(color = colors.textSecondary, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun LoadingItem(depth: Int) {
    val colors = LocalPageColors.current
    Box(
        Modifier
            .fillMaxWidth()
            .height(48.dp)
            .threadLines(depth, null, colors.threadLine),
        contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator(color = colors.textSecondary, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
    }
}
