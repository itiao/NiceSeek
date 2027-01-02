package io.github.nodyssey.ui.postdetail

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ApplicationProvider
import io.github.nodyssey.ThreadPreview
import io.github.nodyssey.data.settings.NestedReplyMode
import io.github.nodyssey.model.PostContent
import io.github.nodyssey.model.PostReactions
import io.github.nodyssey.model.ReactionAction
import io.github.nodyssey.ui.common.LocalRestoredAndroidControls
import io.github.nodyssey.ui.composer.FloorReference
import io.github.plaza.core.net.SiteError
import io.github.plaza.core.richtext.InlineNode
import io.github.plaza.core.richtext.RichNode
import io.github.plaza.designsys.theme.PlazaTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Screen-level tests for the thread view, including the offline-first error behaviour. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
// The design targets a 360×800dp compact phone; Robolectric's default window is far
// shorter than any real device and would fail screens that fit fine in the hand.
@Config(qualifiers = "w360dp-h800dp")
class PostDetailScreenTest(private val frostedGlass: Boolean) {
    @get:Rule
    val composeRule = createComposeRule()

    private fun content(
        text: String,
        author: String = "tester",
        /** Null is a page that never carried the tallies, which is what disables the three marks. */
        reactions: PostReactions? = null,
        floor: String? = null,
        blocked: Boolean = false,
    ) = PostContent(
        commentId = text.hashCode().toLong(),
        floor = floor,
        authorName = author,
        authorUid = 1,
        avatarUrl = null,
        isOriginalPoster = false,
        badges = emptyList(),
        createdAtText = "1分钟前",
        createdAtTitle = null,
        categoryTitle = null,
        nodes = listOf(RichNode.Paragraph(listOf(InlineNode.Text(text)))),
        reactions = reactions,
        isBlocked = blocked,
    )

    private fun setScreen(
        state: PostDetailUiState,
        onRetry: () -> Unit = {},
        onBack: () -> Unit = {},
        onSignIn: () -> Unit = {},
        onReact: (Long, ReactionAction) -> Unit = { _, _ -> },
        onLoadPage: (Int) -> Unit = {},
        onCollect: () -> Unit = {},
        onLoadMore: () -> Unit = {},
        onLoadPrevious: () -> Unit = {},
        onSelectNestedReplyMode: ((NestedReplyMode) -> Unit)? = null,
        onToggleTreeBranchCollapsed: (Int) -> Unit = {},
        onJumpToFloor: (String) -> Unit = {},
        onQuote: (FloorReference) -> Unit = {},
        onReply: (FloorReference?) -> Unit = {},
        onOpenBrowser: (String) -> Unit = {},
        onLinkClick: (String) -> Unit = onOpenBrowser,
        onReadingPositionChange: (Int, String?) -> Unit = { _, _ -> },
        onVisibleAuthorsChange: (Set<Long>) -> Unit = {},
        frostedGlass: Boolean = this.frostedGlass,
        restoredAndroidControls: Boolean = false,
    ) {
        composeRule.setContent {
            PlazaTheme(frostedGlass = frostedGlass) {
                CompositionLocalProvider(LocalRestoredAndroidControls provides restoredAndroidControls) {
                    PostDetailScreen(
                        state = state,
                        postUrl = "https://www.nodeseek.com/post-1-1",
                        onBack = onBack,
                        onOpenBrowser = onOpenBrowser,
                        onLinkClick = onLinkClick,
                        onImageClick = {},
                        onRetry = onRetry,
                        onLoadMore = onLoadMore,
                        onLoadPage = onLoadPage,
                        onLoadPrevious = onLoadPrevious,
                        onSelectNestedReplyMode = onSelectNestedReplyMode,
                        onToggleTreeBranchCollapsed = onToggleTreeBranchCollapsed,
                        onJumpToFloor = onJumpToFloor,
                        onQuote = onQuote,
                        onReply = onReply,
                        onReadingPositionChange = onReadingPositionChange,
                        onVisibleAuthorsChange = onVisibleAuthorsChange,
                        onSignIn = onSignIn,
                        onVerify = {},
                        onReact = onReact,
                        onCollect = onCollect,
                    )
                }
            }
        }
    }

    /** What a feed row hands over, and what the thread then draws before the network answers. */
    private fun rowPreview() =
        ThreadPreview(
            title = "a thread title",
            authorName = "op",
            categoryTitle = "技术",
            categorySlug = "tech",
        )

    /** The sheet and dialog both leave composition before the clipboard write may finish. */
    @Test
    fun `copying the whole title survives closing its selection dialog`() {
        val title = "【出】出一台 OVH KS-2/KS2 8T HDD GRA机房 10G大盘鸡"
        val clipboard = ApplicationProvider.getApplicationContext<Context>()
            .getSystemService(ClipboardManager::class.java)
        clipboard.setPrimaryClip(ClipData.newPlainText("previous", "previous clipboard value"))
        setScreen(PostDetailUiState(title = title, body = content("a different body")))

        composeRule.onNodeWithContentDescription("楼层操作").performClick()
        composeRule.onNodeWithText("选择并复制标题").performClick()
        composeRule.onNodeWithText("复制全部").performClick()
        composeRule.waitForIdle()

        assertEquals(title, clipboard.primaryClip?.getItemAt(0)?.text?.toString())
        composeRule.onAllNodes(isDialog()).assertCountEquals(0)
    }

    @Test
    fun `segmented long opening post offers full-body selection dialog covering all segments`() {
        val clipboard = ApplicationProvider.getApplicationContext<Context>()
            .getSystemService(ClipboardManager::class.java)
        clipboard.setPrimaryClip(ClipData.newPlainText("previous", "previous clipboard value"))
        val inlines = buildList {
            for (i in 1..120) {
                add(InlineNode.Text("segment-line-$i"))
                if (i < 120) add(InlineNode.LineBreak)
            }
        }
        val longBody = content("ignored").copy(nodes = listOf(RichNode.Paragraph(inlines)))
        val expectedFullBody = longBody.nodes.copyableText()
        setScreen(PostDetailUiState(title = "long thread title", body = longBody))

        // The segmented opening post keeps its action row on the last slice, below the fold.
        composeRule.onNode(hasScrollToIndexAction()).performScrollToNode(hasContentDescription("楼层操作"))
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("楼层操作").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule
            .onNodeWithText("选择并复制正文")
            .assertExists()
            .performScrollTo()
            .assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.onNodeWithText("选择正文").assertIsDisplayed()
        composeRule.onNodeWithText(expectedFullBody).assertIsDisplayed()
        composeRule.onNodeWithText("复制全部").performClick()
        composeRule.waitForIdle()

        assertEquals(expectedFullBody, clipboard.primaryClip?.getItemAt(0)?.text?.toString())
        composeRule.onAllNodes(isDialog()).assertCountEquals(0)
    }

    @Test
    fun `short unsegmented opening post does not add redundant full-body selection action`() {
        setScreen(PostDetailUiState(title = "short thread title", body = content("short body")))

        composeRule.onNodeWithContentDescription("楼层操作").performClick()
        composeRule.onNodeWithText("选择并复制标题").assertIsDisplayed()
        composeRule.onAllNodesWithText("选择并复制正文").assertCountEquals(0)
    }

    @Test
    fun `jumping to a loaded floor scrolls locally without requesting its server page`() {
        val requested = mutableListOf<String>()
        var position: Pair<Int, String?>? = null
        setScreen(
            // Leave replies below the target so the end-of-list scroll limit cannot clamp it.
            jumpedState(floors = (121..140).toList()),
            onJumpToFloor = { requested += it },
            onReadingPositionChange = { page, floor -> position = page to floor },
        )
        composeRule.onNodeWithContentDescription("点击跳楼", substring = true).performClick()
        composeRule.onNode(hasSetTextAction()).performTextReplacement("127")
        composeRule.onNodeWithText("前往").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("floor 127").assertIsDisplayed()
        assertEquals(13 to "#127", position)
        assertEquals(emptyList<String>(), requested)
    }

    @Test
    fun `jumping to the original page skips the featured copy of the same floor`() {
        val thread = jumpedState(floors = (1..20).toList(), page = 1, pendingScroll = PendingScroll(2, "#12"))
        val original = thread.comments[11]
        val featured = content("featured copy", floor = "#12").copy(commentId = original.commentId, isHot = true)
        var position: Pair<Int, String?>? = null
        setScreen(
            thread.copy(
                comments = listOf(featured) + thread.comments,
                commentPages = List(11) { 1 } + List(10) { 2 },
                lastLoadedPage = 2,
            ),
            onReadingPositionChange = { page, floor -> position = page to floor },
        )
        composeRule.waitForIdle()

        composeRule.onNodeWithText("floor 12").assertIsDisplayed()
        assertEquals(2 to "#12", position)
    }

    /** 到最新 asks for the last page and lands on its final comment, not its first floor. */
    @Test
    fun `latest requests the last page and lands on its final floor`() {
        var state by mutableStateOf(jumpedState())
        val requests = mutableListOf<Int>()
        composeRule.setContent {
            PlazaTheme(frostedGlass = frostedGlass) {
                PostDetailScreen(
                    state = state,
                    postUrl = "https://www.nodeseek.com/post-1-13",
                    onBack = {},
                    onOpenBrowser = {},
                    onImageClick = {},
                    onRetry = {},
                    onLoadMore = {},
                    onLoadPage = { requests += it },
                    onLoadLatest = {
                        requests += 40
                        state = jumpedState(
                            floors = (391..400).toList(),
                            page = 40,
                            pendingScroll = PendingScroll(40, latest = true),
                        ).copy(hasNextPage = false)
                    },
                    onVerify = {},
                )
            }
        }
        composeRule.onNodeWithContentDescription("点击跳楼", substring = true).performClick()
        composeRule.onNodeWithText("到最新").performClick()
        assertEquals(listOf(40), requests)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("floor 400").assertIsDisplayed()
        composeRule.onNodeWithText("floor 391").assertDoesNotExist()
    }

    /** The pending destination itself has to say "foot of the page", not just "last page". */
    @Test
    fun `latest lands on the final comment instead of the page start`() {
        setScreen(jumpedState(pendingScroll = PendingScroll(page = 13, latest = true)).copy(totalPages = 13))
        composeRule.onNodeWithText("floor 130").assertIsDisplayed()
        composeRule.onNodeWithText("floor 121").assertDoesNotExist()
    }

    @Test
    fun `the reading scrollbar spans the loaded replies across server page boundaries`() {
        var position: Pair<Int, String?>? = null
        val requested = mutableListOf<Int>()
        setScreen(
            jumpedState(floors = (111..140).toList(), page = 12).copy(
                commentPages = List(10) { 12 } + List(10) { 13 } + List(10) { 14 },
                lastLoadedPage = 14,
            ),
            onLoadPage = { requested += it },
            onReadingPositionChange = { page, floor -> position = page to floor },
        )
        val list = composeRule.onNode(hasScrollToIndexAction())
        list.performScrollToIndex(12)
        readingScrollbar().performSemanticsAction(SemanticsActions.SetProgress) { it(1f) }
        composeRule.waitForIdle()
        assertEquals(14, position?.first)
        composeRule.onNodeWithText("floor 140").assertIsDisplayed()

        list.performScrollToIndex(22)
        readingScrollbar().performSemanticsAction(SemanticsActions.SetProgress) { it(0f) }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("floor 111").assertIsDisplayed()
        assertEquals(12, position?.first)
        assertEquals(emptyList<Int>(), requested)
    }

    @Test
    fun `dragging the scrollbar to the loaded bottom waits for release before loading more`() {
        dragScrollbarToLoadedBottom(frostedGlass = frostedGlass)
    }

    private fun dragScrollbarToLoadedBottom(frostedGlass: Boolean) {
        var requests = 0
        setScreen(jumpedState(floors = (121..140).toList()), onLoadMore = { requests++ }, frostedGlass = frostedGlass)
        composeRule.waitForIdle()
        assertEquals(0, requests)
        val scrollbar = readingScrollbar()
        scrollbar.performTouchInput {
            down(Offset(centerX, top + 10f))
            moveTo(Offset(centerX, bottom - 1f), delayMillis = 100)
        }
        composeRule.runOnIdle { assertEquals(0, requests) }
        scrollbar.performTouchInput { up() }
        composeRule.waitForIdle()
        assertEquals(1, requests)
    }

    private fun readingScrollbar() = composeRule.onNode(
        SemanticsMatcher("loaded-reply scrollbar") {
            it.config.getOrNull(SemanticsProperties.ProgressBarRangeInfo)?.range == 0f..1f
        },
    )

    @Test
    fun `quote source names its author and routes to an unloaded original floor`() {
        var requested: String? = null
        val reply = content("reply", floor = "#121").copy(
            nodes = listOf(
                RichNode.Quote(
                    listOf(
                        RichNode.Paragraph(
                            listOf(
                                InlineNode.QuoteRef("轻舟", "#8", "/post-1-1#8"),
                                InlineNode.Text("quoted text"),
                            ),
                        ),
                    ),
                ),
            ),
        )
        setScreen(jumpedState().copy(postId = 1, comments = listOf(reply), commentPages = listOf(13)), onJumpToFloor = { requested = it })
        composeRule.onNodeWithText("轻舟 · 8楼").assertIsDisplayed().performClick()
        assertEquals("#8", requested)
    }

    private fun nestedThread(mode: NestedReplyMode, collapsed: Set<Int> = emptySet()): PostDetailUiState {
        val child = content("child reply", floor = "#2").copy(
            nodes = listOf(RichNode.Paragraph(listOf(InlineNode.QuoteRef("parent", "#1", "/post-1-1#1"), InlineNode.Text("child reply")))),
        )
        return PostDetailUiState(
            postId = 1,
            body = content("opening", floor = "#0"),
            comments = listOf(content("parent reply", floor = "#1"), child),
            nestedReplyMode = mode,
            collapsedTreeFloors = collapsed,
        )
    }

    private fun replyTo(text: String, floor: Int, targets: List<Int>): PostContent =
        content(text, floor = "#$floor").copy(
            nodes = listOf(
                RichNode.Paragraph(
                    targets.map { target -> InlineNode.QuoteRef("tester", "#$target", "/post-1-1#$target") } +
                        InlineNode.Text(text),
                ),
            ),
        )

    private fun nestedThreadWith(comments: List<PostContent>, mode: NestedReplyMode): PostDetailUiState =
        PostDetailUiState(
            postId = 1,
            body = content("opening", floor = "#0"),
            comments = comments,
            nestedReplyMode = mode,
        )

    @Test
    fun `comments header offers all four nested reply modes`() {
        val selected = mutableListOf<NestedReplyMode>()
        setScreen(nestedThread(NestedReplyMode.OFF), onSelectNestedReplyMode = { selected += it })
        composeRule.onNodeWithText("楼中楼").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("关闭").assertIsDisplayed().assertIsSelected()
        composeRule.onNodeWithText("按楼层平铺显示").assertIsDisplayed()
        composeRule.onNodeWithText("归组").assertIsDisplayed().assertIsNotSelected()
        composeRule.onNodeWithText("折叠进主楼预览舱").assertIsDisplayed()
        composeRule.onNodeWithText("树状").assertIsDisplayed().assertIsNotSelected()
        composeRule.onNodeWithText("按层级连线展开").assertIsDisplayed()
        composeRule.onNodeWithText("内嵌").assertIsDisplayed().assertIsNotSelected()
        composeRule.onNodeWithText("主楼内嵌并保留原楼层").assertIsDisplayed()
        composeRule.onNodeWithText("树状").performClick()
        assertEquals(listOf(NestedReplyMode.TREE), selected)
    }

    @Test
    fun `grouped mode folds replies into the root preview pod`() {
        var mode: NestedReplyMode? = null
        var jumped: String? = null
        setScreen(
            nestedThread(NestedReplyMode.GROUPED),
            onSelectNestedReplyMode = { mode = it },
            onJumpToFloor = { jumped = it },
        )
        composeRule.onAllNodesWithText("已归入 1楼").assertCountEquals(0)
        composeRule.onNodeWithText("child reply", substring = true).assertIsDisplayed().performClick()
        assertEquals(NestedReplyMode.OFF, mode)
        assertEquals("#2", jumped)
    }

    @Test
    fun `grouped preview pod caps at two replies and opens the rest from its footer`() {
        val comments = listOf(
            content("parent reply", floor = "#1"),
            replyTo("first child", floor = 2, targets = listOf(1)),
            replyTo("second child", floor = 3, targets = listOf(1)),
            replyTo("third child", floor = 4, targets = listOf(1)),
        )
        var mode: NestedReplyMode? = null
        var jumped: String? = null
        setScreen(
            nestedThreadWith(comments, NestedReplyMode.GROUPED),
            onSelectNestedReplyMode = { mode = it },
            onJumpToFloor = { jumped = it },
        )
        composeRule.onNodeWithText("first child", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("second child", substring = true).assertIsDisplayed()
        composeRule.onAllNodesWithText("third child", substring = true).assertCountEquals(0)
        composeRule.onNodeWithText("查看全部 3 条对话").assertIsDisplayed().performClick()
        assertEquals(NestedReplyMode.OFF, mode)
        assertEquals("#1", jumped)
    }

    @Test
    fun `grouped preview pod labels the original poster and indirect reply target`() {
        val comments = listOf(
            content("parent reply", floor = "#1"),
            replyTo("first child", floor = 2, targets = listOf(1)).copy(isOriginalPoster = true),
            replyTo("second child", floor = 3, targets = listOf(2)).copy(isOriginalPoster = true),
        )
        setScreen(nestedThreadWith(comments, NestedReplyMode.GROUPED))
        composeRule.onAllNodesWithText("楼主").assertCountEquals(2)
        composeRule.onNodeWithText("▸ tester").assertIsDisplayed()
    }

    @Test
    fun `grouped preview pod shows the other target of a multi-target reply`() {
        val comments = listOf(
            content("parent reply", floor = "#1"),
            replyTo("first child", floor = 2, targets = listOf(1)),
            replyTo("multi child", floor = 3, targets = listOf(1, 2)),
        )
        setScreen(nestedThreadWith(comments, NestedReplyMode.GROUPED))
        composeRule.onNodeWithText("同时回复 #2").assertIsDisplayed()
    }

    @Test
    fun `inline mode keeps original floors and labels the nested parent`() {
        setScreen(nestedThread(NestedReplyMode.INLINE))
        composeRule.onAllNodesWithText("child reply", substring = true).assertCountEquals(2)
        composeRule.onAllNodesWithText("已归入 1楼").assertCountEquals(1)
        composeRule.onNodeWithText("已归入 1楼").assertIsDisplayed().assertHasClickAction().performClick()
        composeRule.onAllNodesWithText("child reply", substring = true).assertCountEquals(2)
    }

    @Test
    fun `tree mode indents descendants and offers a circular collapse control`() {
        var toggled: Int? = null
        setScreen(nestedThread(NestedReplyMode.TREE), onToggleTreeBranchCollapsed = { toggled = it })
        val parentLeft = composeRule.onNodeWithText("parent reply").fetchSemanticsNode().boundsInRoot.left
        val childLeft = composeRule.onNodeWithText("child reply", substring = true).fetchSemanticsNode().boundsInRoot.left
        org.junit.Assert.assertTrue("child reply should indent past its parent", childLeft > parentLeft)
        composeRule.onNodeWithContentDescription("收起回复").assertIsDisplayed().performClick()
        assertEquals(1, toggled)
        composeRule.onNodeWithText("child reply", substring = true).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `tree mode marks replies beyond the indentation limit with the parent author`() {
        val comments =
            listOf(content("root floor", floor = "#1")) +
                (2..5).map { floor -> replyTo("floor $floor", floor = floor, targets = listOf(floor - 1)) }
        setScreen(nestedThreadWith(comments, NestedReplyMode.TREE))
        composeRule.onNode(hasScrollToIndexAction()).performScrollToIndex(6)
        composeRule.onNodeWithText("▸ tester").assertIsDisplayed()
    }

    @Test
    fun `collapsed tree branch shows expand count and hides descendants`() {
        var toggled: Int? = null
        setScreen(
            nestedThread(NestedReplyMode.TREE, collapsed = setOf(1)),
            onToggleTreeBranchCollapsed = { toggled = it },
        )
        composeRule.onNodeWithText("展开 1 条回复").assertIsDisplayed().performClick()
        assertEquals(1, toggled)
        composeRule.onAllNodesWithText("child reply", substring = true).assertCountEquals(0)
    }

    @Test
    fun `external quote opens its URL rather than treating its floor as local`() {
        var opened: String? = null
        var jumped: String? = null
        val reply = content("reply", floor = "#1").copy(nodes = listOf(RichNode.Paragraph(listOf(InlineNode.QuoteRef("other", "#8", "/post-2-1#8"), InlineNode.Text(" quoted content")))))
        setScreen(PostDetailUiState(postId = 1, body = content("body", floor = "#0"), comments = listOf(reply)), onOpenBrowser = { opened = it }, onJumpToFloor = { jumped = it })
        composeRule.onNode(hasScrollToIndexAction()).performScrollToIndex(2)
        composeRule.onNode(hasText("@", substring = true), useUnmergedTree = true)
            .performTouchInput { click(Offset(centerX * 0.12f, centerY)) }
        assertEquals("/post-2-1#8", opened)
        assertEquals(null, jumped)
    }

    @Test
    fun `same-post quote peeks a loaded floor without fetching it`() {
        var requested: String? = null
        val reply = content("reply", floor = "#2").copy(nodes = listOf(RichNode.Paragraph(listOf(InlineNode.QuoteRef("author", "#1", "/post-1-1#1"), InlineNode.Text(" quoted content")))))
        setScreen(PostDetailUiState(postId = 1, body = content("opening", floor = "#0"), comments = listOf(content("loaded target", floor = "#1"), reply), nestedReplyMode = NestedReplyMode.OFF), onJumpToFloor = { requested = it })
        composeRule.onNode(hasScrollToIndexAction()).performScrollToIndex(3)
        composeRule.onNode(hasText("@", substring = true), useUnmergedTree = true)
            .performTouchInput { click(Offset(centerX * 0.12f, centerY)) }
        composeRule.onAllNodes(isDialog()).assertCountEquals(1)
        composeRule.onNodeWithText("跳转到楼层").assertIsDisplayed()
        assertEquals(null, requested)
    }

    /** Renders a thread opened from a feed row, still loading. */
    private fun setThreadArriving(): MutableState<PostDetailUiState> {
        val preview = rowPreview()
        val state =
            mutableStateOf(
                PostDetailUiState(title = preview.title, preview = preview, isLoading = true),
            )
        composeRule.setContent {
            PlazaTheme(frostedGlass = frostedGlass) {
                PostDetailScreen(
                    state = state.value,
                    postUrl = "https://www.nodeseek.com/post-1-1",
                    onBack = {},
                    onOpenBrowser = {},
                    onImageClick = {},
                    onRetry = {},
                    onLoadMore = {},
                    onVerify = {},
                )
            }
        }
        return state
    }

    /** The fetch answering: the same thread, now with its opening post. */
    private fun MutableState<PostDetailUiState>.land() {
        value =
            value.copy(
                isLoading = false,
                body = content("the opening post", author = "op").copy(categoryTitle = "技术"),
            )
        composeRule.waitForIdle()
    }

    /**
     * Unmerged throughout: once the thread arrives the author row becomes clickable and merges its
     * avatar and name into one node, so the merged tree would answer about the block in one state
     * and the bare text in the other, and compare two different things.
     */
    private fun nodeWithText(text: String) =
        composeRule.onNodeWithText(text, useUnmergedTree = true)

    /** The title, the board tag, the author's name, and the letter the avatar falls back to. */
    private val travellers = listOf("a thread title", "技术", "op", "O")

    /**
     * The thread arriving must not replace the nodes the shared elements are landing on.
     *
     * This is the whole cause of a bug worth naming, because the symptom pointed elsewhere: with the
     * loading state and the thread in two different subtrees, the four travelling things were
     * disposed and re-composed the moment the fetch answered. Nothing about that is visible as a
     * "rebuild" — what the reader saw was the avatar arriving, settling, and then flying a second
     * time, sometimes up from below, because the shared-element machinery reads a new node under an
     * old key as a fresh transition and animates it from wherever it was first measured.
     *
     * Semantics ids are the cheapest way to state "same node". They change when a node is composed
     * again; they survive a modifier being added, which is what happens here when the author row
     * becomes clickable.
     */
    @Test
    fun `the thread arriving does not replace the nodes that flew in`() {
        val state = setThreadArriving()
        val before = travellers.associateWith { nodeWithText(it).fetchSemanticsNode().id }

        state.land()

        travellers.forEach {
            assertEquals(
                "$it was composed again when the thread arrived, so it flies a second time",
                before[it],
                nodeWithText(it).fetchSemanticsNode().id,
            )
        }
    }

    /**
     * The floor is kept and collapsed, not dropped. A reply quoting #2 has to still find a #2 there,
     * and the reader has to be able to see what was hidden without turning blocking off for the app.
     */
    @Test
    fun `collapses a blocked floor into a row that can be opened`() {
        setScreen(
            PostDetailUiState(
                title = "t",
                body = content("the opening post", author = "op"),
                comments =
                listOf(
                    content("blocked reply", floor = "#1", blocked = true),
                    content("ordinary reply", floor = "#2"),
                ),
            ),
        )

        composeRule.onAllNodesWithText("blocked reply").assertCountEquals(0)
        composeRule.onNodeWithText("ordinary reply").assertIsDisplayed()
        composeRule.onNodeWithText("#1 · 已屏蔽用户的评论").assertIsDisplayed()

        composeRule.onNodeWithText("显示").performClick()

        composeRule.onNodeWithText("blocked reply").assertIsDisplayed()
    }

    /** 临时显示被屏蔽内容 opens every floor at once, without touching the network. */
    @Test
    fun `the reveal switch draws blocked floors as ordinary ones`() {
        setScreen(
            PostDetailUiState(
                title = "t",
                body = content("the opening post", author = "op"),
                comments = listOf(content("blocked reply", floor = "#1", blocked = true)),
                showBlockedContent = true,
            ),
        )

        composeRule.onNodeWithText("blocked reply").assertIsDisplayed()
        composeRule.onAllNodesWithText("已屏蔽用户的评论").assertCountEquals(0)
    }

    @Test
    fun `hiding signatures preserves post and reply text and can be reversed`() {
        val opening =
            content("opening body", author = "op", floor = "#0").copy(
                signatureNodes = listOf(RichNode.Paragraph(listOf(InlineNode.Text("opening signature")))),
            )
        val reply =
            content("reply body", floor = "#1").copy(
                signatureNodes = listOf(RichNode.Paragraph(listOf(InlineNode.Text("reply signature")))),
            )
        val state =
            mutableStateOf(
                PostDetailUiState(
                    title = "signature test",
                    body = opening,
                    comments = listOf(reply),
                ),
            )

        composeRule.setContent {
            PlazaTheme(frostedGlass = frostedGlass) {
                CompositionLocalProvider(LocalRestoredAndroidControls provides false) {
                    PostDetailScreen(
                        state = state.value,
                        postUrl = "https://www.nodeseek.com/post-1-1",
                        onBack = {},
                        onOpenBrowser = {},
                        onImageClick = {},
                        onRetry = {},
                        onLoadMore = {},
                        onVerify = {},
                    )
                }
            }
        }

        composeRule.onNodeWithText("opening signature").assertIsDisplayed()
        composeRule.onNodeWithText("reply signature").assertIsDisplayed()

        composeRule.runOnIdle { state.value = state.value.copy(hideUserSignatures = true) }
        composeRule.onAllNodesWithText("opening signature").assertCountEquals(0)
        composeRule.onAllNodesWithText("reply signature").assertCountEquals(0)
        composeRule.onNodeWithText("opening body").assertIsDisplayed()
        composeRule.onNodeWithText("reply body").assertIsDisplayed()

        composeRule.runOnIdle { state.value = state.value.copy(hideUserSignatures = false) }
        composeRule.onNodeWithText("opening signature").assertIsDisplayed()
        composeRule.onNodeWithText("reply signature").assertIsDisplayed()
    }

    private fun signedInState(reactions: PostReactions? = PostReactions()) =
        PostDetailUiState(
            title = "t",
            body = content("body", author = "op", reactions = reactions),
            isSignedIn = true,
        )

    /** Confirming is what sends it; dismissing must not. */
    @Test
    fun `confirming the dialog spends the chicken leg`() {
        val sent = mutableListOf<ReactionAction>()
        setScreen(signedInState(), onReact = { _, action -> sent += action })

        composeRule.onNodeWithContentDescription("投喂鸡腿").performClick()
        composeRule.onNodeWithText("取消").performClick()
        assert(sent.isEmpty())

        composeRule.onNodeWithContentDescription("投喂鸡腿").performClick()
        composeRule.onNodeWithText("投喂").performClick()

        assert(sent == listOf(ReactionAction.ChickenLeg)) { "sent $sent" }
    }

    /** 点赞 is free and the site does not confirm it either — the tap is the whole interaction. */
    @Test
    fun `upvoting sends straight away without a dialog`() {
        val sent = mutableListOf<ReactionAction>()
        setScreen(signedInState(), onReact = { _, action -> sent += action })

        composeRule.onNodeWithContentDescription("点赞").performClick()

        assert(sent == listOf(ReactionAction.Upvote)) { "sent $sent" }
    }

    @Test
    fun `restored android floor controls quote and reply on their own floors`() {
        val quotedFloors = mutableListOf<Int>()
        val repliedFloors = mutableListOf<Int?>()
        val state = jumpedState(
            floors = listOf(1),
            page = 1,
            body = content("opening post", author = "op", reactions = PostReactions(), floor = "#0"),
        ).copy(comments = listOf(content("floor 1", floor = "#1", reactions = PostReactions())))

        setScreen(
            state,
            onQuote = { quotedFloors += it.floor },
            onReply = { repliedFloors += it?.floor },
            restoredAndroidControls = true,
        )

        composeRule.onAllNodesWithContentDescription("引用").assertCountEquals(2)
        composeRule.onAllNodesWithText("回复", useUnmergedTree = true).assertCountEquals(0)
        composeRule.onAllNodesWithContentDescription("引用")[0].performClick()
        assertEquals(listOf(0), quotedFloors)
        composeRule.onAllNodesWithContentDescription("回复")[0].performClick()
        assertEquals(listOf(1), repliedFloors)
    }

    @Test
    fun `own floor edit action shows only icon while preserving accessibility label`() {
        val state = jumpedState(
            floors = listOf(1),
            page = 1,
            body = content("opening post", author = "op", reactions = PostReactions(), floor = "#0"),
        ).copy(
            comments = listOf(
                content("my floor", author = "tester", floor = "#1", reactions = PostReactions()).copy(isMine = true),
            ),
        )
        setScreen(state)

        composeRule.onAllNodesWithContentDescription("编辑").assertCountEquals(1)
        composeRule.onAllNodesWithText("编辑", useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun `restored Android reading button returns to the main post on tap and opens floor chooser on hold`() {
        val requestedFloors = mutableListOf<String>()
        setScreen(
            jumpedState(page = 13, floors = (121..140).toList()),
            onJumpToFloor = requestedFloors::add,
            restoredAndroidControls = true,
        )

        val mainPostButton = composeRule.onNodeWithContentDescription("主贴，点击返回主贴，长按选择楼层")
        mainPostButton.assertIsDisplayed()
        mainPostButton.performClick()
        assertEquals(listOf("#0"), requestedFloors)

        mainPostButton.performTouchInput { longClick() }
        composeRule.onNodeWithText("跳到楼层").assertIsDisplayed()
        assertEquals(listOf("#0"), requestedFloors)
    }

    /** Signing in comes before the spend, not after the site has rejected it. */
    @Test
    fun `sends a signed-out reader to sign in instead of reacting`() {
        var signIn = 0
        val sent = mutableListOf<ReactionAction>()
        setScreen(
            PostDetailUiState(title = "t", body = content("body", reactions = PostReactions())),
            onSignIn = { signIn++ },
            onReact = { _, action -> sent += action },
        )

        composeRule.onNodeWithContentDescription("点赞").performClick()

        assert(signIn == 1) { "sign-in asked $signIn times" }
        assert(sent.isEmpty())
    }

    /** A mark already spent cannot be spent again — the site has no undo for any of the three. */
    @Test
    fun `an already spent mark is not clickable`() {
        val sent = mutableListOf<ReactionAction>()
        setScreen(
            signedInState(PostReactions(upvoteCount = 1, upvoted = true)),
            onReact = { _, action -> sent += action },
        )

        composeRule.onNodeWithContentDescription("点赞").performClick()

        assert(sent.isEmpty()) { "sent $sent" }
    }

    /**
     * Null is not false. No fetched page has said which way the toggle points, and a star drawn on a
     * guess is one tap away from silently un-collecting the thread.
     */
    @Test
    fun `no star at all while the collection state is unknown`() {
        setScreen(signedInState())

        composeRule.onAllNodesWithContentDescription("收藏").assertCountEquals(0)
        composeRule.onAllNodesWithContentDescription("已收藏").assertCountEquals(0)
    }

    /** Same gate as the marks and the editor: the account comes before the action. */
    @Test
    fun `a signed-out reader is sent to sign in instead of collecting`() {
        var signIn = 0
        var collects = 0
        setScreen(
            PostDetailUiState(
                title = "t",
                body = content("body", author = "op", reactions = PostReactions()),
                collected = false,
                collectionCount = 6,
            ),
            onSignIn = { signIn++ },
            onCollect = { collects++ },
        )

        composeRule.onNodeWithContentDescription("收藏").performClick()

        assertEquals(1, signIn)
        assertEquals(0, collects)
    }

    @Test
    fun `collecting from the thread menu also requires sign in`() {
        var signIn = 0
        var collects = 0
        setScreen(
            PostDetailUiState(
                title = "t",
                body = content("body", author = "op", reactions = PostReactions()),
                collected = false,
            ),
            onSignIn = { signIn++ },
            onCollect = { collects++ },
        )

        composeRule.onNodeWithContentDescription("更多").performClick()
        composeRule.onNodeWithText("收藏").performClick()

        assertEquals(1, signIn)
        assertEquals(0, collects)
    }

    @Test
    fun `an error with nothing cached takes over the screen`() {
        setScreen(PostDetailUiState(body = null, error = SiteError.Cloudflare("https://www.nodeseek.com/page-2")))

        composeRule.onNodeWithText("需要确认一下你不是机器人").assertIsDisplayed()
        composeRule.onNodeWithText("去验证").assertIsDisplayed()
    }

    /**
     * The 等级不足 wall names the level and offers the way out — and offers *neither* 登录 nor 重试,
     * which is the whole reason it is not [SiteError.LoginRequired]: the reader is signed in already
     * and nothing on this screen raises a level.
     */
    @Test
    fun `a level wall names the level and only offers the way back`() {
        var backs = 0
        setScreen(
            PostDetailUiState(body = null, error = SiteError.LevelRequired(requiredLevel = 5)),
            onBack = { backs++ },
        )

        composeRule.onNodeWithText("这帖要 Lv5 才能看").assertIsDisplayed()
        composeRule.onNodeWithText("登录").assertDoesNotExist()
        composeRule.onNodeWithText("重试").assertDoesNotExist()

        composeRule.onNodeWithText("返回").performClick()

        assertEquals(1, backs)
    }

    @Test
    fun `retrying from the error state is reported`() {
        var retried = false
        setScreen(
            PostDetailUiState(body = null, error = SiteError.Network),
            onRetry = { retried = true },
        )

        composeRule.onNodeWithText("重试").performClick()

        assert(retried)
    }

    /**
     * The behaviour that makes a flaky connection tolerable: a failed refresh reports the failure but
     * leaves the cached thread readable underneath it.
     */
    @Test
    fun `a failed refresh over cached content keeps the thread readable`() {
        setScreen(
            PostDetailUiState(
                title = "cached thread",
                body = content("cached body"),
                comments = listOf(content("cached reply")),
                error = SiteError.Network,
            ),
        )

        composeRule.onNodeWithText("cached body").assertIsDisplayed()
        composeRule.onNodeWithText("cached reply").assertIsDisplayed()
        composeRule.onNodeWithText("网络开小差了").assertDoesNotExist()
    }

    @Test
    fun `a later page never repeats the cached opening post above its replies`() {
        setScreen(jumpedState())

        composeRule.onNodeWithText("the opening post").assertDoesNotExist()
        composeRule.onNodeWithText("floor 121").assertIsDisplayed()
    }

    @Test
    fun `a cached opening post can be reached from a later page`() {
        var requested: String? = null
        setScreen(jumpedState(), onJumpToFloor = { requested = it })
        composeRule.onNodeWithText("查看正文").performClick()
        assertEquals("#0", requested)
    }

    @Test
    fun `a floor jump without a cached body records the actual target floor`() {
        var position: Pair<Int, String?>? = null
        setScreen(
            jumpedState(body = null, pendingScroll = PendingScroll(page = 13, floor = "#124")),
            onReadingPositionChange = { page, floor -> position = page to floor },
        )

        composeRule.onNodeWithText("floor 124").assertIsDisplayed()
        assertEquals(13 to "#124", position)
    }

    @Test
    fun `scrolling back towards the start requests the preceding page without doing so on open`() {
        var requests = 0
        var state by mutableStateOf(jumpedState())
        composeRule.setContent {
            PlazaTheme(frostedGlass = frostedGlass) {
                PostDetailScreen(
                    state = state,
                    postUrl = "https://www.nodeseek.com/post-1-13",
                    onBack = {},
                    onOpenBrowser = {},
                    onImageClick = {},
                    onRetry = {},
                    onLoadMore = {},
                    onLoadPrevious = {
                        requests++
                        state = state.copy(isPrepending = true)
                    },
                    onVerify = {},
                )
            }
        }
        composeRule.waitForIdle()
        assertEquals(0, requests)

        val list = composeRule.onNode(hasScrollToIndexAction())
        list.performScrollToIndex(5)
        // The glass list also extends under the app bar; start on the visible content.
        list.performTouchInput { swipeDown(startY = height * 0.3f, endY = height * 0.8f) }
        composeRule.waitForIdle()

        assertEquals(1, requests)
    }

    /** This compares the scroll anchor, not the layout: the same floor must not jump after insertion. */
    @Test
    fun `prepending while the header is visible keeps the current reply at its reading position`() =
        assertHeaderPrependKeepsReply(page = 13, firstFloor = 121)

    @Test
    fun `joining page one does not move the reader onto the opening post`() =
        assertHeaderPrependKeepsReply(page = 2, firstFloor = 11)

    @Test
    fun `joining page one with a heavily segmented opening post after scrolling past the header keeps the reply anchored`() {
        val longBodyInlines = buildList {
            for (i in 1..4000) {
                add(InlineNode.Text("opening-line-$i"))
                if (i < 4000) add(InlineNode.LineBreak)
            }
        }
        val longBody = content("the opening post").copy(nodes = listOf(RichNode.Paragraph(longBodyInlines)))
        var state by mutableStateOf(
            jumpedState(page = 2, floors = (11..20).toList()).copy(body = longBody),
        )
        composeRule.setContent {
            PlazaTheme(frostedGlass = frostedGlass) {
                PostDetailScreen(
                    state = state,
                    postUrl = "https://www.nodeseek.com/post-1-2",
                    onBack = {},
                    onOpenBrowser = {},
                    onImageClick = {},
                    onRetry = {},
                    onLoadMore = {},
                    onLoadPrevious = { state = state.copy(isPrepending = true) },
                    onVerify = {},
                )
            }
        }
        // Scroll past the header so firstVisibleItemIndex >= headerItemCount, then scroll gently
        // backward within the reply stream to trigger loadPrevious while the header stays off-screen.
        composeRule.onNode(hasScrollToIndexAction()).performTouchInput {
            swipeUp(startY = bottom * 0.75f, endY = bottom * 0.45f)
        }
        composeRule.waitForIdle()
        composeRule.onNode(hasScrollToIndexAction()).performTouchInput {
            swipeDown(startY = bottom * 0.45f, endY = bottom * 0.52f)
        }
        composeRule.runOnIdle { assertEquals(true, state.isPrepending) }
        val anchorFloor = if (composeRule.onAllNodesWithText("floor 12").fetchSemanticsNodes().isNotEmpty()) {
            "floor 12"
        } else {
            "floor 13"
        }
        val before = composeRule.onNodeWithText(anchorFloor).fetchSemanticsNode().positionInRoot.y
        composeRule.runOnIdle {
            state = state.copy(
                isPrepending = false,
                firstLoadedPage = 1,
                comments = (1..10).map { content("floor $it", floor = "#$it") } + state.comments,
                commentPages = List(10) { 1 } + state.commentPages,
            )
        }
        composeRule.waitForIdle()

        val after = composeRule.onNodeWithText(anchorFloor).fetchSemanticsNode().positionInRoot.y
        assertEquals("$anchorFloor jumped into the segmented opening post on page-1 prepend", before, after, 1f)
        composeRule.onNodeWithText("opening-line-1").assertDoesNotExist()
    }

    private fun assertHeaderPrependKeepsReply(page: Int, firstFloor: Int) {
        var state by mutableStateOf(jumpedState(page = page, floors = (firstFloor until firstFloor + 10).toList()))
        composeRule.setContent {
            PlazaTheme(frostedGlass = frostedGlass) {
                PostDetailScreen(
                    state = state,
                    postUrl = "https://www.nodeseek.com/post-1-13",
                    onBack = {},
                    onOpenBrowser = {},
                    onImageClick = {},
                    onRetry = {},
                    onLoadMore = {},
                    onLoadPrevious = { state = state.copy(isPrepending = true) },
                    onVerify = {},
                )
            }
        }
        val before = composeRule.onNodeWithText("floor $firstFloor").fetchSemanticsNode().positionInRoot.y
        composeRule.onNodeWithText("floor $firstFloor").performTouchInput {
            swipeDown(startY = centerY, endY = centerY + 320f)
        }
        composeRule.runOnIdle { assertEquals(true, state.isPrepending) }
        composeRule.runOnIdle {
            state = state.copy(
                isPrepending = false,
                firstLoadedPage = page - 1,
                comments = (firstFloor - 10 until firstFloor).map { content("floor $it", floor = "#$it") } + state.comments,
                commentPages = List(10) { page - 1 } + state.commentPages,
            )
        }
        composeRule.waitForIdle()

        val after = composeRule.onNodeWithText("floor $firstFloor").fetchSemanticsNode().positionInRoot.y
        assertEquals("the reply moved when the preceding page arrived", before, after, 1f)
        composeRule.onNodeWithText("the opening post").assertDoesNotExist()
    }

    @Test
    fun `a pending jump to a deleted floor lands on the next surviving reply`() {
        setScreen(jumpedState(floors = listOf(121, 123) + (129..140), pendingScroll = PendingScroll(page = 13, floor = "#124")))
        composeRule.onNodeWithText("floor 129").assertIsDisplayed()
        composeRule.onNodeWithText("floor 121").assertDoesNotExist()
    }

    @Test
    fun `returning to floor zero lands on the opening post instead of the first reply`() {
        setScreen(jumpedState(page = 1, floors = (1..10).toList(), pendingScroll = PendingScroll(page = 1, floor = "#0")))
        composeRule.onNodeWithText("the opening post").assertIsDisplayed()
    }

    /**
     * The last leg of a notification: the page it named has arrived, and the floor on it has to be
     * the thing the reader is looking at rather than the top of the page.
     */
    @Test
    fun `a pending scroll lands on its floor once the page holding it is loaded`() {
        setScreen(jumpedState(pendingScroll = PendingScroll(page = 13, floor = "#127")))

        composeRule.onNodeWithText("floor 127").assertIsDisplayed()
        // The opening post sits above the whole page and must have scrolled off with it.
        composeRule.onNodeWithText("the opening post").assertDoesNotExist()
    }

    @Test
    fun `a same-page notification waits for the refreshed replies before consuming its jump`() {
        var state by mutableStateOf(
            jumpedState(page = 1, floors = (1..6).toList(), pendingScroll = PendingScroll(page = 1, floor = "#7"))
                .copy(isLoading = true),
        )
        var handled = 0
        composeRule.setContent {
            PlazaTheme(frostedGlass = frostedGlass) {
                PostDetailScreen(
                    state = state,
                    postUrl = "https://www.nodeseek.com/post-1-1",
                    onBack = {},
                    onOpenBrowser = {},
                    onImageClick = {},
                    onRetry = {},
                    onLoadMore = {},
                    onScrollHandled = {
                        handled++
                        state = state.copy(pendingScroll = null)
                    },
                    onVerify = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.runOnIdle { assertEquals(0, handled) }

        // Same page and same number of rows: only the refreshed floor and loading gate change.
        state = state.copy(comments = (1..5).plus(7).map { content("floor $it", floor = "#$it") })
        composeRule.waitForIdle()
        composeRule.runOnIdle { assertEquals(0, handled) }
        state = state.copy(isLoading = false)

        composeRule.onNodeWithText("floor 7").assertIsDisplayed()
        composeRule.runOnIdle { assertEquals(1, handled) }
    }

    /** A page jump with no floor named lands on the page's first floor, not back on the opening post. */
    @Test
    fun `a pending scroll to a page lands on that page's first floor`() {
        setScreen(jumpedState(pendingScroll = PendingScroll(page = 13)))

        composeRule.onNodeWithText("floor 121").assertIsDisplayed()
        composeRule.onNodeWithText("the opening post").assertDoesNotExist()
    }

    /**
     * Both pages hold ten floors, so nothing about the *size* of the list changes when one replaces
     * the other. Waiting on the comment count is what made a jump between two equal-length pages
     * arrive and then sit there without scrolling.
     */
    @Test
    fun `a jump between two pages of the same length still scrolls`() {
        var state by mutableStateOf(
            jumpedState(
                floors = (41..50).toList(),
                page = 5,
                pendingScroll = null,
            ),
        )
        composeRule.setContent {
            PlazaTheme(frostedGlass = frostedGlass) {
                PostDetailScreen(
                    state = state,
                    postUrl = "https://www.nodeseek.com/post-1-5",
                    onBack = {},
                    onOpenBrowser = {},
                    onImageClick = {},
                    onRetry = {},
                    onLoadMore = {},
                    onVerify = {},
                )
            }
        }
        composeRule.onNodeWithText("floor 41").assertIsDisplayed()

        // The order the ViewModel produces: the request to scroll is set when the fetch returns, and
        // the page it asked for arrives afterwards, on Room's own emission.
        state = state.copy(pendingScroll = PendingScroll(page = 13, floor = "#127"))
        composeRule.waitForIdle()
        state = jumpedState(pendingScroll = PendingScroll(page = 13, floor = "#127"))

        composeRule.onNodeWithText("floor 127").assertIsDisplayed()
    }

    /**
     * A notification about a floor on page 1 — most of them, since most threads are one page long.
     *
     * The empty state a thread opens in already claims to hold page 1, so the request was answered
     * against a list with no floors in it: the screen scrolled to index 0, reported the scroll done,
     * and the floors arriving a moment later found nothing left asking to be scrolled to. The reader
     * was left at the top of the post, which is exactly where they would have landed without the
     * floor in the first place.
     */
    @Test
    fun `a pending scroll to a floor on page one waits for that page to arrive`() {
        // The ViewModel's own first emission: the request to scroll is set before anything has been
        // fetched, so the list is empty and its "loaded pages" are still the default 1..1.
        var state by mutableStateOf(
            PostDetailUiState(
                title = "a thread",
                pendingScroll = PendingScroll(page = 1, floor = "#7"),
            ),
        )
        composeRule.setContent {
            PlazaTheme(frostedGlass = frostedGlass) {
                PostDetailScreen(
                    state = state,
                    postUrl = "https://www.nodeseek.com/post-1-1",
                    onBack = {},
                    onOpenBrowser = {},
                    onImageClick = {},
                    onRetry = {},
                    onLoadMore = {},
                    // What the ViewModel does with it, and what makes consuming the request against
                    // an empty list unrecoverable rather than merely early.
                    onScrollHandled = { state = state.copy(pendingScroll = null) },
                    onVerify = {},
                )
            }
        }
        composeRule.waitForIdle()

        state = state.copy(
            body = content("the opening post"),
            comments = (1..10).map { content("floor $it", floor = "#$it") },
            commentPages = List(10) { 1 },
            totalPages = 4,
            hasNextPage = true,
        )

        composeRule.onNodeWithText("floor 7").assertIsDisplayed()
    }

    /**
     * A notification about floor #127 opens page 13, and the site serves the opening post on page 1
     * alone — so a thread nobody had read before arrives with floors and no body. The page bar was
     * gated on that body, which left this read with no control that could go back for page 1.
     */
    @Test
    fun `a later-page read without a cached body can jump back to the opening post`() {
        var requested: String? = null
        setScreen(jumpedState(body = null), onJumpToFloor = { requested = it })
        composeRule.onNodeWithContentDescription("正在读第 121 楼，点击跳楼").performClick()
        composeRule.onAllNodesWithText("查看正文")[1].performClick()
        assertEquals("#0", requested)
    }

    /** A spent mark says so on its tile, and the tile no longer spends. */
    @Test
    fun `a spent mark's tile is marked and inert`() {
        val sent = mutableListOf<ReactionAction>()
        setScreen(
            signedInState(PostReactions(dislikeCount = 1, disliked = true)),
            onReact = { _, action -> sent += action },
        )

        composeRule.onNodeWithContentDescription("楼层操作").performClick()
        composeRule.onNodeWithText("已表态").assertIsDisplayed()
        composeRule.onNodeWithText("点踩").performClick()

        composeRule.onAllNodesWithText("是否反对该楼层？这将消耗你两个鸡腿，且不能撤销。").assertCountEquals(0)
        assert(sent.isEmpty()) { "sent $sent" }
    }

    /**
     * A long press on a floor's text selects it and nothing else; the panel answers the header.
     *
     * The card used to listen for the long press as a whole, and a selection's own long press does
     * not consume the pointer — so a press on the text started a selection and raised the panel over
     * it in the same gesture.
     */
    @Test
    @Config(shadows = [NoopMagnifier::class])
    fun `a long press on a floor's text does not open its panel`() {
        setScreen(
            PostDetailUiState(
                title = "t",
                body = content("the opening post", author = "op", reactions = PostReactions()),
                comments = listOf(content("a reply to hold", author = "nssk", floor = "#12", reactions = PostReactions())),
                isSignedIn = true,
            ),
        )

        composeRule.onNodeWithText("a reply to hold").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("复制正文").assertCountEquals(0)

        composeRule.onNodeWithText("12楼").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("回复 nssk").assertIsDisplayed()
    }

    /**
     * The title selects in place, so the opening floor's panel must stand down for that press: the
     * header carries the panel's long press, and the title sits inside it.
     */
    @Test
    @Config(shadows = [NoopMagnifier::class])
    fun `a long press on the title does not open the opening floor panel`() {
        setScreen(
            PostDetailUiState(
                title = "标题长按选中",
                body = content("the opening post", author = "op", reactions = PostReactions()),
                isSignedIn = true,
            ),
        )

        composeRule.onNodeWithText("标题长按选中").performTouchInput { longClick() }
        composeRule.waitForIdle()

        composeRule.onAllNodesWithText("选择并复制标题").assertCountEquals(0)
        composeRule.onAllNodesWithText("引用这一楼").assertCountEquals(0)
    }

    @Test
    fun `author lookups follow actually visible reply keys instead of the entire loaded thread`() {
        val seen = mutableListOf<Set<Long>>()
        val state = jumpedState(floors = (121..160).toList()).let { thread ->
            thread.copy(comments = thread.comments.mapIndexed { index, reply -> reply.copy(authorUid = 1000L + index) })
        }
        setScreen(state, onVisibleAuthorsChange = { seen += it })
        composeRule.waitUntil(5_000) { seen.any { it.isNotEmpty() } }
        val first = seen.last { it.isNotEmpty() }
        org.junit.Assert.assertTrue(first.size < 40)
        org.junit.Assert.assertFalse(first.contains(1039))
        // Two header rows, then the last of forty replies.
        composeRule.onNode(hasScrollToIndexAction()).performScrollToIndex(41)
        composeRule.waitUntil(5_000) { seen.lastOrNull()?.contains(1039) == true }
        org.junit.Assert.assertFalse(seen.last().contains(1000))
    }

    @Test
    fun `visible author keys survive a prepend and do not load collapsed blocked accounts`() {
        val before = jumpedState(floors = listOf(121, 122)).let { thread ->
            thread.copy(comments = thread.comments.mapIndexed { index, reply -> reply.copy(authorUid = 121L + index) })
        }
        val visibleKey = before.comments[1].commentId!!
        val after = before.copy(comments = listOf(content("earlier", floor = "#120").copy(authorUid = 99)) + before.comments)
        assertEquals(setOf(122L), after.visibleReplyAuthorUids(setOf(visibleKey)))
        val blocked = after.copy(comments = after.comments.map { it.copy(isBlocked = true) })
        assertEquals(emptySet<Long>(), blocked.visibleReplyAuthorUids(setOf(visibleKey)))
        assertEquals(setOf(122L), blocked.copy(showBlockedContent = true).visibleReplyAuthorUids(setOf(visibleKey)))
    }

    /** One page of a long thread, loaded on its own — what a jump or a notification produces. */
    private fun jumpedState(
        floors: List<Int> = (121..130).toList(),
        page: Int = 13,
        pendingScroll: PendingScroll? = null,
        /** Null is a thread nobody had cached: the site puts the opening post on page 1 only. */
        body: PostContent? = content("the opening post"),
    ) = PostDetailUiState(
        title = "a long thread",
        body = body,
        comments = floors.map { content("floor $it", floor = "#$it") },
        commentPages = List(floors.size) { page },
        firstLoadedPage = page,
        lastLoadedPage = page,
        totalPages = 40,
        hasNextPage = true,
        pendingScroll = pendingScroll,
    )
    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "glass={0}")
        fun modes() = listOf(false, true)
    }
}
