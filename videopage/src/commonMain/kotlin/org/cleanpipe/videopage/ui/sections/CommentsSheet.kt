package org.cleanpipe.videopage.ui.sections

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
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
import org.cleanpipe.videopage.data.Comment
import org.cleanpipe.videopage.data.Formats
import org.cleanpipe.videopage.resources.Res
import org.cleanpipe.videopage.resources.vp_collapse_reply
import org.cleanpipe.videopage.resources.vp_collapsed
import org.cleanpipe.videopage.resources.vp_comments
import org.cleanpipe.videopage.resources.vp_creator_replied
import org.cleanpipe.videopage.resources.vp_edited
import org.cleanpipe.videopage.resources.vp_expand_reply
import org.cleanpipe.videopage.resources.vp_expanded
import org.cleanpipe.videopage.resources.vp_fold_replies
import org.cleanpipe.videopage.resources.vp_hearted
import org.cleanpipe.videopage.resources.vp_hide_replies
import org.cleanpipe.videopage.resources.vp_likes
import org.cleanpipe.videopage.resources.vp_pinned
import org.cleanpipe.videopage.resources.vp_plus_replies
import org.cleanpipe.videopage.resources.vp_read_more
import org.cleanpipe.videopage.resources.vp_retry
import org.cleanpipe.videopage.resources.vp_show_less
import org.cleanpipe.videopage.resources.vp_show_replies
import org.cleanpipe.videopage.resources.vp_unfold_replies
import org.cleanpipe.videopage.resources.vp_verified
import org.cleanpipe.videopage.resources.vp_view_more_replies
import org.cleanpipe.videopage.resources.vp_view_replies
import org.cleanpipe.videopage.ui.CommentsUi
import org.cleanpipe.videopage.ui.components.Avatar
import org.cleanpipe.videopage.ui.components.rememberRichText
import org.cleanpipe.videopage.ui.directChildIds
import org.cleanpipe.videopage.ui.theme.LocalPageColors
import org.cleanpipe.videopage.ui.theme.PageIcons
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

// Branched thread geometry (YouTube's Reddit-inspired layout):
// Top-level comments have a larger 28dp avatar; nested replies use a 20dp avatar placed a fixed
// BRANCH_SPAN to the right of their parent's vertical trunk so every curved elbow has identical
// radius and proportions regardless of depth.
private val START = 14.dp
private val AVATAR_ROOT = 28.dp
private val AVATAR_REPLY = 20.dp
private val BRANCH_SPAN = 12.dp
private val LINE_WIDTH = 1.5.dp
private val ELBOW_RADIUS = 8.dp
private val ELBOW_END_GAP = 2.dp
private val LINE_HIT_WIDTH = 20.dp
private const val COLLAPSED_MAX_LINES = 6

private fun avatarSize(depth: Int): Dp = if (depth == 0) AVATAR_ROOT else AVATAR_REPLY

private fun avatarStart(depth: Int): Dp {
    if (depth <= 0) return START
    val step = BRANCH_SPAN + AVATAR_REPLY / 2
    return START + AVATAR_ROOT / 2 + BRANCH_SPAN + step * (depth - 1)
}

private fun trunkX(level: Int): Dp = avatarStart(level) + avatarSize(level) / 2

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

    // Tapping a branch trunk folds or unfolds the direct replies of that line's owner.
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
                        RootLoadingItem()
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
                            Text(
                                stringResource(Res.string.vp_retry),
                                color = colors.textSecondary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
            item(key = "end") { Spacer(Modifier.height(24.dp)) }
        }
    }
}

/**
 * Draws YouTube/Reddit-style branched thread connectors behind a row:
 * - Active outer ancestor trunks (`ancestorContinues[level] == true`) pass straight through.
 * - The immediate parent's trunk (`level = depth - 1`) curves via a rounded elbow into this row's
 *   avatar/action center (`branchY`, or vertical midpoint when `null`), and continues downward only
 *   when `ancestorContinues.last()` is `true`—terminating cleanly on the last sibling or footer.
 * - When this row itself has open children (`ownLineFrom != null`), starts its own vertical trunk
 *   beneath its avatar.
 */
private fun Modifier.branchConnectors(
    depth: Int,
    ancestorContinues: List<Boolean>,
    branchY: Dp?,
    ownLineFrom: Dp?,
    color: Color
): Modifier = drawBehind {
    val strokePx = LINE_WIDTH.toPx()

    // 1. Pass-through trunks for outer ancestors that still have siblings/footers below.
    for (level in 0 until (depth - 1).coerceAtLeast(0)) {
        if (ancestorContinues.getOrElse(level) { false }) {
            val x = trunkX(level).toPx()
            drawLine(
                color = color,
                start = Offset(x, 0f),
                end = Offset(x, size.height),
                strokeWidth = strokePx,
                cap = StrokeCap.Butt
            )
        }
    }

    // 2. Curved elbow from the immediate parent's trunk into this row's leading visual.
    if (depth > 0) {
        val parentX = trunkX(depth - 1).toPx()
        val targetEndX = (avatarStart(depth) - ELBOW_END_GAP).toPx()
        val y = (branchY?.toPx() ?: (size.height / 2f)).coerceIn(0f, size.height)
        val radius = ELBOW_RADIUS.toPx()
            .coerceAtMost(y)
            .coerceAtMost((targetEndX - parentX).coerceAtLeast(0f))
        val curveStartY = (y - radius).coerceAtLeast(0f)

        val elbow = Path().apply {
            moveTo(parentX, 0f)
            lineTo(parentX, curveStartY)
            quadraticTo(parentX, y, parentX + radius, y)
            lineTo(targetEndX, y)
        }
        drawPath(
            path = elbow,
            color = color,
            style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        // Continue the immediate parent's vertical trunk below the curve only if more siblings follow.
        if (ancestorContinues.getOrElse(depth - 1) { false }) {
            drawLine(
                color = color,
                start = Offset(parentX, curveStartY),
                end = Offset(parentX, size.height),
                strokeWidth = strokePx,
                cap = StrokeCap.Butt
            )
        }
    }

    // 3. This comment's own vertical trunk leading down into its first child.
    if (ownLineFrom != null) {
        val x = trunkX(depth).toPx()
        val startY = ownLineFrom.toPx().coerceAtMost(size.height)
        drawLine(
            color = color,
            start = Offset(x, startY),
            end = Offset(x, size.height),
            strokeWidth = strokePx,
            cap = StrokeCap.Round
        )
    }
}

/**
 * Overlays accessible hit targets strictly on visible ancestor trunks so tapping any branch line
 * beside a nested reply collapses or expands that ancestor's branch, with zero ghost hit areas
 * where a terminated branch no longer draws a line.
 */
@Composable
private fun ThreadRowFrame(
    lineOwners: List<String>,
    ancestorContinues: List<Boolean>,
    lineTapLabel: (String) -> String,
    onToggleChildren: (String) -> Unit,
    content: @Composable () -> Unit
) {
    Box(Modifier.fillMaxWidth()) {
        content()
        val lastLevel = lineOwners.lastIndex
        for ((level, ownerId) in lineOwners.withIndex()) {
            val isDrawn = level == lastLevel || ancestorContinues.getOrElse(level) { false }
            if (!isDrawn) continue
            Box(Modifier.matchParentSize()) {
                Box(
                    Modifier
                        .offset(x = trunkX(level) - LINE_HIT_WIDTH / 2)
                        .width(LINE_HIT_WIDTH)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(4.dp))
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
    val colors = LocalPageColors.current
    Column(Modifier.fillMaxWidth()) {
        if (row.showTopDivider) {
            HorizontalDivider(
                thickness = 0.5.dp,
                color = colors.divider.copy(alpha = 0.65f),
                modifier = Modifier.padding(top = 4.dp)
            )
        }
        ThreadRowFrame(row.lineOwners, row.ancestorContinues, lineTapLabel, onToggleChildren) {
            if (row.collapsed) {
                FoldedComment(row, onToggleCollapsed)
            } else {
                OpenComment(
                    row = row,
                    videoUrl = videoUrl,
                    lineTapLabel = lineTapLabel,
                    onToggleCollapsed = onToggleCollapsed,
                    onToggleChildren = onToggleChildren,
                    onToggleReplies = onToggleReplies,
                    onSeekTo = onSeekTo
                )
            }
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
    val isRoot = row.depth == 0
    val avatar = avatarSize(row.depth)
    val topPadding = if (isRoot) 14.dp else 8.dp
    val avatarTop = if (isRoot) topPadding else topPadding + 2.dp
    val branchCenterY = avatarTop + avatar / 2
    val ownTrunkFrom = if (row.hasLine) avatarTop + avatar + 4.dp else null
    val collapseLabel = stringResource(Res.string.vp_collapse_reply)
    val expandedState = stringResource(Res.string.vp_expanded)

    var bodyExpanded by remember(comment.id) { mutableStateOf(false) }
    var canExpandBody by remember(comment.id) { mutableStateOf(false) }

    Row(
        Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .branchConnectors(
                depth = row.depth,
                ancestorContinues = row.ancestorContinues,
                branchY = branchCenterY,
                ownLineFrom = ownTrunkFrom,
                color = colors.threadLine
            )
            .padding(start = avatarStart(row.depth))
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .width(avatar)
                .fillMaxHeight()
                .padding(top = avatarTop)
        ) {
            Box(
                modifier = if (row.canFold) {
                    Modifier
                        .clip(CircleShape)
                        .clickable(onClickLabel = collapseLabel, role = Role.Button) {
                            onToggleCollapsed(comment.id)
                        }
                } else {
                    Modifier
                }
            ) {
                Avatar(comment.authorAvatarUrl, comment.author, avatar)
            }
            if (row.hasLine) {
                // Tapping this comment's own trunk folds/unfolds its direct replies.
                Box(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(4.dp))
                        .clickable(
                            onClickLabel = lineTapLabel(comment.id),
                            role = Role.Button
                        ) { onToggleChildren(comment.id) }
                )
            }
        }
        Column(
            Modifier
                .weight(1f)
                .padding(start = 10.dp, end = 16.dp, top = topPadding, bottom = if (isRoot) 6.dp else 4.dp)
        ) {
            if (comment.isPinned) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(bottom = 3.dp)
                ) {
                    Icon(
                        PageIcons.Pin,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        stringResource(Res.string.vp_pinned),
                        color = colors.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            val headerModifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 24.dp)
                .clip(RoundedCornerShape(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = if (row.canFold) {
                    headerModifier
                        .semantics { stateDescription = expandedState }
                        .clickable(onClickLabel = collapseLabel, role = Role.Button) {
                            onToggleCollapsed(comment.id)
                        }
                } else {
                    headerModifier
                }
            ) {
                AuthorBadge(comment)
                val showEditedTag = comment.isEdited && !comment.age.contains("edited", ignoreCase = true)
                val ageText = if (comment.age.isNotEmpty()) " · ${comment.age}" else ""
                if (ageText.isNotEmpty()) {
                    Text(
                        ageText,
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (showEditedTag) {
                    Spacer(Modifier.width(4.dp))
                    Text(
                        stringResource(Res.string.vp_edited),
                        color = colors.textSecondary,
                        fontSize = 11.sp,
                        maxLines = 1
                    )
                }
            }

            Text(
                text = rememberRichText(comment.text, comment.isHtml, videoUrl, onSeekTo),
                color = colors.textBody,
                fontFamily = LibronFontFamily,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                maxLines = if (bodyExpanded) Int.MAX_VALUE else COLLAPSED_MAX_LINES,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { result ->
                    if (!bodyExpanded && result.hasVisualOverflow) canExpandBody = true
                },
                modifier = Modifier.padding(top = 2.dp)
            )

            if (canExpandBody) {
                Text(
                    text = stringResource(if (bodyExpanded) Res.string.vp_show_less else Res.string.vp_read_more),
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .padding(top = 3.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(role = Role.Button) { bodyExpanded = !bodyExpanded }
                        .padding(vertical = 2.dp, horizontal = 2.dp)
                )
            }

            if (comment.likes != null || comment.isHearted) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                ) {
                    if (comment.likes != null) {
                        Icon(
                            PageIcons.ThumbUp,
                            stringResource(Res.string.vp_likes),
                            tint = colors.iconSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(comment.likes, color = colors.iconSecondary, fontSize = 12.sp)
                    }
                    if (comment.isHearted) {
                        if (comment.likes != null) Spacer(Modifier.width(12.dp))
                        Icon(
                            PageIcons.Heart,
                            stringResource(Res.string.vp_hearted),
                            tint = Color(0xFFE5484D),
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }

            val toggle = row.repliesToggle
            if (toggle != null) {
                RepliesToggleRow(
                    toggle = toggle,
                    comment = comment,
                    onToggleReplies = onToggleReplies
                )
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
    val avatar = avatarSize(row.depth)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 38.dp)
            .branchConnectors(
                depth = row.depth,
                ancestorContinues = row.ancestorContinues,
                branchY = null,
                ownLineFrom = null,
                color = colors.threadLine
            )
            .semantics { stateDescription = collapsedState }
            .clickable(onClickLabel = stringResource(Res.string.vp_expand_reply), role = Role.Button) {
                onToggleCollapsed(comment.id)
            }
            .padding(start = avatarStart(row.depth), end = 16.dp, top = 4.dp, bottom = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(avatar)
                .clip(CircleShape)
                .background(colors.chip),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                PageIcons.PlusCircle,
                contentDescription = null,
                tint = colors.link,
                modifier = Modifier.size(14.dp)
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            comment.author,
            color = colors.textPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 150.dp)
        )
        if (comment.age.isNotEmpty()) {
            Text(
                " · ${comment.age}",
                color = colors.textSecondary,
                fontSize = 12.sp,
                maxLines = 1
            )
        }
        if (row.hiddenReplies > 0) {
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.chip)
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            ) {
                Text(
                    pluralStringResource(Res.plurals.vp_plus_replies, row.hiddenReplies, row.hiddenReplies),
                    color = colors.link,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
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
            Modifier.heightIn(min = 34.dp).padding(start = 4.dp, top = 4.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            CircularProgressIndicator(
                color = colors.textSecondary,
                strokeWidth = 2.dp,
                modifier = Modifier.size(16.dp)
            )
        }
        is RepliesToggle.View -> {
            val label = if (toggle.count <= 0) {
                stringResource(Res.string.vp_view_more_replies)
            } else {
                pluralStringResource(Res.plurals.vp_view_replies, toggle.count, toggle.count)
            }
            RepliesPillButton(
                icon = PageIcons.ChevronDown,
                label = label,
                showCreatorReplied = comment.hasCreatorReply,
                onClick = { onToggleReplies(comment) }
            )
        }
        is RepliesToggle.Show -> {
            val label = pluralStringResource(Res.plurals.vp_show_replies, toggle.count, toggle.count)
            RepliesPillButton(
                icon = PageIcons.ChevronDown,
                label = label,
                showCreatorReplied = comment.hasCreatorReply,
                onClick = { onToggleReplies(comment) }
            )
        }
        RepliesToggle.Open -> Unit
    }
}

@Composable
private fun RepliesPillButton(
    icon: ImageVector,
    label: String,
    showCreatorReplied: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalPageColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier
            .padding(top = 4.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(colors.link.copy(alpha = if (colors.isDark) 0.12f else 0.10f))
            .clickable(onClickLabel = label, role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Icon(icon, contentDescription = null, tint = colors.link, modifier = Modifier.size(14.dp))
        Text(label, color = colors.link, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        if (showCreatorReplied) {
            Text(
                "· ${stringResource(Res.string.vp_creator_replied)}",
                color = colors.textSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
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
    val label = stringResource(if (row.failed) Res.string.vp_retry else Res.string.vp_view_more_replies)
    ThreadRowFrame(row.lineOwners, row.ancestorContinues, lineTapLabel, onToggleChildren) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 36.dp)
                .branchConnectors(
                    depth = row.depth,
                    ancestorContinues = row.ancestorContinues,
                    branchY = null,
                    ownLineFrom = null,
                    color = colors.threadLine
                )
                .padding(start = avatarStart(row.depth), end = 16.dp)
        ) {
            BranchActionLink(
                icon = if (row.failed) PageIcons.Retry else PageIcons.ChevronDown,
                label = label,
                onClick = onClick
            )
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
    val label = stringResource(Res.string.vp_hide_replies)
    ThreadRowFrame(row.lineOwners, row.ancestorContinues, lineTapLabel, onToggleChildren) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 38.dp)
                .branchConnectors(
                    depth = row.depth,
                    ancestorContinues = row.ancestorContinues,
                    branchY = null,
                    ownLineFrom = null,
                    color = colors.threadLine
                )
                .padding(start = avatarStart(row.depth), end = 16.dp)
        ) {
            BranchActionLink(PageIcons.ChevronUp, label, onClick)
        }
    }
}

@Composable
private fun BranchActionLink(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    val colors = LocalPageColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .heightIn(min = 32.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClickLabel = label, role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Icon(icon, contentDescription = null, tint = colors.link, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(5.dp))
        Text(label, color = colors.link, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun AuthorBadge(comment: Comment) {
    val colors = LocalPageColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = if (comment.isByUploader) {
            Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(colors.chip)
                .padding(horizontal = 7.dp, vertical = 1.5.dp)
        } else {
            Modifier
        }
    ) {
        Text(
            comment.author,
            color = colors.textPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 176.dp)
        )
        if (comment.isVerified) {
            Spacer(Modifier.width(3.dp))
            Icon(
                PageIcons.Verified,
                contentDescription = stringResource(Res.string.vp_verified),
                tint = colors.textSecondary,
                modifier = Modifier.size(12.dp)
            )
        }
    }
}

@Composable
private fun LoadingItem(
    row: ThreadRow.Loading,
    lineTapLabel: (String) -> String,
    onToggleChildren: (String) -> Unit
) {
    val colors = LocalPageColors.current
    ThreadRowFrame(row.lineOwners, row.ancestorContinues, lineTapLabel, onToggleChildren) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .branchConnectors(
                    depth = row.depth,
                    ancestorContinues = row.ancestorContinues,
                    branchY = null,
                    ownLineFrom = null,
                    color = colors.threadLine
                )
                .padding(start = avatarStart(row.depth) + 8.dp)
        ) {
            CircularProgressIndicator(
                color = colors.textSecondary,
                strokeWidth = 2.dp,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun RootLoadingItem() {
    val colors = LocalPageColors.current
    Box(
        Modifier
            .fillMaxWidth()
            .height(48.dp),
        contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator(
            color = colors.textSecondary,
            strokeWidth = 2.dp,
            modifier = Modifier.size(20.dp)
        )
    }
}
