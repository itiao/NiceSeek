package io.github.nodyssey.ui.postlist

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.text.contextmenu.provider.LocalTextContextMenuDropdownProvider
import androidx.compose.foundation.text.contextmenu.provider.LocalTextContextMenuToolbarProvider
import androidx.compose.foundation.text.contextmenu.provider.TextContextMenuDataProvider
import androidx.compose.foundation.text.contextmenu.provider.TextContextMenuProvider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.down
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.up
import androidx.compose.ui.text.TextLayoutResult
import androidx.paging.LoadState
import androidx.paging.LoadStates
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.PagingSource
import androidx.paging.PagingState
import androidx.paging.cachedIn
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import io.github.nodyssey.data.Board
import io.github.nodyssey.data.FeedPost
import io.github.nodyssey.data.settings.DisplayDensity
import io.github.nodyssey.model.FeedSort
import io.github.nodyssey.model.PostContent
import io.github.nodyssey.model.PostSummary
import io.github.nodyssey.ui.common.LocalDisplayDensity
import io.github.nodyssey.ui.common.LocalRestoredAndroidControls
import io.github.nodyssey.ui.common.PageJumpRail
import io.github.nodyssey.ui.common.PostTitleText
import io.github.nodyssey.ui.common.postCardTitleStyle
import io.github.nodyssey.ui.common.rememberTitlePressClaim
import io.github.nodyssey.ui.navigation.FloatingGlassTestContent
import io.github.nodyssey.ui.navigation.TopLevelDestination
import io.github.nodyssey.ui.richtext.PostRichContent
import io.github.plaza.core.net.SiteError
import io.github.plaza.core.net.SiteException
import io.github.plaza.core.richtext.InlineNode
import io.github.plaza.core.richtext.RichNode
import io.github.plaza.designsys.component.LayerCard
import io.github.plaza.designsys.theme.PlazaTheme
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Screen-level tests for the list.
 *
 * These run on Robolectric so CI needs no emulator, and they exercise the *stateless* screen with
 * hand-built [PagingData] — the Route/Screen split is what makes that possible.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
// The design targets a 360×800dp compact phone; Robolectric's default window is far
// shorter than any real device and would fail screens that fit fine in the hand.
@Config(qualifiers = "w360dp-h800dp")
class PostListScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    /** Stands in for the platform's selection toolbar, which Robolectric has no window for. */
    private class RecordingToolbar : TextContextMenuProvider {
        var shown = false

        override suspend fun showTextContextMenu(dataProvider: TextContextMenuDataProvider) {
            shown = true
            awaitCancellation()
        }
    }

    /** Count actual transitions of this board's retained list from a scrolled position to its top. */
    @Composable
    private fun CountReturnToTop(state: LazyListState, onReturnToTop: () -> Unit) {
        LaunchedEffect(state) {
            var wasScrolled = state.firstVisibleItemIndex > 0 || state.firstVisibleItemScrollOffset > 0
            snapshotFlow { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset }
                .collect { (index, offset) ->
                    val atTop = index == 0 && offset == 0
                    if (wasScrolled && atTop) onReturnToTop()
                    wasScrolled = !atTop
                }
        }
    }

    private val boards =
        listOf(
            Board(null, "综合", null),
            Board("daily", "日常", null),
            Board("tech", "技术", null),
        )

    private fun feedPost(
        postId: Long,
        title: String,
        page: Int? = null,
    ) = FeedPost(
        summary =
        PostSummary(
            postId = postId,
            title = title,
            authorName = "tester",
            authorUid = 1,
            avatarUrl = null,
            categoryTitle = "日常",
            categorySlug = "daily",
            viewCount = 100,
            commentCount = 12,
            lastActiveText = "1分钟前",
            lastActiveTitle = null,
            isPinned = false,
            isLocked = false,
            isAwarded = false,
        ),
        isRead = false,
        newCommentCount = 0,
        page = page,
    )

    private fun previewBody(text: String) =
        PostContent(
            commentId = null,
            floor = null,
            authorName = "tester",
            authorUid = 1,
            avatarUrl = null,
            isOriginalPoster = true,
            badges = emptyList(),
            createdAtText = null,
            createdAtTitle = null,
            categoryTitle = "日常",
            nodes = listOf(RichNode.Paragraph(listOf(InlineNode.Text(text)))),
        )

    private fun textLayoutOf(text: String): TextLayoutResult {
        val node = composeRule.onNodeWithText(text, substring = false).fetchSemanticsNode()
        val results = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        assertEquals("Expected one text layout result for the exact text '$text'", 1, results.size)
        return results.single()
    }

    /** Renders the screen with a paging stream in an explicit load state. */
    private fun setScreen(
        posts: List<FeedPost>,
        refresh: LoadState = LoadState.NotLoading(false),
        append: LoadState = LoadState.NotLoading(true),
        state: PostListUiState = PostListUiState(boards = boards),
        onBoardClick: (String?) -> Unit = {},
        onRecoverInBrowser: (String) -> Unit = {},
        onGoToPage: (Int) -> Unit = {},
        onFindPageRow: suspend (Int) -> Int? = { null },
        feedStates: HomeFeedStates? = null,
        onSortChange: (FeedSort) -> Unit = {},
        onPostClick: (FeedPost) -> Unit = {},
        onPostPreview: (FeedPost) -> Unit = {},
        restoredAndroidControls: Boolean = false,
    ) {
        composeRule.setContent {
            PlazaTheme {
                ScreenUnderTest(
                    posts = posts,
                    refresh = refresh,
                    append = append,
                    state = state,
                    onPostClick = onPostClick,
                    onPostPreview = onPostPreview,
                    onBoardClick = onBoardClick,
                    onSortChange = onSortChange,
                    onRecoverInBrowser = onRecoverInBrowser,
                    onGoToPage = onGoToPage,
                    onFindPageRow = onFindPageRow,
                    feedStates = feedStates ?: rememberSaveable(saver = HomeFeedStates.Saver) { HomeFeedStates() },
                    restoredAndroidControls = restoredAndroidControls,
                )
            }
        }
    }

    @Composable
    private fun ScreenUnderTest(
        posts: List<FeedPost>,
        refresh: LoadState,
        append: LoadState,
        state: PostListUiState,
        feedStates: HomeFeedStates? = null,
        onPostClick: (FeedPost) -> Unit,
        onPostPreview: (FeedPost) -> Unit = {},
        onBoardClick: (String?) -> Unit,
        onSortChange: (FeedSort) -> Unit,
        onRecoverInBrowser: (String) -> Unit,
        reselectRequests: Int = 0,
        onGoToPage: (Int) -> Unit = {},
        onFindPageRow: suspend (Int) -> Int? = { null },
        restoredAndroidControls: Boolean = false,
        mediatorRefresh: LoadState? = null,
    ) {
        // Remembered rather than rebuilt: the pager asks for a board's rows every time the page
        // recomposes, and a new flow instance each time would hand back a new presenter each time.
        val feed =
            remember(posts, refresh, append, mediatorRefresh) {
                flowOf(
                    PagingData.from(
                        data = posts,
                        sourceLoadStates =
                        LoadStates(
                            refresh = refresh,
                            prepend = LoadState.NotLoading(true),
                            append = append,
                        ),
                        mediatorLoadStates = mediatorRefresh?.let {
                            LoadStates(
                                refresh = it,
                                prepend = LoadState.NotLoading(true),
                                append = LoadState.NotLoading(true),
                            )
                        },
                    ),
                )
            }
        CompositionLocalProvider(LocalRestoredAndroidControls provides restoredAndroidControls) {
            PostListScreen(
                state = state,
                // Every board shows the same rows here; which board is selected is what the tests vary.
                postsFor = { feed.collectAsLazyPagingItems() },
                feedStates = feedStates ?: rememberSaveable(saver = HomeFeedStates.Saver) { HomeFeedStates() },
                onPostClick = onPostClick,
                onPostPreview = onPostPreview,
                onBoardClick = onBoardClick,
                onSortChange = onSortChange,
                onSignInClick = {},
                onRecoverInBrowser = onRecoverInBrowser,
                onGoToPage = onGoToPage,
                onFindPageRow = onFindPageRow,
                reselectRequests = reselectRequests,
            )
        }
    }

    /**
     * 左右滑动切换板块: the boards are pages, in the strip's own order, so 综合 steps to 日常 rather
     * than to whichever board the site happens to list second.
     */
    @Test
    fun `compact display density shortens feed post title line box`() {
        var density by mutableStateOf(DisplayDensity.STANDARD)
        val title = "这是一个很长的首页帖子标题，用来验证紧凑密度确实压缩信息流卡片显示高度。".repeat(3)
        composeRule.setContent {
            PlazaTheme {
                CompositionLocalProvider(LocalDisplayDensity provides density) {
                    PostRow(post = feedPost(42, title), onClick = {})
                }
            }
        }
        val titleNode = composeRule.onNodeWithText(title, useUnmergedTree = true)
        val standardHeight = titleNode.fetchSemanticsNode().boundsInRoot.height
        composeRule.runOnIdle { density = DisplayDensity.COMPACT }
        val compactHeight = titleNode.fetchSemanticsNode().boundsInRoot.height
        assertTrue("Compact title should occupy fewer lines: standard=$standardHeight compact=$compactHeight", compactHeight < standardHeight)
    }

    @Test
    fun `long press leaves the preview open and an outside tap dismisses it`() {
        val post = feedPost(42, "preview target")
        var previewOpen by mutableStateOf(false)
        var postClicks = 0
        var releaseObserved = false
        var previewOpenedBeforeRelease = false
        val dismissPreview = { previewOpen = false }
        composeRule.setContent {
            PlazaTheme {
                CompositionLocalProvider(LocalRestoredAndroidControls provides true) {
                    Box(Modifier.fillMaxSize()) {
                        PostRow(
                            post = post,
                            onClick = { postClicks++ },
                            onLongClick = {
                                if (!releaseObserved) previewOpenedBeforeRelease = true
                                previewOpen = true
                            },
                        )
                        if (previewOpen) {
                            PostPreviewOverlay(
                                post = post,
                                body = null,
                                loading = false,
                                loadFailed = false,
                                onDismiss = dismissPreview,
                                onOpenPost = { postClicks++ },
                            )
                        }
                    }
                }
            }
        }

        // The title takes a held press of its own now (see the title selection tests); the card's
        // preview press is the rest of the card, so hold the author line.
        val previewTarget = composeRule.onNodeWithText("tester")
        previewTarget.performTouchInput {
            down(center)
            advanceEventTime(1_000)
            releaseObserved = true
            up()
        }

        assertEquals("The preview must wait until the long-press pointer is released", false, previewOpenedBeforeRelease)
        composeRule.onNode(isDialog()).assertIsDisplayed()
        composeRule.onNodeWithText("查看详情").assertIsDisplayed()
        assertEquals("A long press must not open the full thread", 0, postClicks)
        composeRule.onNode(isDialog()).performTouchInput { click(Offset(1f, 1f)) }
        composeRule.onNodeWithText("查看详情").assertDoesNotExist()
    }

    /**
     * A held press on a title starts a selection in place, and the card underneath must not act on
     * the same release — see `TitlePressClaim`.
     *
     * sdk 27 and a stand-in toolbar keep Robolectric out of the platform's magnifier and floating
     * toolbar, which it cannot host; `LinkSelectionCopyTest` in `:designsys` makes the same two
     * accommodations. The recording toolbar is what proves the press selected something at all.
     */
    @Config(sdk = [27])
    @Test
    fun `long press on a feed title selects it without opening the preview or the thread`() {
        val title = "长按标题选择复制"
        val toolbar = RecordingToolbar()
        var previewOpened = 0
        var postClicks = 0
        composeRule.setContent {
            PlazaTheme {
                CompositionLocalProvider(
                    LocalRestoredAndroidControls provides true,
                    LocalTextContextMenuToolbarProvider provides toolbar,
                    LocalTextContextMenuDropdownProvider provides toolbar,
                ) {
                    PostRow(
                        post = feedPost(42, title),
                        onClick = { postClicks++ },
                        onLongClick = { previewOpened++ },
                    )
                }
            }
        }

        composeRule.onNodeWithText(title, useUnmergedTree = true).performTouchInput { longClick() }
        composeRule.waitForIdle()

        assertTrue("A held press on the title must start a selection", toolbar.shown)
        assertEquals("The card's own long press must not open the preview under the title", 0, previewOpened)
        assertEquals("A long press must not open the thread either", 0, postClicks)
    }

    @Test
    fun `tapping a feed title still opens the post`() {
        val title = "点击标题仍然进帖子"
        var postClicks = 0
        composeRule.setContent {
            PlazaTheme {
                CompositionLocalProvider(LocalRestoredAndroidControls provides true) {
                    PostRow(post = feedPost(42, title), onClick = { postClicks++ }, onLongClick = {})
                }
            }
        }

        composeRule.onNodeWithText(title, useUnmergedTree = true).performClick()

        assertEquals("A title is still part of the card it opens", 1, postClicks)
    }

    @Config(sdk = [27])
    @Test
    fun `a held title inside a plain card does not also open the card`() {
        val title = "卡片里长按标题"
        val toolbar = RecordingToolbar()
        var cardClicks = 0
        composeRule.setContent {
            PlazaTheme {
                CompositionLocalProvider(
                    LocalTextContextMenuToolbarProvider provides toolbar,
                    LocalTextContextMenuDropdownProvider provides toolbar,
                ) {
                    val claim = rememberTitlePressClaim()
                    LayerCard(onClick = { if (!claim.take()) cardClicks++ }) {
                        PostTitleText(title = title, style = postCardTitleStyle(), claim = claim)
                    }
                }
            }
        }

        composeRule.onNodeWithText(title, useUnmergedTree = true).performTouchInput { longClick() }
        composeRule.waitForIdle()

        assertTrue("A held press on the title must start a selection", toolbar.shown)
        assertEquals("The card's tap belongs to the title's held press", 0, cardClicks)
    }

    @Test
    fun `preview card is vertically centered with symmetric side margins`() {
        composeRule.setContent {
            PlazaTheme(frostedGlass = true) {
                PostPreviewOverlay(
                    post = feedPost(42, "centered preview"),
                    body = null,
                    loading = true,
                    loadFailed = false,
                    onDismiss = {},
                    onOpenPost = {},
                )
            }
        }

        val dialogNode = composeRule.onNode(isDialog()).fetchSemanticsNode()
        val cardNode = composeRule.onNodeWithTag("post-preview-card").fetchSemanticsNode()
        val dialogBounds = dialogNode.boundsInRoot
        val cardBounds = cardNode.boundsInRoot
        val leftMargin = cardBounds.left - dialogBounds.left
        val rightMargin = dialogBounds.right - cardBounds.right

        assertEquals("The preview card must be vertically centered in its dialog", dialogBounds.center.y, cardBounds.center.y, 2f)
        assertEquals("The preview card must have symmetric side margins", leftMargin, rightMargin, 2f)
    }

    @Test
    fun `opening a preview link dismisses the dialog before navigating`() {
        val post = feedPost(42, "preview link target")
        val body =
            previewBody("open channel").copy(
                nodes = listOf(RichNode.Paragraph(listOf(InlineNode.Link("open channel", "https://example.com/channel")))),
            )
        var previewOpen by mutableStateOf(true)
        val actions = mutableListOf<String>()
        composeRule.setContent {
            PlazaTheme {
                if (previewOpen) {
                    PostPreviewOverlay(
                        post = post,
                        body = body,
                        loading = false,
                        loadFailed = false,
                        onDismiss = {
                            actions += "dismiss"
                            previewOpen = false
                        },
                        onOpenPost = {},
                        onOpenContentUrl = { actions += "open:$it" },
                    )
                }
            }
        }
        composeRule.waitForIdle()
        val linkNode = composeRule.onNodeWithText("open channel", useUnmergedTree = true)
        val linkLayoutResults = mutableListOf<TextLayoutResult>()
        linkNode.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(linkLayoutResults)
        val linkLayout = linkLayoutResults.single()
        val linkGlyphBounds = linkLayout.getBoundingBox(0)
        linkNode.performTouchInput {
            click(Offset(linkGlyphBounds.center.x, linkGlyphBounds.center.y))
        }
        composeRule.waitForIdle()

        assertEquals(listOf("dismiss", "open:https://example.com/channel"), actions)
        composeRule.onNodeWithText("查看详情").assertDoesNotExist()
    }

    @Test
    fun `long press in the Android feed opens preview without opening the thread`() {
        val post = feedPost(42, "feed long-press target")
        var previewPostId: Long? = null
        var postClicks = 0
        setScreen(
            posts = listOf(post),
            restoredAndroidControls = true,
            onPostClick = { postClicks++ },
            onPostPreview = { previewPostId = it.summary.postId },
        )

        composeRule.onNodeWithText("feed long-press target").performTouchInput {
            down(center)
            advanceEventTime(2_000)
            up()
        }

        assertEquals("The real feed row must forward long-press to preview", 42L, previewPostId)
        assertEquals("A long press must not fall through to normal thread navigation", 0, postClicks)
    }

    @Test
    fun `short tap in the Android feed still opens the thread`() {
        val post = feedPost(42, "feed tap target")
        var previewPostId: Long? = null
        var postClicks = 0
        setScreen(
            posts = listOf(post),
            restoredAndroidControls = true,
            onPostClick = { postClicks++ },
            onPostPreview = { previewPostId = it.summary.postId },
        )

        composeRule.onNodeWithText("feed tap target").performClick()

        assertEquals("A short tap must not show the preview", null, previewPostId)
        assertEquals("A short tap must keep the existing thread-opening action", 1, postClicks)
    }

    @Test
    fun `drag before the long-press threshold does not open preview or thread`() {
        val post = feedPost(42, "feed drag target")
        var previewPostId: Long? = null
        var postClicks = 0
        setScreen(
            posts = listOf(post),
            restoredAndroidControls = true,
            onPostClick = { postClicks++ },
            onPostPreview = { previewPostId = it.summary.postId },
        )

        composeRule.onNodeWithText("feed drag target").performTouchInput {
            down(center)
            advanceEventTime(100)
            moveBy(Offset(80f, 0f), delayMillis = 100)
            up()
        }

        assertEquals("A drag before long-press recognition must not preview a post", null, previewPostId)
        assertEquals("A drag must not become a tap on release", 0, postClicks)
    }

    @Test
    fun `preview body matches post title size when app reading size changes`() {
        val text = "预览正文与标题字号一致。".repeat(16)
        val body = previewBody(text)
        var fontScale by mutableFloatStateOf(1f)
        var previewStyleProbeLayout by mutableStateOf<TextLayoutResult?>(null)
        composeRule.setContent {
            PlazaTheme(fontScale = fontScale, frostedGlass = true) {
                Column {
                    Text("theme-size-probe", style = MaterialTheme.typography.bodyLarge)
                    Text("post-title-size-probe", style = postCardTitleStyle())
                    Text(
                        text = "preview-style-probe",
                        style = postPreviewBodyTextStyle(),
                        onTextLayout = { previewStyleProbeLayout = it },
                    )
                    PostPreviewOverlay(
                        post = feedPost(42, "preview font size"),
                        body = body,
                        loading = false,
                        loadFailed = false,
                        onDismiss = {},
                        onOpenPost = {},
                    )
                }
            }
        }

        val defaultThemeSize = textLayoutOf("theme-size-probe").layoutInput.style.fontSize.value
        val defaultTitleSize = textLayoutOf("post-title-size-probe").layoutInput.style.fontSize.value
        val defaultBodyLayout = requireNotNull(previewStyleProbeLayout).layoutInput
        val defaultSize = defaultBodyLayout.style.fontSize.value
        composeRule.runOnIdle { fontScale = 1.5f }
        val enlargedThemeSize = textLayoutOf("theme-size-probe").layoutInput.style.fontSize.value
        val enlargedTitleSize = textLayoutOf("post-title-size-probe").layoutInput.style.fontSize.value
        val enlargedBodyLayout = requireNotNull(previewStyleProbeLayout).layoutInput
        val enlargedSize = enlargedBodyLayout.style.fontSize.value

        assertTrue("Theme typography should reflect the selected reading size: $defaultThemeSize -> $enlargedThemeSize", enlargedThemeSize > defaultThemeSize)
        assertEquals(
            "Preview body should match the post title at the default reading size",
            defaultTitleSize,
            defaultSize,
            0.05f,
        )
        assertEquals(
            "Preview body should match the post title after changing the app reading size",
            enlargedTitleSize,
            enlargedSize,
            0.05f,
        )
    }

    @Test
    fun `rich content uses post title size for preview body style`() {
        val text = "预览正文与标题字号一致。".repeat(16)
        val body = previewBody(text)
        composeRule.setContent {
            PlazaTheme(frostedGlass = true) {
                Surface {
                    Column {
                        Text("post-title-size-probe", style = postCardTitleStyle())
                        PostRichContent(
                            nodes = body.nodes,
                            onLinkClick = {},
                            onImageClick = {},
                            textStyle = postPreviewBodyTextStyle(),
                            selectable = false,
                        )
                    }
                }
            }
        }

        val titleSize = textLayoutOf("post-title-size-probe").layoutInput.style.fontSize.value
        val layout = textLayoutOf(text).layoutInput
        assertEquals("Rich content should use the same font size as the post title", titleSize, layout.style.fontSize.value, 0.05f)
    }

    @Test
    fun `long press preview is gated off outside the Android shell`() {
        var previewOpened = false
        composeRule.setContent {
            PlazaTheme {
                PostRow(
                    post = feedPost(42, "non-Android target"),
                    onClick = {},
                    onLongClick = { previewOpened = true },
                )
            }
        }

        // Anywhere on the card but the title: the title's own long press is not the shell's.
        composeRule.onNodeWithText("tester").performTouchInput { longClick() }

        assertEquals(false, previewOpened)
    }

    @Test
    fun `swiping the feed sideways selects the next board`() {
        var slug: String? = "unset"
        setScreen((1..40).map { feedPost(it.toLong(), "post $it") }, onBoardClick = { slug = it })

        feedList().performTouchInput { swipeLeft() }
        composeRule.waitForIdle()

        assertEquals("daily", slug)
    }

    @Test
    fun `the feed still scrolls vertically after swiping to another board`() {
        val posts = (1..40).map { feedPost(it.toLong(), "post $it") }
        val feedStates = HomeFeedStates()
        val frontPageListState = feedStates.listState(null, FeedSort.LAST_REPLY)
        val dailyListState = feedStates.listState("daily", FeedSort.LAST_REPLY)
        var state by mutableStateOf(PostListUiState(boards = boards))
        composeRule.setContent {
            PlazaTheme {
                ScreenUnderTest(
                    posts = posts,
                    refresh = LoadState.NotLoading(false),
                    append = LoadState.NotLoading(true),
                    state = state,
                    feedStates = feedStates,
                    onPostClick = {},
                    onBoardClick = { slug -> state = state.copy(categorySlug = slug) },
                    onSortChange = {},
                    onRecoverInBrowser = {},
                    restoredAndroidControls = true,
                )
            }
        }

        feedList().performTouchInput { swipeUp() }
        composeRule.runOnIdle {
            assertTrue(frontPageListState.firstVisibleItemIndex > 0 || frontPageListState.firstVisibleItemScrollOffset > 0)
        }

        composeRule.onRoot().performTouchInput { swipeLeft() }
        composeRule.waitForIdle()
        assertEquals("daily", state.categorySlug)

        feedList().performTouchInput { swipeUp() }

        composeRule.runOnIdle {
            assertTrue(
                dailyListState.firstVisibleItemIndex > 0 || dailyListState.firstVisibleItemScrollOffset > 0,
            )
        }
    }

    @Test
    fun `Android board pager wraps from first to last and back`() {
        val posts = (1..40).map { feedPost(it.toLong(), "post $it") }
        var state by mutableStateOf(PostListUiState(boards = boards))
        composeRule.setContent {
            PlazaTheme {
                ScreenUnderTest(
                    posts = posts,
                    refresh = LoadState.NotLoading(false),
                    append = LoadState.NotLoading(true),
                    state = state,
                    feedStates = HomeFeedStates(),
                    onPostClick = {},
                    onBoardClick = { slug -> state = state.copy(categorySlug = slug) },
                    onSortChange = {},
                    onRecoverInBrowser = {},
                    restoredAndroidControls = true,
                )
            }
        }

        feedList().performTouchInput { swipeRight() }
        composeRule.waitForIdle()
        assertEquals("tech", state.categorySlug)

        feedList().performTouchInput { swipeLeft() }
        composeRule.waitForIdle()
        assertEquals(null, state.categorySlug)
    }

    /** Non-Android pager behavior stays finite at 综合. */
    @Test
    fun `swiping back from the first board stays put`() {
        var reported: String? = "unset"
        setScreen((1..40).map { feedPost(it.toLong(), "post $it") }, onBoardClick = { reported = it })

        feedList().performTouchInput { swipeRight() }
        composeRule.waitForIdle()

        assertEquals("unset", reported)
    }

    /**
     * A board change is navigation, not a refresh or a request to jump the reader to the top.
     * Count real PagingSource refresh loads and observe the front-page list state itself, rather than
     * inferring either behavior from recomposition.
     */
    @Test
    fun `switching boards neither refreshes nor scrolls the current feed to top`() {
        val posts = (1..40).map { feedPost(it.toLong(), "post $it") }
        var refreshes = 0
        val pager =
            Pager(PagingConfig(pageSize = 20, enablePlaceholders = false)) {
                object : PagingSource<Int, FeedPost>() {
                    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, FeedPost> {
                        if (params is LoadParams.Refresh) refreshes++
                        return LoadResult.Page(posts, prevKey = null, nextKey = null)
                    }
                    override fun getRefreshKey(state: PagingState<Int, FeedPost>): Int? = null
                }
            }
        val feedStates = HomeFeedStates()
        val frontPageListState = feedStates.listState(null, FeedSort.LAST_REPLY)
        var topJumps by mutableIntStateOf(0)
        var state by mutableStateOf(PostListUiState(boards = boards))
        composeRule.setContent {
            PlazaTheme {
                val scope = rememberCoroutineScope()
                val feed = remember { pager.flow.cachedIn(scope) }
                CountReturnToTop(frontPageListState) { topJumps++ }
                PostListScreen(
                    state = state,
                    postsFor = { feed.collectAsLazyPagingItems() },
                    feedStates = feedStates,
                    onPostClick = {},
                    onBoardClick = { slug -> state = state.copy(categorySlug = slug) },
                    onSortChange = {},
                    onSignInClick = {},
                    onRecoverInBrowser = {},
                )
            }
        }

        composeRule.onNodeWithText("post 1").assertIsDisplayed()
        assertEquals(1, refreshes)
        feedList().performScrollToIndex(20)
        composeRule.onNodeWithText("post 21").assertIsDisplayed()
        composeRule.runOnIdle { state = state.copy(categorySlug = "tech") }
        composeRule.onNodeWithText("post 1").assertIsDisplayed()
        composeRule.runOnIdle { state = state.copy(categorySlug = null) }
        composeRule.onNodeWithText("post 21").assertIsDisplayed()
        composeRule.runOnIdle {
            assertEquals("Switching sections must not refresh the feed", 1, refreshes)
            assertEquals("Switching sections must not jump the retained list to top", 0, topJumps)
            assertTrue(frontPageListState.firstVisibleItemIndex > 0)
        }
    }

    /**
     * Reading a thread and coming back must land where the list was left.
     *
     * Opening a thread takes this screen out of the composition, so returning restores it the same way
     * a saved instance state does — which is exactly what [StateRestorationTester] emulates. The
     * regression this guards is a scroll-to-top effect that cannot tell that restore apart from the
     * user picking a different board.
     */
    @Test
    fun `a restored list stays where it was scrolled to`() {
        val restorationTester = StateRestorationTester(composeRule)
        val posts = (1..40).map { feedPost(it.toLong(), "post $it") }
        restorationTester.setContent {
            PlazaTheme {
                ScreenUnderTest(
                    posts = posts,
                    refresh = LoadState.NotLoading(false),
                    append = LoadState.NotLoading(true),
                    state = PostListUiState(boards = boards),
                    onPostClick = {},
                    onBoardClick = {},
                    onSortChange = {},
                    onRecoverInBrowser = {},
                )
            }
        }

        feedList().performScrollToIndex(20)
        composeRule.onNodeWithText("post 21").assertIsDisplayed()

        restorationTester.emulateSavedInstanceStateRestore()

        composeRule.onNodeWithText("post 21").assertIsDisplayed()
    }

    /**
     * A thread replaces the compact list entry's composition, but it must not replace the list state.
     * The navigation host owns that state for as long as the home stack exists.
     */
    @Test
    fun `leaving the list composition and returning keeps the exact position`() {
        val posts = (1..40).map { feedPost(it.toLong(), "post $it") }
        var showingList by mutableStateOf(true)
        val retainedStates = HomeFeedStates()
        val retainedListState = retainedStates.listState(null, FeedSort.LAST_REPLY)
        composeRule.setContent {
            PlazaTheme {
                if (showingList) {
                    ScreenUnderTest(
                        posts = posts,
                        refresh = LoadState.NotLoading(false),
                        append = LoadState.NotLoading(true),
                        state = PostListUiState(boards = boards),
                        feedStates = retainedStates,
                        onPostClick = {},
                        onBoardClick = {},
                        onSortChange = {},
                        onRecoverInBrowser = {},
                    )
                } else {
                    androidx.compose.material3.Text("thread detail")
                }
            }
        }

        feedList().performScrollToIndex(20)
        composeRule.onNodeWithText("post 21").assertIsDisplayed()
        composeRule.runOnIdle { assertEquals(20, retainedListState.firstVisibleItemIndex) }

        composeRule.runOnIdle { showingList = false }
        composeRule.onNodeWithText("thread detail").assertIsDisplayed()
        composeRule.runOnIdle { showingList = true }

        composeRule.onNodeWithText("post 21").assertIsDisplayed()
        composeRule.runOnIdle { assertEquals(20, retainedListState.firstVisibleItemIndex) }
    }

    /**
     * Room invalidates the feed query when opening a thread records its read mark. Reattaching the
     * list can briefly produce an empty, NotLoading presenter before the cached rows are delivered;
     * that window must not be mistaken for a genuinely empty board.
     */
    @Test
    fun `returning to a previously populated feed does not show empty state during presenter reattach`() {
        val cachedPosts = (1..40).map { feedPost(it.toLong(), "post $it") }
        var posts by mutableStateOf(cachedPosts)
        var showingList by mutableStateOf(true)
        val retainedStates = HomeFeedStates()
        val retainedListState = retainedStates.listState(null, FeedSort.LAST_REPLY)
        composeRule.setContent {
            PlazaTheme {
                if (showingList) {
                    ScreenUnderTest(
                        posts = posts,
                        refresh = LoadState.NotLoading(false),
                        append = LoadState.NotLoading(true),
                        state = PostListUiState(boards = boards),
                        feedStates = retainedStates,
                        onPostClick = {},
                        onBoardClick = {},
                        onSortChange = {},
                        onRecoverInBrowser = {},
                        restoredAndroidControls = true,
                    )
                } else {
                    androidx.compose.material3.Text("thread detail")
                }
            }
        }
        feedList().performScrollToIndex(20)
        composeRule.onNodeWithText("post 21").assertIsDisplayed()
        composeRule.runOnIdle { assertTrue(retainedStates.hasDisplayedPosts(null, FeedSort.LAST_REPLY)) }
        composeRule.runOnIdle { showingList = false }
        composeRule.onNodeWithText("thread detail").assertIsDisplayed()
        composeRule.runOnIdle {
            posts = emptyList()
            showingList = true
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("这里还没有帖子").assertIsNotDisplayed()
        composeRule.runOnIdle { posts = cachedPosts }
        composeRule.onNodeWithText("post 21").assertIsDisplayed()
        composeRule.runOnIdle { assertEquals(20, retainedListState.firstVisibleItemIndex) }
    }

    @Test
    fun `a feed with no previously displayed rows still renders its genuine empty state`() {
        setScreen(emptyList())
        composeRule.onNodeWithText("这里还没有帖子").assertIsDisplayed()
    }

    @Test
    fun `cold feed keeps its placeholder when the mediator is initially not loading and rows arrive`() {
        var posts by mutableStateOf(emptyList<FeedPost>())
        var mediatorRefresh by mutableStateOf<LoadState>(LoadState.NotLoading(false))
        composeRule.setContent {
            PlazaTheme {
                ScreenUnderTest(
                    posts = posts,
                    refresh = LoadState.NotLoading(false),
                    append = LoadState.NotLoading(true),
                    state = PostListUiState(boards = boards),
                    onPostClick = {},
                    onBoardClick = {},
                    onSortChange = {},
                    onRecoverInBrowser = {},
                    restoredAndroidControls = true,
                    mediatorRefresh = mediatorRefresh,
                )
            }
        }

        composeRule.onNodeWithText("这里还没有帖子").assertIsNotDisplayed()
        composeRule.runOnIdle { posts = listOf(feedPost(123, "first loaded post")) }
        composeRule.onNodeWithText("first loaded post").assertIsDisplayed()
        composeRule.onNodeWithText("这里还没有帖子").assertIsNotDisplayed()
    }

    @Test
    fun `Android cold start keeps skeleton until the remote mediator is attached`() {
        composeRule.setContent {
            PlazaTheme {
                ScreenUnderTest(
                    posts = emptyList(),
                    refresh = LoadState.NotLoading(false),
                    append = LoadState.NotLoading(true),
                    state = PostListUiState(boards = boards),
                    onPostClick = {},
                    onBoardClick = {},
                    onSortChange = {},
                    onRecoverInBrowser = {},
                    restoredAndroidControls = true,
                )
            }
        }

        composeRule.onNodeWithText("这里还没有帖子").assertIsNotDisplayed()
    }

    @Test
    fun `mediator empty-state confirmation remains disabled without Android restored controls`() {
        composeRule.setContent {
            PlazaTheme {
                ScreenUnderTest(
                    posts = emptyList(),
                    refresh = LoadState.NotLoading(false),
                    append = LoadState.NotLoading(true),
                    state = PostListUiState(boards = boards),
                    onPostClick = {},
                    onBoardClick = {},
                    onSortChange = {},
                    onRecoverInBrowser = {},
                    mediatorRefresh = LoadState.NotLoading(false),
                )
            }
        }

        composeRule.onNodeWithText("这里还没有帖子").assertIsDisplayed()
    }

    /**
     * And it reloads on the way: 新帖 is the one thing a reader taps 首页 for while already on 首页.
     *
     * A real [Pager] rather than the hand-built [PagingData] the rest of the file uses — `refresh()`
     * on a stream built from a fixed list is a no-op, so the assertion would pass with the reload
     * deleted. Counting how many times the source is asked for is what makes the reload observable.
     */
    @Test
    fun `a reselect refreshes and returns the feed to top exactly once`() {
        val posts = (1..40).map { feedPost(it.toLong(), "post $it") }
        var refreshes = 0
        val pager =
            Pager(PagingConfig(pageSize = 20, enablePlaceholders = false)) {
                object : PagingSource<Int, FeedPost>() {
                    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, FeedPost> {
                        if (params is LoadParams.Refresh) refreshes++
                        return LoadResult.Page(posts, prevKey = null, nextKey = null)
                    }
                    override fun getRefreshKey(state: PagingState<Int, FeedPost>): Int? = null
                }
            }
        val feedStates = HomeFeedStates()
        val frontPageListState = feedStates.listState(null, FeedSort.LAST_REPLY)
        var topJumps by mutableIntStateOf(0)
        var requests by mutableStateOf(0)
        composeRule.setContent {
            PlazaTheme {
                // `cachedIn` as production has it: the screen reads the selected board's stream
                // alongside the page drawing it, and one cache is what makes that one source.
                val scope = rememberCoroutineScope()
                val feed = remember { pager.flow.cachedIn(scope) }
                CountReturnToTop(frontPageListState) { topJumps++ }
                PostListScreen(
                    state = PostListUiState(boards = boards),
                    postsFor = { feed.collectAsLazyPagingItems() },
                    feedStates = feedStates,
                    onPostClick = {},
                    onBoardClick = {},
                    onSortChange = {},
                    onSignInClick = {},
                    onRecoverInBrowser = {},
                    reselectRequests = requests,
                )
            }
        }

        composeRule.onNodeWithText("post 1").assertIsDisplayed()
        assertEquals(1, refreshes)
        feedList().performScrollToIndex(20)
        composeRule.onNodeWithText("post 21").assertIsDisplayed()
        requests++
        composeRule.waitForIdle()
        // Count both effects independently: exactly one data refresh and exactly one return to top.
        composeRule.runOnIdle {
            assertEquals(2, refreshes)
            assertEquals(1, topJumps)
        }
        composeRule.onNodeWithText("post 1").assertIsDisplayed()
    }

    /**
     * A tap that has already been answered must not be answered a second time when the screen comes
     * back — which is what a rotation, or a return from a thread, looks like from inside the effect.
     */
    @Test
    fun `a restored screen does not replay the last reselect`() {
        val restorationTester = StateRestorationTester(composeRule)
        val posts = (1..40).map { feedPost(it.toLong(), "post $it") }
        var requests by mutableStateOf(0)
        restorationTester.setContent {
            PlazaTheme {
                ScreenUnderTest(
                    posts = posts,
                    refresh = LoadState.NotLoading(false),
                    append = LoadState.NotLoading(true),
                    state = PostListUiState(boards = boards),
                    onPostClick = {},
                    onBoardClick = {},
                    onSortChange = {},
                    onRecoverInBrowser = {},
                    reselectRequests = requests,
                )
            }
        }

        requests++
        feedList().performScrollToIndex(20)
        composeRule.onNodeWithText("post 21").assertIsDisplayed()

        restorationTester.emulateSavedInstanceStateRestore()

        composeRule.onNodeWithText("post 21").assertIsDisplayed()
    }

    /**
     * The app bar folds away with the feed; the board strip does not.
     *
     * A real swipe rather than `performScrollToIndex`, which drives the list through its semantics
     * action and dispatches no nested scroll at all — the app bar would stay open however far such a
     * scroll went, and the test would pass without the behaviour existing.
     */
    @Test
    fun `scrolling the feed folds the app bar away and keeps the board strip`() {
        val feedStates = HomeFeedStates()
        val listState = feedStates.listState(null, FeedSort.LAST_REPLY)
        setScreen((1..40).map { feedPost(it.toLong(), "post $it") }, feedStates = feedStates)

        feedList().performTouchInput { swipeUp() }

        composeRule.onNodeWithContentDescription("排序方式").assertIsNotDisplayed()
        composeRule.onNodeWithContentDescription("搜索").assertIsNotDisplayed()
        composeRule.onNodeWithText("综合").assertIsDisplayed()
        composeRule.onNodeWithText("技术").assertIsDisplayed()
        // The header folding is not the feed scrolling. With a collapse limit that never got
        // published, the header folded exactly like this and then swallowed the rest of the drag.
        composeRule.runOnIdle {
            assertTrue(listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0)
        }
    }

    /**
     * The same fold on a signed-out home, where nothing recomposes the header after its first frame,
     * and back again: `enterAlways` has to bring the header out on the first drag toward the top
     * rather than after the reader has paid back however far the offset ran past the header's height.
     */
    @Test
    fun `a swipe back down brings the folded app bar out again`() {
        setScreen((1..40).map { feedPost(it.toLong(), "post $it") })

        // Found by any row rather than by [feedList]'s "post 1": the feed really scrolls now, and one
        // fling carries every row with that in its title off screen.
        val anyFeed = composeRule.onAllNodes(hasScrollAction() and hasAnyDescendant(hasText("post ", substring = true))).onLast()
        // Twice, so a header that kept folding past its own height would owe more than one swipe
        // back — which is what an unpublished collapse limit did.
        anyFeed.performTouchInput { swipeUp() }
        anyFeed.performTouchInput { swipeUp() }
        composeRule.onNodeWithContentDescription("排序方式").assertIsNotDisplayed()

        anyFeed.performTouchInput { swipeDown() }

        composeRule.onNodeWithContentDescription("排序方式").assertIsDisplayed()
    }

    /**
     * A folded app bar stays folded across a board.
     *
     * It used to be unfolded on the way, back when switching boards also put the list at its first
     * row. Now that every board keeps its own place, that made the bar jump back out over the rows
     * on every swipe — the reader folded it away, and nothing they did asked for it back.
     */
    @Test
    fun `switching boards leaves the app bar folded`() {
        val posts = (1..40).map { feedPost(it.toLong(), "post $it") }
        var state by mutableStateOf(PostListUiState(boards = boards))
        composeRule.setContent {
            PlazaTheme {
                ScreenUnderTest(
                    posts = posts,
                    refresh = LoadState.NotLoading(false),
                    append = LoadState.NotLoading(true),
                    state = state,
                    onPostClick = {},
                    onBoardClick = {},
                    onSortChange = {},
                    onRecoverInBrowser = {},
                )
            }
        }

        feedList().performTouchInput { swipeUp() }
        composeRule.onNodeWithContentDescription("排序方式").assertIsNotDisplayed()

        composeRule.runOnIdle { state = state.copy(categorySlug = "tech") }

        composeRule.onNodeWithContentDescription("排序方式").assertIsNotDisplayed()
        // The strip never folds, so the way back to another board is still on screen.
        composeRule.onNodeWithText("综合").assertIsDisplayed()
    }

    /**
     * 排序 is the arrival that does need it: a different order is a different feed, every board
     * starts at its top, and that arrival is programmatic — there is no upward delta for the bar to
     * unfold against, and at the top of a list there is nothing left to scroll back up through.
     */
    @Test
    fun `switching sort unfolds the app bar again`() {
        val posts = (1..40).map { feedPost(it.toLong(), "post $it") }
        var state by mutableStateOf(PostListUiState(boards = boards))
        composeRule.setContent {
            PlazaTheme {
                ScreenUnderTest(
                    posts = posts,
                    refresh = LoadState.NotLoading(false),
                    append = LoadState.NotLoading(true),
                    state = state,
                    onPostClick = {},
                    onBoardClick = {},
                    onSortChange = {},
                    onRecoverInBrowser = {},
                )
            }
        }

        feedList().performTouchInput { swipeUp() }
        composeRule.onNodeWithContentDescription("排序方式").assertIsNotDisplayed()

        composeRule.runOnIdle { state = state.copy(sort = FeedSort.POST_TIME) }

        composeRule.onNodeWithContentDescription("排序方式").assertIsDisplayed()
    }

    @Test
    fun `long pressing the board toggle sorts while a tap still expands all boards`() {
        val manyBoards = listOf(Board(null, "综合", null)) + (1..20).map { Board("board-$it", "版块 $it", null) }
        var selectedSort: FeedSort? = null
        setScreen(
            posts = emptyList(),
            state = PostListUiState(boards = manyBoards),
            onSortChange = { selectedSort = it },
            restoredAndroidControls = true,
        )

        composeRule.onNodeWithContentDescription("全部版块").performTouchInput { longClick() }
        composeRule.onNodeWithText("按发帖时间").performClick()
        composeRule.runOnIdle { assertEquals(FeedSort.POST_TIME, selectedSort) }

        composeRule.onNodeWithContentDescription("全部版块").performClick()
        composeRule.onNodeWithContentDescription("版块 20").assertIsDisplayed()
    }

    /**
     * The vertical list of rows, told apart from the board strip and from the pager that carries it.
     *
     * Three things on this screen scroll and two of them contain the rows — 首页 draws its boards as
     * pages now — so the matcher finds two nodes and the list is the deeper of them.
     */
    private val feedList = hasScrollAction() and hasAnyDescendant(hasText("post 1"))

    private fun feedList() = composeRule.onAllNodes(feedList).onLast()

    // ---------------------------------------------------------------------------------------------
    // Error recovery
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `a login required error offers signing in rather than a bare retry`() {
        setScreen(
            posts = emptyList(),
            refresh = LoadState.Error(SiteException(SiteError.LoginRequired)),
        )

        composeRule
            .onNodeWithText("登录 NodeSeek 账号后即可浏览本版块的内容。登录成功会自动返回并重新加载。")
            .assertIsDisplayed()
        composeRule.onNodeWithText("登录").assertIsDisplayed()
    }

    @Test
    fun `an unclassified failure still renders an error rather than a blank screen`() {
        setScreen(posts = emptyList(), refresh = LoadState.Error(IllegalStateException("boom")))

        composeRule.onNodeWithText("加载失败").assertIsDisplayed()
    }

    /**
     * 去验证 opens the address the *failure* names, not one the screen rebuilds.
     *
     * The bug: 综合 rebuilt it as `BASE_URL + listPath(null, 1, sort)`, which is `/?sortBy=…`, and
     * that is the one path NodeSeek's zone does not challenge. The web view opened an ordinary home
     * page, there was nothing to solve, Cloudflare issued no pass, and the next request hit the same
     * wall — with the jar still empty to prove it had never once been cleared.
     */
    @Test
    fun `the recovery button opens the address that was refused`() {
        var opened: String? = null
        setScreen(
            posts = emptyList(),
            refresh = LoadState.Error(SiteException(SiteError.Cloudflare(REFUSED))),
            onRecoverInBrowser = { opened = it },
        )

        composeRule.onNodeWithText("去验证").performClick()

        assertEquals(REFUSED, opened)
    }

    /**
     * The behaviour offline-first exists for: a failed refresh with rows already cached keeps the rows
     * rather than replacing the screen with an error.
     *
     * It says so all the same. Keeping the content and keeping quiet are different decisions, and the
     * second one was never made on purpose — a list that stops moving reads as a quiet forum, which is
     * what sent a real debugging session after the network instead of after 私人 DNS.
     */
    @Test
    fun `a refresh failure with cached rows keeps the content and still says what happened`() {
        setScreen(
            posts = listOf(feedPost(1, "cached post")),
            refresh = LoadState.Error(SiteException(SiteError.Network)),
        )

        composeRule.onNodeWithText("cached post").assertIsDisplayed()
        composeRule.onNodeWithText("网络开小差了").assertIsDisplayed()
        composeRule.onNodeWithText("重试").assertIsDisplayed()
    }

    @Test
    fun `a cached feed can retry a network failure above the floating navigation with a page bar`() {
        retryCachedFeedWithFloatingNavigation(pageBarEnabled = true)
    }

    @Test
    fun `a cached feed can retry a network failure above the floating navigation with a fab`() {
        retryCachedFeedWithFloatingNavigation(pageBarEnabled = false)
    }

    private fun retryCachedFeedWithFloatingNavigation(pageBarEnabled: Boolean) {
        var loads = 0
        lateinit var items: LazyPagingItems<FeedPost>
        val pager = Pager(PagingConfig(pageSize = 20, enablePlaceholders = false)) {
            object : PagingSource<Int, FeedPost>() {
                override suspend fun load(params: LoadParams<Int>): LoadResult<Int, FeedPost> {
                    loads++
                    return if (loads == 2) {
                        LoadResult.Error(SiteException(SiteError.Network))
                    } else {
                        LoadResult.Page(listOf(feedPost(1, "cached post", page = 1)), prevKey = null, nextKey = null)
                    }
                }

                override fun getRefreshKey(state: PagingState<Int, FeedPost>): Int? = null
            }
        }
        composeRule.setContent {
            FloatingGlassTestContent(TopLevelDestination.HOME) {
                val scope = rememberCoroutineScope()
                val feed = remember { pager.flow.cachedIn(scope) }
                items = feed.collectAsLazyPagingItems()
                PostListScreen(
                    state = PostListUiState(boards = boards, pageBarEnabled = pageBarEnabled, totalPages = 217),
                    postsFor = { items },
                    onPostClick = {},
                    onBoardClick = {},
                    onSortChange = {},
                    onSignInClick = {},
                    onRecoverInBrowser = {},
                )
            }
        }
        composeRule.onNodeWithText("cached post").assertIsDisplayed()
        composeRule.runOnIdle { items.refresh() }
        composeRule.waitForIdle()
        assertEquals(2, loads)
        composeRule.onNodeWithText("cached post").assertIsDisplayed()

        composeRule.onNodeWithText("重试").performTouchInput { click() }
        composeRule.waitForIdle()

        assertEquals(3, loads)
        composeRule.runOnIdle { assertTrue(items.loadState.refresh is LoadState.NotLoading) }
    }

    /**
     * The case the snackbar was quietly wrong about.
     *
     * Its action was a hardcoded 重试, which for a wall is a button that cannot work: retrying earns
     * the same wall, and the web view that clears it lives on the full-screen state — which never
     * appears here, because rows on screen are exactly what stops it appearing. A reader who had ever
     * loaded the feed once therefore had no way out of the loop at all.
     */
    @Test
    fun `a Cloudflare wall over cached rows offers the verify button, not a retry that cannot work`() {
        setScreen(
            posts = listOf(feedPost(1, "cached post")),
            refresh = LoadState.Error(SiteException(SiteError.Cloudflare(REFUSED))),
        )

        composeRule.onNodeWithText("cached post").assertIsDisplayed()
        composeRule.onNodeWithText("需要确认一下你不是机器人").assertIsDisplayed()
        composeRule.onNodeWithText("去验证").assertIsDisplayed()
        composeRule.onNodeWithText("重试").assertIsNotDisplayed()
    }

    // ---------------------------------------------------------------------------------------------
    // 首页翻页栏
    // ---------------------------------------------------------------------------------------------

    private fun pagedState(startPage: Int = 1) =
        PostListUiState(
            boards = boards,
            pageBarEnabled = true,
            totalPages = 217,
            startPages = mapOf(null to startPage),
        )

    @Test
    fun `the top arrow returns to zero offset within the first page without fetching another page`() {
        val feedStates = HomeFeedStates()
        val listState = feedStates.listState(null, FeedSort.LAST_REPLY)
        var requested: Int? = null
        setScreen(
            posts = (1..30).map { feedPost(it.toLong(), "post $it", page = 1) },
            state = pagedState(),
            feedStates = feedStates,
            onGoToPage = { requested = it },
        )
        composeRule.runOnIdle { listState.requestScrollToItem(0, 40) }
        composeRule.waitForIdle()
        composeRule.runOnIdle {
            assertEquals(0, listState.firstVisibleItemIndex)
            assertTrue(listState.firstVisibleItemScrollOffset > 0)
        }

        composeRule.onNodeWithContentDescription("回到顶部").performClick()

        composeRule.runOnIdle {
            assertEquals(0, listState.firstVisibleItemIndex)
            assertEquals(0, listState.firstVisibleItemScrollOffset)
            assertEquals(null, requested)
        }
    }

    @Test
    fun `the top arrow returns to the feed start rather than the preceding page`() {
        val feedStates = HomeFeedStates()
        val listState = feedStates.listState(null, FeedSort.LAST_REPLY)
        var requested: Int? = null
        setScreen(
            posts = (1..60).map { feedPost(it.toLong(), "post $it", page = (it - 1) / 20 + 1) },
            state = pagedState(),
            feedStates = feedStates,
            onGoToPage = { requested = it },
            onFindPageRow = { page -> (page - 1) * 20 },
        )
        feedList().performScrollToIndex(45)

        composeRule.onNodeWithContentDescription("回到顶部").performClick()

        composeRule.runOnIdle {
            assertEquals(0, listState.firstVisibleItemIndex)
            assertEquals(0, listState.firstVisibleItemScrollOffset)
            assertEquals(null, requested)
        }
    }

    @Test
    fun `the top arrow fetches page one when the feed window starts on a later page`() {
        var requested: Int? = null
        setScreen(
            posts = listOf(feedPost(1001, "later page row", page = 40)),
            state = pagedState(startPage = 40),
            onGoToPage = { requested = it },
        )

        composeRule.onNodeWithContentDescription("回到顶部").performClick()

        composeRule.runOnIdle { assertEquals(1, requested) }
    }

    /** A jump names its destination before the rows arrive; otherwise the tap reads as ignored. */
    @Test
    fun `the bar names the page a jump is heading for while the old rows are still up`() {
        setScreen(
            posts = listOf(feedPost(1, "stale row", page = 1)),
            state = pagedState(startPage = 40),
        )

        composeRule.onNodeWithContentDescription("第 40 / 217 页").assertIsDisplayed()
    }

    /**
     * Travel, not fetching: a page the feed already holds is somewhere to scroll to — even when the
     * row is stored and the pager is not holding it.
     *
     * That is the ordinary state of the page one step away — the feed runs with placeholders on and
     * Room re-windows it on every write, so nothing outside the current window is in [posts] even
     * though the reader scrolled through it a moment ago. The old check asked [posts] for a row whose
     * page matched, found placeholders, and refetched the page on every single step.
     */
    @Test
    fun `next page scrolls to a stored row the pager is not holding`() {
        var requested: Int? = null
        setScreen(
            posts = List(60) { feedPost(it + 1L, "page one row ${it + 1}", page = 1) },
            state = pagedState(),
            onGoToPage = { requested = it },
            onFindPageRow = { page -> 50.takeIf { page == 2 } },
        )

        composeRule.onNodeWithContentDescription("下一页").performClick()

        assertEquals(null, requested)
    }

    /**
     * 下一页 onto the page the feed has not fetched yet is the rest of the scroll, not a jump: it
     * goes to the foot, which is what asks for the append, rather than replacing the window and
     * throwing away every page the reader scrolled through to get here.
     */
    @Test
    fun `next page reads on to the foot instead of reloading at the frontier`() {
        var requested: Int? = null
        val feedStates = HomeFeedStates()
        val listState = feedStates.listState(null, FeedSort.LAST_REPLY)
        setScreen(
            posts = List(60) { feedPost(it + 1L, "page one row ${it + 1}", page = 1) },
            state = pagedState(),
            onGoToPage = { requested = it },
            // Page 1 is stored and page 2 is not, which is the frontier.
            onFindPageRow = { page -> 0.takeIf { page == 1 } },
            feedStates = feedStates,
        )

        composeRule.onNodeWithContentDescription("下一页").performClick()
        composeRule.waitUntil { listState.firstVisibleItemIndex > 0 }

        assertEquals(null, requested)
    }

    @Test
    fun `next page asks for a reload when the feed does not hold the page`() {
        var requested: Int? = null
        setScreen(
            posts = listOf(feedPost(1, "only page one", page = 1)),
            state = pagedState(),
            onGoToPage = { requested = it },
        )

        composeRule.onNodeWithContentDescription("下一页").performClick()

        assertEquals(2, requested)
    }

    @Test
    fun `scrolling down swaps collapsed page rail to refresh and scrolling back restores pagination`() {
        setScreen(
            posts = (1..40).map { feedPost(it.toLong(), "post $it", page = 1) },
            state = pagedState(),
        )

        composeRule.onNodeWithContentDescription("第 1 / 217 页").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("刷新").assertIsNotDisplayed()

        val listNode =
            composeRule.onAllNodes(
                hasScrollAction() and hasAnyDescendant(hasText("post ", substring = true)),
            ).onLast()
        listNode.performTouchInput { swipeUp(startY = bottom * 0.8f, endY = top + 120f) }
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription("刷新").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("第 1 / 217 页").assertIsNotDisplayed()

        listNode.performTouchInput { swipeDown(startY = top + 120f, endY = bottom * 0.8f) }
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription("第 1 / 217 页").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("刷新").assertIsNotDisplayed()
    }

    @Test
    fun `tapping collapsed refresh reloads the feed, returns to top, and expands the page rail`() {
        var loads = 0
        val feedStates = HomeFeedStates()
        val listState = feedStates.listState(null, FeedSort.LAST_REPLY)
        val posts = (1..40).map { feedPost(it.toLong(), "post $it", page = 1) }
        composeRule.setContent {
            val scope = rememberCoroutineScope()
            val pagingFlow =
                remember(scope) {
                    Pager(PagingConfig(pageSize = 40)) {
                        object : PagingSource<Int, FeedPost>() {
                            override fun getRefreshKey(state: PagingState<Int, FeedPost>): Int? = null

                            override suspend fun load(params: LoadParams<Int>): LoadResult<Int, FeedPost> {
                                loads++
                                return LoadResult.Page(data = posts, prevKey = null, nextKey = null)
                            }
                        }
                    }.flow.cachedIn(scope)
                }
            val items = pagingFlow.collectAsLazyPagingItems()
            PlazaTheme(frostedGlass = true) {
                PostListScreen(
                    state = pagedState(),
                    postsFor = { items },
                    feedStates = feedStates,
                    onPostClick = {},
                    onBoardClick = {},
                    onSortChange = {},
                    onSignInClick = {},
                    onRecoverInBrowser = {},
                )
            }
        }
        composeRule.waitUntil { loads == 1 }

        feedList().performTouchInput { swipeUp(startY = bottom * 0.8f, endY = top + 120f) }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("刷新").assertIsDisplayed().performClick()

        composeRule.waitUntil { loads == 2 }
        composeRule.waitForIdle()
        composeRule.runOnIdle {
            assertEquals(0, listState.firstVisibleItemIndex)
            assertEquals(0, listState.firstVisibleItemScrollOffset)
        }
        composeRule.onNodeWithContentDescription("第 1 / 217 页").assertIsDisplayed()
    }

    @Test
    fun `tapping collapsed refresh from a later page resets back to page one`() {
        var requested: Int? = null
        setScreen(
            posts = (1..40).map { feedPost(1000L + it, "post $it", page = 40) },
            state = pagedState(startPage = 40),
            onGoToPage = { requested = it },
        )

        feedList().performTouchInput { swipeUp(startY = bottom * 0.8f, endY = top + 120f) }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("刷新").assertIsDisplayed().performClick()

        composeRule.runOnIdle { assertEquals(1, requested) }
    }

    @Test
    fun `without page bar, scrolling down reveals refresh button and tapping it refreshes to top`() {
        var loads = 0
        val feedStates = HomeFeedStates()
        val listState = feedStates.listState(null, FeedSort.LAST_REPLY)
        val posts = (1..40).map { feedPost(it.toLong(), "post $it", page = 1) }
        composeRule.setContent {
            val scope = rememberCoroutineScope()
            val pagingFlow =
                remember(scope) {
                    Pager(PagingConfig(pageSize = 40)) {
                        object : PagingSource<Int, FeedPost>() {
                            override fun getRefreshKey(state: PagingState<Int, FeedPost>): Int? = null

                            override suspend fun load(params: LoadParams<Int>): LoadResult<Int, FeedPost> {
                                loads++
                                return LoadResult.Page(data = posts, prevKey = null, nextKey = null)
                            }
                        }
                    }.flow.cachedIn(scope)
                }
            val items = pagingFlow.collectAsLazyPagingItems()
            PlazaTheme(frostedGlass = true) {
                PostListScreen(
                    state = PostListUiState(boards = boards, pageBarEnabled = false, totalPages = 217),
                    postsFor = { items },
                    feedStates = feedStates,
                    onPostClick = {},
                    onBoardClick = {},
                    onSortChange = {},
                    onSignInClick = {},
                    onRecoverInBrowser = {},
                )
            }
        }
        composeRule.waitUntil { loads == 1 }
        composeRule.onNodeWithContentDescription("刷新").assertIsNotDisplayed()

        feedList().performTouchInput { swipeUp(startY = bottom * 0.8f, endY = top + 120f) }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("刷新").assertIsDisplayed().performClick()

        composeRule.waitUntil { loads == 2 }
        composeRule.waitForIdle()
        composeRule.runOnIdle {
            assertEquals(0, listState.firstVisibleItemIndex)
            assertEquals(0, listState.firstVisibleItemScrollOffset)
        }
        composeRule.onNodeWithContentDescription("刷新").assertIsNotDisplayed()
    }

    @Test
    fun `collapsed refresh stays interactive and shows no spinner during background refresh`() {
        var requested: Int? = null
        setScreen(
            posts = (1..40).map { feedPost(1000L + it, "post $it", page = 40) },
            refresh = LoadState.Loading,
            state = pagedState(startPage = 40),
            onGoToPage = { requested = it },
        )

        feedList().performTouchInput { swipeUp(startY = bottom * 0.8f, endY = top + 120f) }
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription("刷新")
            .assertIsDisplayed()
            .assertIsEnabled()
            .performClick()

        composeRule.runOnIdle { assertEquals(1, requested) }
    }

    @Test
    fun `tapping collapsed refresh from a later page keeps manual refresh spinner while page one loads`() {
        val posts = (1..40).map { feedPost(1000L + it, "post $it", page = 40) }
        var state by mutableStateOf(pagedState(startPage = 40))
        var refreshState: LoadState by mutableStateOf(LoadState.NotLoading(false))
        composeRule.setContent {
            PlazaTheme(frostedGlass = true) {
                ScreenUnderTest(
                    posts = posts,
                    refresh = refreshState,
                    append = LoadState.NotLoading(true),
                    state = state,
                    onPostClick = {},
                    onBoardClick = {},
                    onSortChange = {},
                    onRecoverInBrowser = {},
                    onGoToPage = { target ->
                        state = pagedState(startPage = target)
                        refreshState = LoadState.Loading
                    },
                )
            }
        }

        feedList().performTouchInput { swipeUp(startY = bottom * 0.8f, endY = top + 120f) }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("刷新").assertIsDisplayed().assertIsEnabled().performClick()
        composeRule.waitForIdle()

        // Scrolling down again while page one is still loading must keep the manual refresh spinner active.
        feedList().performTouchInput { swipeUp(startY = bottom * 0.8f, endY = top + 120f) }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("刷新").assertIsDisplayed().assertIsNotEnabled()

        composeRule.runOnIdle { refreshState = LoadState.NotLoading(false) }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("刷新").assertIsDisplayed().assertIsEnabled()
    }

    @Test
    fun `tapping collapsed refresh from a later page keeps manual refresh spinner when page one starts slowly`() {
        val posts = (1..40).map { feedPost(1000L + it, "post $it", page = 40) }
        var state by mutableStateOf(pagedState(startPage = 40))
        var refreshState: LoadState by mutableStateOf(LoadState.Loading)
        var requestedPage: Int? = null
        composeRule.setContent {
            PlazaTheme(frostedGlass = true) {
                ScreenUnderTest(
                    posts = posts,
                    refresh = refreshState,
                    append = LoadState.NotLoading(true),
                    state = state,
                    onPostClick = {},
                    onBoardClick = {},
                    onSortChange = {},
                    onRecoverInBrowser = {},
                    onGoToPage = { requestedPage = it },
                )
            }
        }

        feedList().performTouchInput { swipeUp(startY = bottom * 0.8f, endY = top + 120f) }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("刷新").assertIsDisplayed().assertIsEnabled().performClick()
        composeRule.waitForIdle()
        composeRule.runOnIdle { assertEquals(1, requestedPage) }

        // Old page finishes loading before page one arrives, then page one takes > 500ms to begin loading.
        composeRule.runOnIdle { refreshState = LoadState.NotLoading(false) }
        composeRule.mainClock.advanceTimeBy(800L)
        composeRule.waitForIdle()
        composeRule.runOnIdle { state = pagedState(startPage = 1) }
        composeRule.mainClock.advanceTimeBy(800L)
        composeRule.waitForIdle()
        composeRule.runOnIdle { refreshState = LoadState.Loading }
        composeRule.waitForIdle()

        feedList().performTouchInput { swipeUp(startY = bottom * 0.8f, endY = top + 120f) }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("刷新").assertIsDisplayed().assertIsNotEnabled()

        composeRule.runOnIdle { refreshState = LoadState.NotLoading(false) }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("刷新").assertIsDisplayed().assertIsEnabled()
    }

    @Test
    fun `page rail without collapsed action keeps showing page number when collapsed`() {
        composeRule.setContent {
            PlazaTheme(frostedGlass = true) {
                PageJumpRail(
                    expanded = false,
                    page = 3,
                    totalPages = 12,
                    onPrevious = {},
                    onNext = {},
                    onPageClick = {},
                )
            }
        }

        composeRule.onNodeWithContentDescription("第 3 / 12 页").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("刷新").assertIsNotDisplayed()
    }

    private companion object {
        /** A path the zone actually challenges — deliberately not the exempt home page. */
        const val REFUSED = "https://www.nodeseek.com/page-2?sortBy=replyTime"
    }
}
