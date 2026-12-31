package io.github.plaza.designsys.image

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntSize
import coil3.Extras
import coil3.Image
import coil3.request.ImageRequest

/** Android and desktop JVM decode SVG through the vector decoder; iOS does not build this UI. */
internal const val PLATFORM_USES_VECTOR_SVG: Boolean = true

/** An inline still of an animated SVG, with the player that animates it in place without a tap. */
class AnimatedSvgPreview(val still: Image, val player: AnimatedSvgImage? = null) : Image by still {
    // The source bytes now live alongside the preview so the post can play it; the memory cache
    // has to count them or a screen of animated SVGs is evicted by half its real weight.
    override val size: Long get() = player?.size ?: still.size
}

/** Coil draws the still. The full-screen page and inline posts mount the player. */
interface AnimatedSvgImage : Image {
    @Composable
    fun Playback(
        modifier: Modifier,
        onReady: () -> Unit,
        onFailed: () -> Unit,
        paused: Boolean = false,
    )
}

val InlineSvgPreview = Extras.Key<IntSize?>(default = null)

/** The vector decoder reports isSampled=false even for previews, so each raster size needs its own key. */
fun ImageRequest.Builder.inlineSvgPreview(
    width: Int,
    height: Int,
    maxHeight: Int = height,
): ImageRequest.Builder = apply {
    val pixels = IntSize(width.coerceAtLeast(1), height.coerceAtLeast(1))
    if (!PLATFORM_USES_VECTOR_SVG) {
        size(pixels.width, pixels.height)
        return@apply
    }
    val visible = IntSize(pixels.width, minOf(pixels.height, maxHeight.coerceAtLeast(1)))
    size(visible.width, visible.height)
    extras.set(InlineSvgPreview, visible)
    memoryCacheKeyExtra("inlineSvg", "${visible.width}x${visible.height}")
}
