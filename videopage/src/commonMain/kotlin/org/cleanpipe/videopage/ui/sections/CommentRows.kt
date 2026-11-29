package org.cleanpipe.videopage.ui.sections

import org.cleanpipe.videopage.data.Comment
import org.cleanpipe.videopage.data.CommentNode
import org.cleanpipe.videopage.ui.CommentsUi

internal sealed interface ThreadRow {
    val key: String
    val depth: Int

    /** Ids of the comments whose lines pass through this row; index = level (0 = top-level). */
    val lineOwners: List<String>

    data class CommentRow(
        val comment: Comment,
        override val depth: Int,
        override val lineOwners: List<String>,
        /** This comment has open replies below, so its own line starts under its avatar. */
        val hasLine: Boolean,
        /** Folded to one header line (never true at depth 0). */
        val collapsed: Boolean,
        /** Replies hidden inside a folded comment, for "N replies hidden". */
        val hiddenReplies: Int,
        /** Shows ⊖ / ⊕ (false at depth 0). */
        val canFold: Boolean,
        /** Only at depth 0: the replies toggle under the comment. */
        val repliesToggle: RepliesToggle?
    ) : ThreadRow {
        override val key get() = "c:${comment.id}"
    }

    /** "View more replies": the next page of replies under the top-level [parent]. */
    data class MoreReplies(val parent: Comment) : ThreadRow {
        override val key get() = "m:${parent.id}"
        override val depth get() = 1
        override val lineOwners get() = listOf(parent.id)
    }

    /** "Hide replies" at the end of an open thread. */
    data class HideReplies(val parent: Comment) : ThreadRow {
        override val key get() = "h:${parent.id}"
        override val depth get() = 1
        override val lineOwners get() = listOf(parent.id)
    }

    data class Loading(
        override val key: String,
        override val depth: Int,
        override val lineOwners: List<String>
    ) : ThreadRow
}

internal sealed interface RepliesToggle {
    /** Not loaded yet. */
    data class View(val count: Int) : RepliesToggle
    data object Loading : RepliesToggle
    /** Loaded, hidden. */
    data class Show(val count: Int) : RepliesToggle
    /** Visible: nothing under the comment, "Hide replies" is at the end. */
    data object Open : RepliesToggle
}

internal fun buildRows(state: CommentsUi): List<ThreadRow> = buildList {
    fun countAll(nodes: List<CommentNode>): Int = nodes.sumOf { 1 + countAll(it.children) }

    fun addNodes(nodes: List<CommentNode>, depth: Int, lineOwners: List<String>) {
        for (node in nodes) {
            val collapsed = node.comment.id in state.collapsed
            add(
                ThreadRow.CommentRow(
                    comment = node.comment,
                    depth = depth,
                    lineOwners = lineOwners,
                    hasLine = !collapsed && node.children.isNotEmpty(),
                    collapsed = collapsed,
                    hiddenReplies = countAll(node.children),
                    canFold = true,
                    repliesToggle = null
                )
            )
            if (!collapsed) addNodes(node.children, depth + 1, lineOwners + node.comment.id)
        }
    }

    for (comment in state.comments) {
        val replies = state.replies[comment.id]
        val loadedCount = replies?.items?.size ?: 0
        val hasReplies = comment.replyCount > 0 || comment.repliesPage != null || loadedCount > 0
        val hidden = comment.id in state.hiddenThreads
        val toggle = when {
            !hasReplies -> null
            replies?.loading == true && loadedCount == 0 -> RepliesToggle.Loading
            replies == null || loadedCount == 0 -> RepliesToggle.View(comment.replyCount)
            hidden -> RepliesToggle.Show(maxOf(comment.replyCount, loadedCount))
            else -> RepliesToggle.Open
        }
        add(
            ThreadRow.CommentRow(
                comment = comment,
                depth = 0,
                lineOwners = emptyList(),
                hasLine = toggle == RepliesToggle.Open,
                collapsed = false,
                hiddenReplies = maxOf(comment.replyCount, loadedCount),
                canFold = false,
                repliesToggle = toggle
            )
        )
        if (toggle != RepliesToggle.Open) continue

        addNodes(replies?.threads.orEmpty(), 1, listOf(comment.id))
        when {
            replies?.loading == true -> add(ThreadRow.Loading("l:${comment.id}", 1, listOf(comment.id)))
            replies?.nextPage != null || replies?.failed == true -> add(ThreadRow.MoreReplies(comment))
        }
        add(ThreadRow.HideReplies(comment))
    }
}
