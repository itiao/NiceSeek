package io.github.nodyssey.ui.viewer

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.compose.AsyncImagePainter
import coil3.compose.LocalPlatformContext
import coil3.compose.asPainter
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.size.Size
import com.github.panpf.zoomimage.CoilZoomAsyncImage
import com.github.panpf.zoomimage.CoilZoomState
import com.github.panpf.zoomimage.compose.coil.CoilComposeSubsamplingImageGenerator
import com.github.panpf.zoomimage.rememberCoilZoomState
import com.github.panpf.zoomimage.subsampling.SubsamplingImageGenerateResult
import com.github.panpf.zoomimage.zoom.Edge
import com.github.panpf.zoomimage.zoom.ReadMode
import io.github.nodyssey.ui.common.rememberShareText
import io.github.nodyssey.ui.resources.Res
import io.github.nodyssey.ui.resources.action_close
import io.github.nodyssey.ui.resources.action_load_anyway
import io.github.nodyssey.ui.resources.action_open_in_browser
import io.github.nodyssey.ui.resources.action_retry
import io.github.nodyssey.ui.resources.action_share
import io.github.nodyssey.ui.resources.viewer_deferred_wifi_only
import io.github.nodyssey.ui.resources.viewer_gesture_hint
import io.github.nodyssey.ui.resources.viewer_load_failed
import io.github.nodyssey.ui.resources.viewer_page
import io.github.nodyssey.ui.resources.viewer_save
import io.github.nodyssey.ui.resources.viewer_save_failed
import io.github.nodyssey.ui.resources.viewer_save_no_permission
import io.github.nodyssey.ui.resources.viewer_save_unsupported
import io.github.nodyssey.ui.resources.viewer_saved
import io.github.nodyssey.ui.resources.viewer_zoom_hint
import io.github.plaza.core.runCatchingExceptCancellation
import io.github.plaza.designsys.component.PlazaIcon
import io.github.plaza.designsys.component.PlazaIcons
import io.github.plaza.designsys.component.imageLoadFailureText
import io.github.plaza.designsys.image.AnimatedSvgImage
import io.github.plaza.designsys.image.ImageLoadFailure
import io.github.plaza.designsys.image.ImagesDeferredException
import io.github.plaza.designsys.image.allowMeteredImage
import io.github.plaza.designsys.image.diagnoseImageFailure
import io.github.plaza.designsys.theme.Spacing
import io.github.plaza.designsys.theme.TABULAR_FIGURES
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt
import androidx.compose.ui.geometry.Size as DrawSize

/**
 * Full-screen image viewer with pinch and double-tap zoom. Tall screenshots open at reading width,
 * with the top of the image in view. Swiping vertically dismisses an image when it fits on screen.
 */
@Composable
fun ImageViewerScreen(
    urls: List<String>,
    initialIndex: Int,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenBrowser: (String) -> Unit = {},
    savingUrls: Set<String> = emptySet(),
    saveEvents: List<ImageSaveEvent> = emptyList(),
    onSaveEventShown: (Long) -> Unit = {},
    onSave: (String) -> Unit = {},
) {
    if (urls.isEmpty()) {
        LaunchedEffect(Unit) { onClose() }
        return
    }

    val shareText = rememberShareText()
    val pagerState = rememberPagerState(initialPage = initialIndex.coerceIn(0, urls.lastIndex)) { urls.size }
    // Pager disposes off-screen pages. Keep the last few stills across a reversal, but never
    // keep the SVG sources or the players alive on behalf of the cache.
    val pagingPreviews = remember(urls) { SvgPagingPreviews() }
    var canDismissByDrag by remember(pagerState.currentPage) { mutableStateOf(true) }

    val pendingSaveEvent = saveEvents.firstOrNull()
    val notice =
        when (pendingSaveEvent?.outcome) {
            null -> null
            SaveOutcome.SAVED -> stringResource(Res.string.viewer_saved)
            SaveOutcome.UNSUPPORTED_OS -> stringResource(Res.string.viewer_save_unsupported)
            SaveOutcome.PERMISSION_DENIED -> stringResource(Res.string.viewer_save_no_permission)
            SaveOutcome.FAILED -> stringResource(Res.string.viewer_save_failed)
        }
    LaunchedEffect(pendingSaveEvent?.id) {
        val event = pendingSaveEvent ?: return@LaunchedEffect
        delay(SAVE_NOTICE_DURATION_MILLIS)
        onSaveEventShown(event.id)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(VIEWER_BACKGROUND)
            .systemBarsPadding(),
    ) {
        ViewerTopBar(
            page = pagerState.currentPage + 1,
            total = urls.size,
            onClose = onClose,
            saving = urls[pagerState.currentPage] in savingUrls,
            onSave = { onSave(urls[pagerState.currentPage]) },
            onShare = { shareText(urls[pagerState.currentPage], null) },
            onOpenBrowser = { onOpenBrowser(urls[pagerState.currentPage]) },
        )

        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxWidth().weight(1f),
            beyondViewportPageCount = 1,
            pageSpacing = Spacing.lg,
        ) { page ->
            key(urls[page]) {
                ZoomableImage(
                    url = urls[page],
                    isCurrentPage = page == pagerState.currentPage,
                    isSettledPage = page == pagerState.settledPage,
                    paging = pagerState.isScrollInProgress,
                    pagingPreviews = pagingPreviews,
                    zoomState = rememberViewerZoomState(),
                    onDismiss = onClose,
                    onCanDismissByDragChanged = { canDismissByDrag = it },
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = Spacing.xl, end = Spacing.xl, bottom = Spacing.xxl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (urls.size > 1) PageDots(count = urls.size, current = pagerState.currentPage)
            val hint = if (canDismissByDrag) Res.string.viewer_gesture_hint else Res.string.viewer_zoom_hint
            Text(
                text = notice ?: stringResource(hint),
                style = MaterialTheme.typography.labelMedium,
                color = VIEWER_SECONDARY_CONTENT,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun ViewerTopBar(
    page: Int,
    total: Int,
    onClose: () -> Unit,
    saving: Boolean,
    onSave: () -> Unit,
    onShare: () -> Unit,
    onOpenBrowser: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(horizontal = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onClose) {
            PlazaIcon(
                Icons.Default.Close,
                contentDescription = stringResource(Res.string.action_close),
                tint = VIEWER_CONTENT,
            )
        }
        Text(
            text = stringResource(Res.string.viewer_page, page, total),
            style =
            MaterialTheme.typography.titleSmall.copy(
                fontWeight = FontWeight.Medium,
                fontFeatureSettings = TABULAR_FIGURES,
            ),
            color = VIEWER_CONTENT,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onSave, enabled = !saving) {
            PlazaIcon(
                PlazaIcons.Download,
                contentDescription = stringResource(Res.string.viewer_save),
                tint = if (saving) VIEWER_INACTIVE_DOT else VIEWER_CONTENT,
            )
        }
        IconButton(onClick = onShare) {
            PlazaIcon(Icons.Default.Share, contentDescription = stringResource(Res.string.action_share), tint = VIEWER_CONTENT)
        }
        IconButton(onClick = onOpenBrowser) {
            PlazaIcon(
                PlazaIcons.OpenInNew,
                contentDescription = stringResource(Res.string.action_open_in_browser),
                tint = VIEWER_CONTENT,
            )
        }
    }
}

@Composable
private fun PageDots(
    count: Int,
    current: Int,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        repeat(count) { index ->
            val active = index == current
            Box(
                Modifier
                    .width(if (active) 20.dp else 8.dp)
                    .height(8.dp)
                    .clip(CircleShape)
                    .background(if (active) VIEWER_CONTENT else VIEWER_INACTIVE_DOT),
            )
        }
    }
}

@Composable
internal fun rememberViewerZoomState(): CoilZoomState = rememberCoilZoomState(
    subsamplingImageGenerators = persistentListOf(SampledImagesOnly),
)

private data object SampledImagesOnly : CoilComposeSubsamplingImageGenerator {
    override suspend fun generateImage(
        context: PlatformContext,
        imageLoader: ImageLoader,
        result: SuccessResult,
        painter: Painter,
    ): SubsamplingImageGenerateResult? =
        if (result.isSampled) null else SubsamplingImageGenerateResult.Error("Preview uses original pixels")
}

internal class SvgPagingPreviews {
    private val images = linkedMapOf<String, ImageBitmap>()

    operator fun get(url: String): ImageBitmap? = images[url]

    fun put(url: String, image: ImageBitmap) {
        images.remove(url)
        images[url] = image
        if (images.size > 3) images.remove(images.keys.first())
    }
}

private const val MAX_SVG_EDGE_PX = 8192

// At most 12.2 MiB per ARGB preview, with the same edge limit as the playback surface.
internal fun svgPagingSize(width: Int, height: Int): IntSize {
    val scale = minOf(1.0, sqrt(3_200_000.0 / width / height), MAX_SVG_EDGE_PX.toDouble() / maxOf(width, height))
    return IntSize((width * scale).toInt().coerceAtLeast(1), (height * scale).toInt().coerceAtLeast(1))
}

@Composable
internal fun ZoomableImage(
    url: String,
    isCurrentPage: Boolean,
    zoomState: CoilZoomState,
    onDismiss: () -> Unit,
    onCanDismissByDragChanged: (Boolean) -> Unit,
    isSettledPage: Boolean = isCurrentPage,
    paging: Boolean = false,
    pagingPreviews: SvgPagingPreviews? = null,
) {
    var dragY by remember { mutableFloatStateOf(0f) }
    var retryToken by remember { mutableIntStateOf(0) }
    var allowMetered by remember { mutableStateOf(false) }
    val context = LocalPlatformContext.current
    val request = remember(context, url, allowMetered) {
        ImageRequest
            .Builder(context)
            .data(url)
            // Keep the overview within Coil's bitmap cap. ZoomImage reads details from the source.
            .size(Size.ORIGINAL)
            .allowMeteredImage(allowMetered)
            .build()
    }
    zoomState.zoomable.setReadMode(VerticalReadMode)
    val zoom = zoomState.zoomable
    val canDismissByDrag = zoom.scrollEdge.vertical == Edge.BOTH && zoom.transform.scale.scaleX <= zoom.minScale
    LaunchedEffect(isCurrentPage, canDismissByDrag) {
        if (isCurrentPage) onCanDismissByDragChanged(canDismissByDrag)
    }

    var loadError by remember(request, retryToken) { mutableStateOf<Throwable?>(null) }
    var animation by remember(request) { mutableStateOf<AnimatedSvgImage?>(null) }
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
    val svg = animation?.takeIf { it.width > 0 && it.height > 0 }
    // currentPage changes halfway through a swipe. Keep the old player until the pager
    // settles so reversing a drag never creates a second browser or restarts the first.
    val player = svg?.takeIf { isSettledPage && lifecycle == Lifecycle.State.RESUMED }
    var playing by remember(player) { mutableStateOf(false) }
    // A memory-cache hit can display Coil's vector placeholder before onState reports success.
    // Use the previous visit's bitmap from the very first draw of an incoming page.
    var still by remember(request, pagingPreviews) { mutableStateOf(pagingPreviews?.get(url)) }
    if (svg != null && still == null) {
        val density = LocalDensity.current
        LaunchedEffect(url, svg, pagingPreviews) {
            val painter = svg.asPainter(context)
            still = withContext(Dispatchers.Default) {
                // A failed software draw leaves Coil's original painter in charge.
                runCatchingExceptCancellation {
                    val (width, height) = svgPagingSize(svg.width, svg.height)
                    val target = ImageBitmap(width, height)
                    val bounds = DrawSize(width.toFloat(), height.toFloat())
                    CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(target), bounds) {
                        with(painter) { draw(size) }
                    }
                    target
                }.getOrNull()
            }
        }
    }
    val cached = still
    if (isSettledPage && cached != null && pagingPreviews != null) {
        LaunchedEffect(url, cached, pagingPreviews) { pagingPreviews.put(url, cached) }
    }
    val preview = cached?.takeIf { paging || (svg != null && !playing) }
    val dismissDragThresholdPx = with(LocalDensity.current) { DISMISS_DRAG_THRESHOLD.toPx() }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
            .pointerInput(canDismissByDrag, dismissDragThresholdPx, onDismiss) {
                if (!canDismissByDrag) return@pointerInput
                detectVerticalDragGestures(
                    onDragEnd = {
                        if (abs(dragY) > dismissDragThresholdPx) onDismiss()
                        dragY = 0f
                    },
                    onDragCancel = { dragY = 0f },
                ) { _, delta -> dragY += delta }
            },
        contentAlignment = Alignment.Center,
    ) {
        key(retryToken, allowMetered) {
            // ZoomImage stays on top for gestures. Match its displayed bounds without resizing
            // the browser viewport on every pinch or pan.
            if (player != null) {
                player.Playback(
                    // Keep the native view visible until its first visual-state callback.
                    paused = paging && playing,
                    modifier = Modifier
                        // VerticalReadMode starts at full width, even for multi-screen reports.
                        .wrapContentHeight(unbounded = true)
                        .heightIn(max = with(LocalDensity.current) { MAX_SVG_EDGE_PX.toDp() })
                        .aspectRatio(player.width.toFloat() / player.height)
                        .graphicsLayer {
                            val rect = zoom.contentDisplayRectF
                            if (!playing || paging || size.isEmpty() || rect.width <= 0f || rect.height <= 0f) {
                                alpha = 0f
                                return@graphicsLayer
                            }
                            scaleX = rect.width / size.width
                            scaleY = scaleX
                            translationX = rect.center.x - zoom.containerSize.width / 2f
                            translationY = rect.center.y - zoom.containerSize.height / 2f + dragY
                        },
                    onReady = { playing = true },
                    onFailed = { animation = null },
                )
            }
            CoilZoomAsyncImage(
                model = request,
                contentDescription = null,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationY = dragY
                        if (playing && !paging &&
                            zoom.contentDisplayRectF.width > 0f && zoom.contentDisplayRectF.height > 0f
                        ) {
                            alpha = 0f
                        }
                    }
                    .drawWithContent {
                        if (preview == null) return@drawWithContent drawContent()
                        val rect = zoom.contentDisplayRectF
                        if (rect.width <= 0f || rect.height <= 0f) return@drawWithContent drawContent()
                        translate(rect.left, rect.top) {
                            drawImage(
                                preview,
                                dstSize = IntSize(rect.width.roundToInt().coerceAtLeast(1), rect.height.roundToInt().coerceAtLeast(1)),
                            )
                        }
                    },
                zoomState = zoomState,
                onState = { state ->
                    animation = (state as? AsyncImagePainter.State.Success)?.result?.image as? AnimatedSvgImage
                    loadError = (state as? AsyncImagePainter.State.Error)?.result?.throwable
                },
            )
        }
        loadError?.let { error ->
            val deferred = error is ImagesDeferredException
            ImageFailure(
                url = url,
                deferred = deferred,
                failure = if (deferred) null else diagnoseImageFailure(error),
                onRetry = { if (deferred) allowMetered = true else retryToken++ },
            )
        }
    }
}

@Composable
private fun ImageFailure(
    url: String,
    deferred: Boolean,
    failure: ImageLoadFailure?,
    onRetry: () -> Unit,
) {
    val reason = imageLoadFailureText(failure)
    Surface(
        color = VIEWER_ACTION_CONTAINER,
        contentColor = VIEWER_CONTENT,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.padding(horizontal = Spacing.lg),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = Spacing.lg, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            PlazaIcon(
                Icons.Default.Warning,
                contentDescription = null,
                tint = VIEWER_WARNING,
                modifier = Modifier.size(20.dp),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    stringResource(
                        if (deferred) Res.string.viewer_deferred_wifi_only else Res.string.viewer_load_failed,
                    ),
                    style = MaterialTheme.typography.labelLarge,
                )
                // Why it failed, above which file failed: 重试 is on this card and the reason is what
                // says whether it is worth pressing — a Cloudflare challenge will refuse it again, and
                // 用浏览器打开 in the bar above is the way through.
                if (reason != null) {
                    Text(
                        reason,
                        style = MaterialTheme.typography.labelSmall,
                        color = VIEWER_SECONDARY_CONTENT,
                    )
                }
                Text(
                    url.toFileName(),
                    style = MaterialTheme.typography.labelSmall,
                    color = VIEWER_SECONDARY_CONTENT,
                )
            }
            Surface(
                onClick = onRetry,
                color = VIEWER_RETRY_CONTAINER,
                contentColor = VIEWER_CONTENT,
                shape = CircleShape,
            ) {
                Text(
                    stringResource(
                        if (deferred) Res.string.action_load_anyway else Res.string.action_retry,
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }
    }
}

/*
 * Fixed colours rather than theme roles: this screen is the same near-black in light and dark mode,
 * because it is a lightbox — the image is the content and everything else steps out of its way.
 */
private const val SAVE_NOTICE_DURATION_MILLIS = 1_800L

private val VIEWER_BACKGROUND = Color(0xFF0E0E11)
private val VIEWER_CONTENT = Color(0xFFE9E9EE)
private val VIEWER_SECONDARY_CONTENT = Color(0xFFC9C9D2)
private val VIEWER_INACTIVE_DOT = Color(0xFF5A5A64)
private val VIEWER_ACTION_CONTAINER = Color(0x1AFFFFFF)
private val VIEWER_RETRY_CONTAINER = Color(0x24FFFFFF)
private val VIEWER_WARNING = Color(0xFFF2B8B5)

private val VerticalReadMode = ReadMode(sizeType = ReadMode.SIZE_TYPE_VERTICAL)
private val DISMISS_DRAG_THRESHOLD = 120.dp

@Preview(showBackground = true, widthDp = 360, heightDp = 800, name = "8h 图片查看器")
@Composable
private fun ImageViewerPreview() {
    ImageViewerScreen(
        urls = listOf("https://www.nodeseek.com/static/nft-list-ruleset.png"),
        initialIndex = 0,
        onClose = {},
    )
}
