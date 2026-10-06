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
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.cleanpipe.videopage.R
import org.cleanpipe.videopage.data.Comment
import org.cleanpipe.videopage.data.CommentNode
import org.cleanpipe.videopage.data.Formats
import org.cleanpipe.videopage.ui.CommentsUi
import org.cleanpipe.videopage.ui.components.Avatar
import org.cleanpipe.videopage.ui.components.rememberRichText
import org.cleanpipe.videopage.ui.theme.LocalPageColors
import org.cleanpipe.videopage.ui.theme.PageIcons

// Geometry of the thread lines: every level is indented by INDENT, and a level's line runs under
// the center of that level's avatar.
private val START = 12.dp
private val INDENT = 18.dp
private val AVATAR = 20.dp
private val LINE_WIDTH = 2.dp

private sealed interface ThreadRow {
    val key: String
    val depth: Int

    data class CommentRow(
        val comment: Comment,
        override val depth: Int,
        val hasLine: Boolean,
        val collapsed: Boolean,
        val hiddenReplies: Int
    ) : ThreadRow {
        override val key get() = "c:${comment.id}"
    }

    /** "View 12 replies" / "View more replies" under [parent]. */
    data class RepliesButton(val parent: Comment, val count: Int, val more: Boolean) : ThreadRow {
        override val key get() = "r:${parent.id}"
        override val depth get() = 1
    }

    data class Loading(override val key: String, override val depth: Int) : ThreadRow
}

private fun buildRows(state: CommentsUi): List<ThreadRow> = buildList {
    fun countAll(nodes: List<CommentNode>): Int = nodes.sumOf { 1 + countAll(it.children) }

    fun addNodes(nodes: List<CommentNode>, depth: Int) {
        for (node in nodes) {
            val collapsed = node.comment.id in state.collapsed
            add(
                ThreadRow.CommentRow(
                    node.comment,
                    depth,
                    hasLine = node.children.isNotEmpty() && !collapsed,
                    collapsed = collapsed,
                    hiddenReplies = countAll(node.children)
                )
            )
            if (!collapsed) addNodes(node.children, depth + 1)
        }
    }

    for (comment in state.comments) {
        val replies = state.replies[comment.id]
        val loadedCount = replies?.items?.size ?: 0
        val hasReplies = comment.replyCount > 0 || comment.repliesPage != null || loadedCount > 0
        val collapsed = comment.id in state.collapsed
        add(
            ThreadRow.CommentRow(
                comment,
                0,
                hasLine = hasReplies && !collapsed,
                collapsed = collapsed,
                hiddenReplies = maxOf(comment.replyCount, loadedCount)
            )
        )
        if (collapsed || !hasReplies) continue

        if (replies != null) addNodes(replies.threads, 1)
        when {
            replies?.loading == true -> add(ThreadRow.Loading("l:${comment.id}", 1))
            replies == null -> add(ThreadRow.RepliesButton(comment, comment.replyCount, more = false))
            replies.nextPage != null || replies.failed ->
                add(ThreadRow.RepliesButton(comment, comment.replyCount - loadedCount, more = loadedCount > 0))
        }
    }
}

@Composable
internal fun CommentsSheet(
    state: CommentsUi,
    videoUrl: String?,
    onClose: () -> Unit,
    onLoadMore: () -> Unit,
    onLoadReplies: (Comment) -> Unit,
    onToggleCollapsed: (String) -> Unit,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val rows = remember(state) { buildRows(state) }
    val listState = rememberLazyListState()
    PageSheet(
        title = stringResource(R.string.vp_comments),
        subtitle = state.totalCount.takeIf { it >= 0 }?.let { Formats.compactCount(it.toLong()) },
        onClose = onClose,
        modifier = modifier
    ) {
        LazyColumn(state = listState, modifier = Modifier.fillMaxWidth().weight(1f)) {
            items(rows, key = { it.key }, contentType = { it::class }) { row ->
                when (row) {
                    is ThreadRow.CommentRow -> CommentItem(row, videoUrl, onToggleCollapsed, onSeekTo)
                    is ThreadRow.RepliesButton -> RepliesButtonItem(row) { onLoadReplies(row.parent) }
                    is ThreadRow.Loading -> LoadingItem(row.depth)
                }
            }
            if (state.nextPage != null) {
                item(key = "more") {
                    LaunchedEffect(state.comments.size) { onLoadMore() }
                    LoadingItem(0)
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

@Composable
private fun CommentItem(
    row: ThreadRow.CommentRow,
    videoUrl: String?,
    onToggleCollapsed: (String) -> Unit,
    onSeekTo: (Long) -> Unit
) {
    val colors = LocalPageColors.current
    val comment = row.comment
    val topPadding = if (row.depth == 0) 14.dp else 8.dp
    // The header is 28dp tall and the avatar is centered on it.
    val avatarTop = topPadding + 4.dp
    val toggleLabel = stringResource(if (row.collapsed) R.string.vp_expand_thread else R.string.vp_collapse_thread)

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
                // Tapping the thread line folds the branch, like on Reddit.
                Box(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clickable(onClickLabel = toggleLabel, role = Role.Button) { onToggleCollapsed(comment.id) }
                )
            }
        }
        Column(
            Modifier
                .weight(1f)
                .padding(start = 8.dp, end = 16.dp, top = topPadding, bottom = 2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 28.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClickLabel = toggleLabel, role = Role.Button) { onToggleCollapsed(comment.id) }
            ) {
                AuthorName(comment)
                Text(
                    " · ${comment.age}" + if (row.collapsed && row.hiddenReplies > 0) " · " else "",
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    maxLines = 1
                )
                if (row.collapsed && row.hiddenReplies > 0) {
                    Text(
                        pluralStringResource(R.plurals.vp_replies_hidden, row.hiddenReplies, row.hiddenReplies),
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
                Spacer(Modifier.weight(1f))
                if (comment.isPinned) {
                    Icon(PageIcons.Pin, stringResource(R.string.vp_pinned), tint = colors.textSecondary, modifier = Modifier.size(14.dp))
                }
                if (row.collapsed) {
                    Icon(PageIcons.PlusCircle, null, tint = colors.textSecondary, modifier = Modifier.padding(start = 6.dp).size(16.dp))
                }
            }
            if (!row.collapsed) {
                Text(
                    rememberRichText(comment.text, comment.isHtml, videoUrl, onSeekTo),
                    color = colors.textBody,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    modifier = Modifier.padding(top = 2.dp)
                )
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(32.dp)) {
                    if (comment.likes != null) {
                        Icon(PageIcons.ThumbUp, stringResource(R.string.vp_likes), tint = colors.iconSecondary, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(comment.likes, color = colors.iconSecondary, fontSize = 12.sp)
                    }
                    if (comment.isHearted) {
                        Spacer(Modifier.width(12.dp))
                        Icon(PageIcons.Heart, stringResource(R.string.vp_hearted), tint = Color(0xFFE5484D), modifier = Modifier.size(14.dp))
                    }
                }
            }
        }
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
private fun RepliesButtonItem(row: ThreadRow.RepliesButton, onClick: () -> Unit) {
    val colors = LocalPageColors.current
    val label = when {
        row.more || row.count <= 0 -> stringResource(R.string.vp_view_more_replies)
        else -> pluralStringResource(R.plurals.vp_view_replies, row.count, row.count)
    }
    Row(
        Modifier
            .fillMaxWidth()
            .threadLines(row.depth, null, colors.threadLine)
            .padding(start = START + INDENT * row.depth, end = 16.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .heightIn(min = 40.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 4.dp)
        ) {
            Icon(PageIcons.Elbow, null, tint = colors.link, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, color = colors.link, fontSize = 12.sp, fontWeight = FontWeight.Bold)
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
