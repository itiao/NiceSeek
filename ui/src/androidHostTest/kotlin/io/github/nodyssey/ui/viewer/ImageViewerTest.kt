package io.github.nodyssey.ui.viewer

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ApplicationProvider
import coil3.EventListener
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import com.github.panpf.zoomimage.CoilZoomState
import io.github.plaza.designsys.image.StoredImageInterceptor
import io.github.plaza.designsys.theme.PlazaTheme
import kotlinx.coroutines.CompletableDeferred
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

@OptIn(DelicateCoilApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ImageViewerTest {
    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var zoomState: CoilZoomState
    private var dismissed = false

    @After
    fun resetImageLoader() {
        SingletonImageLoader.reset()
    }

    @Test
    fun `a long screenshot loads original detail and can scroll without closing`() {
        setContent(imageHeight = 8_000)
        waitForImageState("original image for subsampling") {
            zoomState.subsampling.ready
        }

        composeRule.runOnIdle {
            assertEquals(8_000, zoomState.subsampling.imageInfo?.height)
            assertTrue(zoomState.zoomable.contentSize.height < 8_000)
            assertEquals(0, zoomState.zoomable.sourceVisibleRect.top)
        }
        composeRule.onRoot().performTouchInput { swipeUp(durationMillis = 500) }
        composeRule.runOnIdle {
            assertFalse(dismissed)
            assertTrue(zoomState.zoomable.sourceVisibleRect.top > 0)
        }
        composeRule.onRoot().performTouchInput {
            pinch(
                start0 = center - Offset(width * 0.12f, 0f),
                end0 = center - Offset(width * 0.43f, 0f),
                start1 = center + Offset(width * 0.12f, 0f),
                end1 = center + Offset(width * 0.43f, 0f),
            )
        }
        waitForImageState("a tile decoded at original resolution") {
            zoomState.subsampling.foregroundTiles.any { it.sampleSize == 1 && it.tileImage != null }
        }
    }

    @Test
    fun `a zoomed image can page forward after panning to the right edge`() {
        assertZoomedPaging(towardNext = true)
    }

    @Test
    fun `a zoomed image can page backward after panning to the left edge`() {
        assertZoomedPaging(towardNext = false)
    }

    private fun assertZoomedPaging(towardNext: Boolean) {
        val urls = List(3) { "https://example.test/$it.jpg" }
        val saved = mutableListOf<String>()
        val loaded = CompletableDeferred<Unit>()
        installTestImageLoader(
            imageHeight = 640,
            listener = object : EventListener() {
                override fun onSuccess(request: ImageRequest, result: SuccessResult) {
                    if (request.memoryCacheKey == urls[1]) loaded.complete(Unit)
                }
            },
        )
        composeRule.setContent {
            PlazaTheme {
                ImageViewerScreen(urls = urls, initialIndex = 1, onClose = {}, onSave = { saved += it })
            }
        }
        waitForImageState("middle image delivered") { loaded.isCompleted }
        composeRule.waitForIdle()
        composeRule.onRoot().performTouchInput {
            pinch(
                start0 = center - Offset(width * 0.2f, 0f),
                end0 = center - Offset(width * 0.4f, 0f),
                start1 = center + Offset(width * 0.2f, 0f),
                end1 = center + Offset(width * 0.4f, 0f),
            )
        }
        waitForImageState("pinch zoom applied") {
            composeRule.onAllNodesWithText("双击或双指缩放").fetchSemanticsNodes().isNotEmpty()
        }

        fun swipeAndCheck(left: Boolean, expectedPage: Int, fromScreenEdge: Boolean = false) {
            composeRule.onRoot().performTouchInput {
                val inset = if (fromScreenEdge) 2f else width * 0.1f
                val startX = if (left) width - inset else inset
                swipe(Offset(startX, center.y), Offset(width - startX, center.y))
            }
            composeRule.onNodeWithContentDescription("保存").performClick()
            composeRule.runOnIdle {
                assertEquals(urls[expectedPage], saved.single())
                saved.clear()
            }
        }

        swipeAndCheck(left = towardNext, expectedPage = 1, fromScreenEdge = true)
        swipeAndCheck(left = !towardNext, expectedPage = 1)
        swipeAndCheck(left = towardNext, expectedPage = 1)
        swipeAndCheck(left = towardNext, expectedPage = if (towardNext) 2 else 0)
    }

    @Test
    fun `a vertical swipe still closes a whole image`() {
        setContent(imageHeight = 640)
        waitForImageState("whole image decoded") { zoomState.zoomable.contentSize.height > 0 }

        composeRule.onRoot().performTouchInput { swipeDown(durationMillis = 500) }
        composeRule.runOnIdle { assertTrue(dismissed) }
    }

    private fun waitForImageState(description: String, condition: () -> Boolean) {
        composeRule.waitUntil(description, timeoutMillis = 10_000) {
            // Coil and ZoomImage post results and delayed work to the Android main looper.
            ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS)
            condition()
        }
    }

    private fun installTestImageLoader(imageHeight: Int, listener: EventListener = EventListener.NONE) {
        val bytes = ByteArrayOutputStream().use { output ->
            val bitmap = Bitmap.createBitmap(640, imageHeight, Bitmap.Config.ARGB_8888)
            try {
                check(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, output))
            } finally {
                bitmap.recycle()
            }
            output.toByteArray()
        }
        val context = ApplicationProvider.getApplicationContext<Context>()
        SingletonImageLoader.setUnsafe(
            ImageLoader.Builder(context)
                .eventListener(listener)
                .components { add(StoredImageInterceptor { bytes }) }
                .build(),
        )
    }

    private fun setContent(imageHeight: Int) {
        installTestImageLoader(imageHeight)
        composeRule.setContent {
            PlazaTheme {
                Box(Modifier.fillMaxSize()) {
                    zoomState = rememberViewerZoomState()
                    ZoomableImage(
                        url = "https://example.test/screenshot.jpg",
                        isCurrentPage = true,
                        zoomState = zoomState,
                        onDismiss = { dismissed = true },
                        onCanDismissByDragChanged = {},
                    )
                }
            }
        }
    }
}
