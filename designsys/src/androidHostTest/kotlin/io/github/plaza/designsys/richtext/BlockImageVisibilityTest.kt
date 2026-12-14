package io.github.plaza.designsys.richtext

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import coil3.ColorImage
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.ExperimentalCoilApi
import coil3.compose.setSingletonImageLoaderFactory
import coil3.decode.DataSource
import coil3.request.SuccessResult
import coil3.test.FakeImageLoaderEngine
import io.github.plaza.core.richtext.RichNode
import io.github.plaza.designsys.theme.PlazaTheme
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.concurrent.atomic.AtomicInteger

@OptIn(ExperimentalCoilApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h800dp")
class BlockImageVisibilityTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val url = "https://img.example.invalid/deferred.png"
    private val requests = AtomicInteger()

    @Before
    fun resetImageState() {
        SingletonImageLoader.reset()
        resetNaturalImageSizes()
        requests.set(0)
    }

    private fun showReader() {
        val engine = FakeImageLoaderEngine.Builder().intercept({ it == url }) { chain ->
            requests.incrementAndGet()
            SuccessResult(
                image = ColorImage(width = 120, height = 80),
                request = chain.request,
                dataSource = DataSource.NETWORK,
            )
        }.build()
        composeRule.setContent {
            setSingletonImageLoaderFactory { context ->
                ImageLoader.Builder(context).components { add(engine) }.build()
            }
            PlazaTheme {
                val scrollState = rememberScrollState()
                Column(Modifier.testTag("reader").fillMaxSize().verticalScroll(scrollState)) {
                    Text("top")
                    Spacer(Modifier.height(1_000.dp))
                    androidx.compose.runtime.CompositionLocalProvider(LocalDeferBlockImages provides true) {
                        RichContent(
                            nodes = listOf(RichNode.BlockImage(url = url, alt = "deferred image")),
                            onLinkClick = {},
                            onImageClick = {},
                        )
                    }
                    Text("after-image")
                }
            }
        }
    }

    private fun revealImage() {
        composeRule.onNodeWithTag("reader").performScrollToNode(hasText("after-image"))
        composeRule.waitUntil(5_000) { requests.get() > 0 }
    }

    @Test
    fun `offscreen block image does not start a request`() {
        showReader()
        composeRule.waitForIdle()

        assertEquals(0, requests.get())
    }

    @Test
    fun `first visible pixel starts the image request`() {
        showReader()

        revealImage()

        assertEquals(1, requests.get())
    }

    @Test
    fun `scrolling away and back does not request the visible image again`() {
        showReader()
        revealImage()
        composeRule.onNodeWithTag("reader").performScrollToNode(hasText("top"))
        composeRule.onNodeWithTag("reader").performScrollToNode(hasText("after-image"))
        composeRule.waitForIdle()

        assertEquals(1, requests.get())
    }
}
