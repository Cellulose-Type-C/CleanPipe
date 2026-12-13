package org.cleanpipe.videopage.ui.sections

import org.cleanpipe.videopage.data.Comment
import org.cleanpipe.videopage.data.CommentNode
import org.cleanpipe.videopage.ui.CommentsUi

internal sealed interface ThreadRow {
    val key: String
    val depth: Int

    /** Ids of the ancestors whose branch columns precede this row; index = level (0 = top-level). */
    val lineOwners: List<String>

    /**
     * For each ancestor column `0 until depth`, whether that ancestor's vertical trunk continues
     * below this row (to a subsequent sibling or footer row). When `ancestorContinues.last()` is
     * `false`, the immediate parent's trunk curves into this row and terminates cleanly.
     */
    val ancestorContinues: List<Boolean>

    data class CommentRow(
        val comment: Comment,
        override val depth: Int,
        override val lineOwners: List<String>,
        override val ancestorContinues: List<Boolean>,
        /** This comment has visible child or footer rows below, so its own trunk starts under its avatar. */
        val hasLine: Boolean,
        /** Folded to one compact branch row (never true at depth 0). */
        val collapsed: Boolean,
        /** Descendant replies hidden inside a folded comment. */
        val hiddenReplies: Int,
        /** Can be folded individually (true for replies at depth >= 1). */
        val canFold: Boolean,
        /** Reply toggle under this comment (top-level comments, or nested replies with native sub-threads). */
        val repliesToggle: RepliesToggle?,
        /** Subtle top divider separating distinct top-level comment threads. */
        val showTopDivider: Boolean = false
    ) : ThreadRow {
        override val key get() = "c:${comment.id}"
    }

    /** "View more replies": loads the next page of replies under [parent]. */
    data class MoreReplies(
        val parent: Comment,
        override val depth: Int = 1,
        override val lineOwners: List<String> = listOf(parent.id),
        override val ancestorContinues: List<Boolean> = listOf(true),
        val failed: Boolean = false
    ) : ThreadRow {
        override val key get() = "m:${parent.id}"
    }

    /** "Hide replies" at the end of an open thread. */
    data class HideReplies(
        val parent: Comment,
        override val depth: Int = 1,
        override val lineOwners: List<String> = listOf(parent.id),
        override val ancestorContinues: List<Boolean> = listOf(false)
    ) : ThreadRow {
        override val key get() = "h:${parent.id}"
    }

    data class Loading(
        override val key: String,
        override val depth: Int,
        override val lineOwners: List<String>,
        override val ancestorContinues: List<Boolean>
    ) : ThreadRow
}

internal sealed interface RepliesToggle {
    /** Not loaded yet. */
    data class View(val count: Int) : RepliesToggle
    data object Loading : RepliesToggle
    /** Loaded, hidden. */
    data class Show(val count: Int) : RepliesToggle
    /** Visible: replies are expanded underneath with "Hide replies" at the end. */
    data object Open : RepliesToggle
}

internal fun buildRows(state: CommentsUi): List<ThreadRow> = buildList {
    fun toggleFor(comment: Comment, isTopLevel: Boolean): RepliesToggle? {
        val replies = state.replies[comment.id]
        val loadedCount = replies?.items?.size ?: 0
        val hasRemoteReplies = comment.repliesPage != null || loadedCount > 0 || (isTopLevel && comment.replyCount > 0)
        if (!hasRemoteReplies) return null
        val hidden = comment.id in state.hiddenThreads
        return when {
            replies?.loading == true && loadedCount == 0 -> RepliesToggle.Loading
            replies == null || loadedCount == 0 -> RepliesToggle.View(comment.replyCount)
            hidden -> RepliesToggle.Show(maxOf(comment.replyCount, loadedCount))
            else -> RepliesToggle.Open
        }
    }

    fun combinedChildren(node: CommentNode): List<CommentNode> {
        val nested = state.replies[node.comment.id]?.takeIf { node.comment.id !in state.hiddenThreads }
            ?.threads.orEmpty()
        if (nested.isEmpty()) return node.children
        val seen = node.children.mapTo(HashSet()) { it.comment.id }
        return node.children + nested.filter { it.comment.id !in seen }
    }

    fun countAll(nodes: List<CommentNode>): Int = nodes.sumOf { 1 + countAll(combinedChildren(it)) }

    fun addNodes(
        nodes: List<CommentNode>,
        depth: Int,
        lineOwners: List<String>,
        outerContinues: List<Boolean>,
        hasParentFooter: Boolean
    ) {
        for ((index, node) in nodes.withIndex()) {
            val hasNextUnderParent = index < nodes.lastIndex || hasParentFooter
            val rowContinues = outerContinues + hasNextUnderParent
            val collapsed = node.comment.id in state.collapsed

            val nestedReplies = state.replies[node.comment.id]
            val nestedToggle = toggleFor(node.comment, isTopLevel = false)
            val nestedOpen = nestedToggle == RepliesToggle.Open
            val visibleChildren = combinedChildren(node)
            val hasNestedLoadingOrMore = nestedOpen && (
                nestedReplies?.loading == true ||
                    nestedReplies?.nextPage != null ||
                    nestedReplies?.failed == true
                )
            val hasNestedHide = nestedOpen && nestedReplies?.items?.isNotEmpty() == true
            val hasChildFooter = hasNestedLoadingOrMore || hasNestedHide
            val hasOpenChildren = !collapsed && (visibleChildren.isNotEmpty() || hasChildFooter)

            add(
                ThreadRow.CommentRow(
                    comment = node.comment,
                    depth = depth,
                    lineOwners = lineOwners,
                    ancestorContinues = rowContinues,
                    hasLine = hasOpenChildren,
                    collapsed = collapsed,
                    hiddenReplies = countAll(visibleChildren),
                    canFold = true,
                    repliesToggle = if (collapsed) null else nestedToggle
                )
            )

            if (hasOpenChildren) {
                val childOwners = lineOwners + node.comment.id
                addNodes(
                    nodes = visibleChildren,
                    depth = depth + 1,
                    lineOwners = childOwners,
                    outerContinues = rowContinues,
                    hasParentFooter = hasChildFooter
                )
                if (nestedOpen) {
                    when {
                        nestedReplies?.loading == true -> add(
                            ThreadRow.Loading(
                                key = "l:${node.comment.id}",
                                depth = depth + 1,
                                lineOwners = childOwners,
                                ancestorContinues = rowContinues + hasNestedHide
                            )
                        )
                        nestedReplies?.nextPage != null || nestedReplies?.failed == true -> add(
                            ThreadRow.MoreReplies(
                                parent = node.comment,
                                depth = depth + 1,
                                lineOwners = childOwners,
                                ancestorContinues = rowContinues + hasNestedHide,
                                failed = nestedReplies.failed
                            )
                        )
                    }
                    if (hasNestedHide) {
                        add(
                            ThreadRow.HideReplies(
                                parent = node.comment,
                                depth = depth + 1,
                                lineOwners = childOwners,
                                ancestorContinues = rowContinues + false
                            )
                        )
                    }
                }
            }
        }
    }

    for ((topIndex, comment) in state.comments.withIndex()) {
        val replies = state.replies[comment.id]
        val loadedCount = replies?.items?.size ?: 0
        val toggle = toggleFor(comment, isTopLevel = true)
        val isOpen = toggle == RepliesToggle.Open

        add(
            ThreadRow.CommentRow(
                comment = comment,
                depth = 0,
                lineOwners = emptyList(),
                ancestorContinues = emptyList(),
                hasLine = isOpen,
                collapsed = false,
                hiddenReplies = maxOf(comment.replyCount, loadedCount),
                canFold = false,
                repliesToggle = toggle,
                showTopDivider = topIndex > 0
            )
        )
        if (!isOpen) continue

        val owners = listOf(comment.id)
        addNodes(
            nodes = replies?.threads.orEmpty(),
            depth = 1,
            lineOwners = owners,
            outerContinues = emptyList(),
            hasParentFooter = true
        )
        when {
            replies?.loading == true -> add(
                ThreadRow.Loading(
                    key = "l:${comment.id}",
                    depth = 1,
                    lineOwners = owners,
                    ancestorContinues = listOf(true)
                )
            )
            replies?.nextPage != null || replies?.failed == true -> add(
                ThreadRow.MoreReplies(
                    parent = comment,
                    depth = 1,
                    lineOwners = owners,
                    ancestorContinues = listOf(true),
                    failed = replies.failed
                )
            )
        }
        add(
            ThreadRow.HideReplies(
                parent = comment,
                depth = 1,
                lineOwners = owners,
                ancestorContinues = listOf(false)
            )
        )
    }
}
