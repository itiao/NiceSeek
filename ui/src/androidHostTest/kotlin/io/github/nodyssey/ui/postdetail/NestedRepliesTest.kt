package io.github.nodyssey.ui.postdetail

import io.github.nodyssey.data.settings.NestedReplyMode
import io.github.nodyssey.model.PostContent
import io.github.plaza.core.richtext.InlineNode
import io.github.plaza.core.richtext.RichNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NestedRepliesTest {
    private fun ref(post: Long, floor: String) = InlineNode.QuoteRef("u$floor", floor, "/post-$post-1$floor")

    private fun reply(
        floor: Int,
        vararg quotes: InlineNode.QuoteRef,
        blocked: Boolean = false,
    ) = PostContent(
        commentId = floor.toLong(),
        floor = "#$floor",
        authorName = "u$floor",
        authorUid = floor.toLong(),
        avatarUrl = null,
        isOriginalPoster = false,
        badges = emptyList(),
        createdAtText = null,
        createdAtTitle = null,
        categoryTitle = null,
        nodes = listOf(RichNode.Paragraph(quotes.toList() + InlineNode.Text("reply $floor"))),
        isBlocked = blocked,
    )

    private fun graph(
        comments: List<PostContent>,
        mode: NestedReplyMode,
        onlyAuthor: Boolean = false,
        showBlockedContent: Boolean = false,
        postId: Long = 42,
        collapsedTreeFloors: Set<Int> = emptySet(),
    ) = buildNestedReplyGraph(
        comments = comments,
        commentSourcePages = List(comments.size) { 1 },
        isFeatured = { false },
        isCrossPageHotCopy = { false },
        mode = mode,
        onlyAuthor = onlyAuthor,
        showBlockedContent = showBlockedContent,
        postId = postId,
        collapsedTreeFloors = collapsedTreeFloors,
    )

    @Test
    fun `loaded relations resolve to one root with direct parents and ancestors`() {
        val graph =
            graph(
                listOf(reply(1), reply(2, ref(42, "#1")), reply(3, ref(42, "#2"))),
                NestedReplyMode.GROUPED,
            )

        assertEquals(1, graph.rootFloorByFloorNumber[2])
        assertEquals(1, graph.rootFloorByFloorNumber[3])
        assertEquals(2, graph.directParentFloorByFloor[3])
        assertEquals(listOf(2, 1), graph.ancestorFloorsOf(3))
        val entries = graph.childrenByRootFloor[1].orEmpty()
        assertEquals(listOf(2, 3), entries.map { it.floorNumber })
        assertEquals(listOf(1, 2), entries.map { it.directParentFloor })
        assertEquals(listOf("u1", "u2"), entries.map { it.replyToAuthor })
        assertEquals(setOf(1, 2), graph.foldedCommentIndices)
        assertEquals(listOf(0), graph.visibleCommentIndices)
    }

    @Test
    fun `missing self and external references do not become local relations`() {
        val external = ref(43, "#1")
        val graph =
            graph(
                listOf(reply(1, ref(42, "#9")), reply(2, external, ref(42, "#2"))),
                NestedReplyMode.GROUPED,
            )

        assertTrue(graph.childrenByRootFloor.isEmpty())
        assertTrue(graph.rootFloorByFloorNumber.isEmpty())
        assertTrue(graph.foldedCommentIndices.isEmpty())
        assertEquals(listOf(0, 1), graph.visibleCommentIndices)
        assertFalse(isSamePostQuoteRef(external, 42))
        assertTrue(isSamePostQuoteRef(ref(42, "#1"), 42))
    }

    @Test
    fun `cycles terminate and off mode keeps every floor visible`() {
        val comments = listOf(reply(1, ref(42, "#2")), reply(2, ref(42, "#1")), reply(3, ref(42, "#2")))
        val grouped = graph(comments, NestedReplyMode.GROUPED)

        assertNull(grouped.rootFloorByFloorNumber[1])
        assertEquals(1, grouped.rootFloorByFloorNumber[2])
        assertEquals(1, grouped.rootFloorByFloorNumber[3])
        assertEquals(listOf(2, 3), grouped.childrenByRootFloor[1].orEmpty().map { it.floorNumber })
        assertEquals(setOf(1, 2), grouped.foldedCommentIndices)
        assertEquals(listOf(0), grouped.visibleCommentIndices)

        val off = graph(comments, NestedReplyMode.OFF)
        assertEquals(listOf(2, 3), off.childrenByRootFloor[1].orEmpty().map { it.floorNumber })
        assertTrue(off.foldedCommentIndices.isEmpty())
        assertEquals(listOf(0, 1, 2), off.visibleCommentIndices)
        assertEquals(
            listOf(NestedReplyMode.OFF, NestedReplyMode.GROUPED, NestedReplyMode.TREE, NestedReplyMode.INLINE),
            NestedReplyMode.entries,
        )
    }

    @Test
    fun `tree mode keeps hierarchy and collapses whole branches under their parent`() {
        val comments = listOf(reply(1), reply(2, ref(42, "#1")), reply(3, ref(42, "#2")))
        val expanded = graph(comments, NestedReplyMode.TREE)

        assertEquals(listOf(0, 1, 2), expanded.visibleCommentIndices)
        assertEquals(listOf(0, 1, 2), expanded.treeRows.map { it.depth })
        assertEquals(listOf(0, 1, 2), expanded.treeRows.map { it.visualDepth })
        assertTrue(expanded.treeRows[0].hasChildren)
        assertTrue(expanded.treeRows[1].hasChildren)
        assertFalse(expanded.treeRows[2].hasChildren)
        assertEquals(2, expanded.treeRows[0].totalDescendantCount)
        assertEquals("u1", expanded.treeRows[1].replyToAuthor)
        assertEquals("u2", expanded.treeRows[2].replyToAuthor)
        assertTrue(expanded.foldedCommentIndices.isEmpty())

        val collapsed = graph(comments, NestedReplyMode.TREE, collapsedTreeFloors = setOf(2))

        assertEquals(listOf(0, 1), collapsed.visibleCommentIndices)
        assertEquals(setOf(2), collapsed.foldedCommentIndices)
        assertEquals(2, collapsed.collapsedAnchorByCommentIndex[2])
        assertEquals(2, collapsed.foldedAnchorFloor(2))
        assertEquals(1, collapsed.treeRows[1].totalDescendantCount)
        assertTrue(collapsed.treeRows[1].isCollapsed)
    }

    @Test
    fun `inline mode keeps original floors while marking their parent root`() {
        val graph =
            graph(
                listOf(reply(1), reply(2, ref(42, "#1"))),
                NestedReplyMode.INLINE,
            )

        assertEquals(listOf(0, 1), graph.visibleCommentIndices)
        assertTrue(graph.foldedCommentIndices.isEmpty())
        assertNull(graph.inlineParentBadgeFloor(0))
        assertEquals(1, graph.inlineParentBadgeFloor(1))
        assertEquals(listOf(2), graph.inlinePodChildren(1).map { it.floorNumber })
        assertTrue(graph.treeRows.isEmpty())
    }

    @Test
    fun `multi target reply stays in the stream and joins each referenced conversation`() {
        val graph =
            graph(
                listOf(reply(1), reply(2, ref(42, "#1")), reply(3, ref(42, "#1"), ref(42, "#2"))),
                NestedReplyMode.GROUPED,
            )

        assertEquals(setOf(1), graph.foldedCommentIndices)
        assertEquals(listOf(0, 2), graph.visibleCommentIndices)
        val entries = graph.childrenByRootFloor[1].orEmpty()
        assertEquals(listOf(2, 3), entries.map { it.floorNumber })
        val multi = entries.single { it.floorNumber == 3 }
        assertTrue(multi.isMultiTarget)
        assertEquals(1, multi.rootFloor)
        assertEquals(1, multi.directParentFloor)
        assertEquals(listOf(2), multi.otherTargets.map { it.floor })
    }

    @Test
    fun `blocked roots and author only views never hide replies from the stream`() {
        val comments = listOf(reply(1, blocked = true), reply(2, ref(42, "#1")))

        val hiddenRoot = graph(comments, NestedReplyMode.GROUPED)
        assertTrue(hiddenRoot.foldedCommentIndices.isEmpty())
        assertEquals(listOf(0, 1), hiddenRoot.visibleCommentIndices)

        val revealedRoot = graph(comments, NestedReplyMode.GROUPED, showBlockedContent = true)
        assertEquals(setOf(1), revealedRoot.foldedCommentIndices)
        assertEquals(listOf(0), revealedRoot.visibleCommentIndices)

        val authorOnly = graph(comments, NestedReplyMode.GROUPED, onlyAuthor = true)
        assertTrue(authorOnly.foldedCommentIndices.isEmpty())
        assertEquals(listOf(0, 1), authorOnly.visibleCommentIndices)
    }

    @Test
    fun `preview summary strips the leading parent reference and keeps the body`() {
        val child = reply(2, ref(42, "#1"))

        val summary = child.nestedPreviewSummary("贴纸", directParentFloor = 1, currentPostId = 42)

        assertTrue(summary is NestedReplySummary.Text)
        assertEquals("reply 2", (summary as NestedReplySummary.Text).text.text)
    }
}
