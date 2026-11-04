package org.cleanpipe.videopage.ui.sections

import org.cleanpipe.videopage.data.Comment
import org.cleanpipe.videopage.data.CommentNode
import org.cleanpipe.videopage.ui.CommentsUi
import org.cleanpipe.videopage.ui.RepliesUi
import org.cleanpipe.videopage.ui.directChildIds
import org.cleanpipe.videopage.ui.toggledChildren
import org.cleanpipe.videopage.ui.toggledCollapsed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.schabi.newpipe.extractor.Page

class CommentRowsTest {

    private fun comment(id: String, replyCount: Int = 0, page: Page? = null): Comment = Comment(
        id = id,
        author = id,
        authorAvatarUrl = null,
        text = "text of $id",
        isHtml = false,
        age = "1h",
        likes = null,
        isPinned = false,
        isHearted = false,
        isByUploader = false,
        replyCount = replyCount,
        repliesPage = page
    )

    private fun node(comment: Comment, vararg children: CommentNode): CommentNode =
        CommentNode(comment, children.toList())

    private fun loaded(
        vararg nodes: CommentNode,
        nextPage: Page? = null,
        failed: Boolean = false
    ): RepliesUi = RepliesUi(
        items = nodes.map { it.comment },
        nextPage = nextPage,
        loading = false,
        failed = failed,
        threads = nodes.toList()
    )

    private fun state(
        comments: List<Comment>,
        replies: Map<String, RepliesUi> = emptyMap(),
        collapsed: Set<String> = emptySet(),
        hiddenThreads: Set<String> = emptySet()
    ): CommentsUi = CommentsUi(
        status = CommentsUi.Status.LOADED,
        comments = comments,
        replies = replies,
        collapsed = collapsed,
        hiddenThreads = hiddenThreads
    )

    @Test
    fun `top level with unloaded replies shows only the view toggle`() {
        val rows = buildRows(state(listOf(comment("a", replyCount = 12))))

        assertEquals(1, rows.size)
        val top = rows.single() as ThreadRow.CommentRow
        assertEquals(0, top.depth)
        assertEquals(RepliesToggle.View(12), top.repliesToggle)
        assertFalse(top.collapsed)
        assertFalse(top.canFold)
        assertFalse(top.hasLine)
        assertTrue(top.lineOwners.isEmpty())
    }

    @Test
    fun `loaded and open thread lists replies and hide replies`() {
        val rows = buildRows(
            state(
                listOf(comment("a", replyCount = 2)),
                mapOf("a" to loaded(node(comment("b")), node(comment("c"))))
            )
        )

        assertEquals(listOf("c:a", "c:b", "c:c", "h:a"), rows.map { it.key })
        val top = rows.first() as ThreadRow.CommentRow
        assertEquals(RepliesToggle.Open, top.repliesToggle)
        assertFalse(top.collapsed)
        assertTrue(top.hasLine)
        assertTrue(rows.last() is ThreadRow.HideReplies)
    }

    @Test
    fun `hidden thread keeps the comment visible and shows the show toggle`() {
        val rows = buildRows(
            state(
                listOf(comment("a", replyCount = 12)),
                mapOf("a" to loaded(node(comment("b")))),
                hiddenThreads = setOf("a")
            )
        )

        assertEquals(listOf("c:a"), rows.map { it.key })
        val top = rows.single() as ThreadRow.CommentRow
        assertEquals(RepliesToggle.Show(12), top.repliesToggle)
        assertFalse(top.collapsed)
        assertFalse(top.hasLine)
    }

    @Test
    fun `screenshot 1 - folding one reply leaves its sibling and the top level open`() {
        val b = node(comment("b"), node(comment("b1")))
        val c = node(comment("c"), node(comment("c1")))
        val rows = buildRows(
            state(
                listOf(comment("a", replyCount = 4)),
                mapOf("a" to loaded(b, c)),
                collapsed = setOf("b")
            )
        )

        assertEquals(listOf("c:a", "c:b", "c:c", "c:c1", "h:a"), rows.map { it.key })
        val top = rows[0] as ThreadRow.CommentRow
        assertFalse(top.collapsed)
        val folded = rows[1] as ThreadRow.CommentRow
        assertTrue(folded.collapsed)
        assertEquals(1, folded.hiddenReplies)
        assertFalse(folded.hasLine)
    }

    @Test
    fun `screenshot 2 - folding the top level children keeps the top level open`() {
        val b = node(comment("b"), node(comment("b1")))
        val c = node(comment("c"), node(comment("c1")))
        val open = state(listOf(comment("a", replyCount = 4)), mapOf("a" to loaded(b, c)))

        val folded = open.copy(collapsed = toggledChildren(open, "a"))
        assertEquals(setOf("b", "c"), folded.collapsed)

        val rows = buildRows(folded)
        assertEquals(listOf("c:a", "c:b", "c:c", "h:a"), rows.map { it.key })
        assertFalse((rows[0] as ThreadRow.CommentRow).collapsed)
        assertTrue((rows[1] as ThreadRow.CommentRow).collapsed)
        assertTrue((rows[2] as ThreadRow.CommentRow).collapsed)

        val unfolded = folded.copy(collapsed = toggledChildren(folded, "a"))
        assertTrue(unfolded.collapsed.isEmpty())
        assertEquals(6, buildRows(unfolded).size)
    }

    @Test
    fun `folding children of a reply keeps that reply open`() {
        val s = state(
            listOf(comment("a", replyCount = 1)),
            mapOf("a" to loaded(node(comment("b"), node(comment("b1")), node(comment("b2")))))
        )

        val collapsed = toggledChildren(s, "b")
        assertEquals(setOf("b1", "b2"), collapsed)

        val rows = buildRows(s.copy(collapsed = collapsed))
        assertFalse((rows.first { it.key == "c:b" } as ThreadRow.CommentRow).collapsed)
        assertTrue((rows.first { it.key == "c:b1" } as ThreadRow.CommentRow).collapsed)
        assertTrue((rows.first { it.key == "c:b2" } as ThreadRow.CommentRow).collapsed)
    }

    @Test
    fun `showing a hidden thread keeps the folds inside it`() {
        val b = node(comment("b"), node(comment("b1")))
        val hidden = state(
            listOf(comment("a", replyCount = 3)),
            mapOf("a" to loaded(b, node(comment("c")))),
            collapsed = setOf("b"),
            hiddenThreads = setOf("a")
        )

        assertEquals(setOf("b"), hidden.collapsed)
        val shown = hidden.copy(hiddenThreads = emptySet())
        assertEquals(setOf("b"), shown.collapsed)
        assertTrue((buildRows(shown).first { it.key == "c:b" } as ThreadRow.CommentRow).collapsed)
    }

    @Test
    fun `a top level comment is never folded`() {
        val s = state(listOf(comment("a", replyCount = 1)))

        assertTrue(toggledCollapsed(s, "a").isEmpty())
        // Even a stray marker on a top-level id is left alone.
        val marked = s.copy(collapsed = setOf("a"))
        assertEquals(setOf("a"), toggledCollapsed(marked, "a"))
    }

    @Test
    fun `more replies appears only at the end of an open thread`() {
        val page = Page("https://example.com/replies")
        val a = comment("a", replyCount = 5)
        val b = node(comment("b"))

        assertTrue(
            buildRows(state(listOf(a), mapOf("a" to loaded(b)))).none { it is ThreadRow.MoreReplies }
        )
        assertTrue(
            buildRows(state(listOf(a), mapOf("a" to loaded(b, nextPage = page))))
                .any { it is ThreadRow.MoreReplies }
        )
        assertTrue(
            buildRows(state(listOf(a), mapOf("a" to loaded(b, failed = true))))
                .any { it is ThreadRow.MoreReplies }
        )
        assertTrue(
            buildRows(
                state(
                    listOf(a),
                    mapOf("a" to loaded(b, nextPage = page)),
                    hiddenThreads = setOf("a")
                )
            ).none { it is ThreadRow.MoreReplies }
        )
    }

    @Test
    fun `line owners of a depth two row are its ancestors`() {
        val s = state(
            listOf(comment("a")),
            mapOf("a" to loaded(node(comment("b"), node(comment("b1")))))
        )

        val row = buildRows(s).first { it.key == "c:b1" } as ThreadRow.CommentRow
        assertEquals(2, row.depth)
        assertEquals(listOf("a", "b"), row.lineOwners)
    }

    @Test
    fun `direct child ids work for top level comments and replies`() {
        val s = state(
            listOf(comment("a")),
            mapOf("a" to loaded(node(comment("b"), node(comment("b1"))), node(comment("c"))))
        )

        assertEquals(listOf("b", "c"), directChildIds(s, "a"))
        assertEquals(listOf("b1"), directChildIds(s, "b"))
        assertTrue(directChildIds(s, "missing").isEmpty())
    }

    @Test
    fun `all row keys are unique across several threads`() {
        val page = Page("https://example.com/replies")
        val s = state(
            listOf(comment("a", replyCount = 3), comment("z", replyCount = 1)),
            mapOf(
                "a" to loaded(
                    node(comment("b"), node(comment("b1"))),
                    node(comment("c")),
                    nextPage = page
                ),
                "z" to loaded(node(comment("y")))
            )
        )

        val keys = buildRows(s).map { it.key }
        assertEquals(keys.size, keys.toSet().size)
    }
}
