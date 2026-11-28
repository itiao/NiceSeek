package io.github.nodyssey.ui.postlist

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** The category glyphs from NodeSeek's sidebar sprite, on its original 48-unit viewport. */
internal object BoardIcons {
    private fun outline(name: String, vararg paths: String): ImageVector {
        val builder = ImageVector.Builder(name, 24.dp, 24.dp, 48f, 48f)
        paths.forEach { path ->
            builder.addPath(
                pathData = addPathNodes(path),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 4f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
        return builder.build()
    }

    private val allBoards by lazy { outline("BoardAll", "M10 10h10v10H10z", "M28 10h10v10H28z", "M10 28h10v10H10z", "M28 28h10v10H28z") }
    private val daily by lazy { outline("BoardDaily", "M11 18.167c0-.092.075-.167.167-.167h23.666c.092 0 .167.075.167.167V30c0 6.627-5.373 12-12 12s-12-5.373-12-12V18.167Z", "M35 30a6 6 0 0 0 0-12", "M11 8v3m24-3v3M23 5v6") }
    private val tech by lazy { outline("BoardTech", "m40 9-3-3H8l18 18L8 42h29l3-3") }
    private val info by lazy { outline("BoardInfo", "M9.858 38.142c7.81 7.81 20.474 7.81 28.284 0L9.858 9.858c-7.81 7.81-7.81 20.474 0 28.284ZM33.9 33.9l5.27-21.986M24 24l13.172-13.172M14.1 14.1l21.986-5.27M44 8a4 4 0 1 1-8 0 4 4 0 0 1 8 0Z") }
    private val review by lazy { outline("BoardReview", "M24.778 7c-11.046 0-20 8.954-20 20 0 5.23 1.713 10.436 5 14h30c3.286-3.564 5-8.77 5-14 0-11.046-8.954-20-20-20Z", "M28.778 30a4 4 0 1 1-8 0 4 4 0 0 1 8 0Z", "M24.778 20v6m0-14v2m-15 14h2m2-10 1.414 1.414M37.778 28h2m-5-8.586L36.192 18") }
    private val trade by lazy { outline("BoardTrade", "M24 2v44M35 6H20a9 9 0 1 0 0 18m-7 18h15a9 9 0 1 0 0-18h-8") }
    private val carpool by lazy { outline("BoardCarpool", "M13.5 32a2.5 2.5 0 1 0 0-5 2.5 2.5 0 0 0 0 5Zm21 0a2.5 2.5 0 1 0 0-5 2.5 2.5 0 0 0 0 5Z", "M7 37a3 3 0 0 1-3-3v-9.29a6 6 0 0 1 3.319-5.368l.682-.34 2.31-9.91A4 4 0 0 1 14.205 6h19.688a4 4 0 0 1 3.904 3.128l2.205 9.873.68.34A6 6 0 0 1 44 24.709V34a3 3 0 0 1-3 3h-1.997v1A4.001 4.001 0 0 1 31 38v-1H17v1a4 4 0 1 1-8 0v-1H7Z", "M14 22h20l-1.652-7.434A2 2 0 0 0 30.396 13H17.604a2 2 0 0 0-1.952 1.566L14 22Z") }
    private val promotion by lazy { outline("BoardPromotion", "m20 33 6 2s15-3 17-3 2 2 0 4-9 8-15 8-10-3-14-3H4", "M4 29c2-2 6-5 10-5s13.5 4 15 6-3 5-3 5", "M29 15h10a3 3 0 0 1 3 3v0a3 3 0 0 1-3 3H29a3 3 0 0 1-3-3v0a3 3 0 0 1 3-3Z", "M26 9h16") }
    private val life by lazy { outline("BoardLife", "M23.784 10.372c-5.11-4.56-11.14-6.225-15.526-3.692C2.04 10.27 1.477 20.934 7 30.5c3.63 6.29 8.989 10.538 14 11.69", "M18.258 17.5c-5.523 9.566-4.96 20.23 1.258 23.82s15.736-1.254 21.259-10.82 4.96-20.23-1.259-23.82C33.3 3.09 23.781 7.934 18.258 17.5Z") }
    private val dev by lazy { outline("BoardDev", "M6 8h36a2 2 0 0 1 2 2v28a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V10a2 2 0 0 1 2-2Z", "m12 18 7 6-7 6m11 2h13") }
    private val photo by lazy { outline("BoardPhoto", "M44 24a20 20 0 1 1-40 0 20 20 0 0 1 40 0Z", "m9 37 8-9 16 13", "M22 17a4 4 0 1 1-8 0 4 4 0 0 1 8 0Z", "m24 33 8-10 10 8") }
    private val expose by lazy { outline("BoardExpose", "M33 5h8a2 2 0 0 1 2 2v8m0 18v8a2 2 0 0 1-2 2h-8m-18 0H7a2 2 0 0 1-2-2v-8m0-18V7a2 2 0 0 1 2-2h8", "M24 38c6.627 0 12-6.268 12-14s-5.373-14-12-14-12 6.268-12 14 5.373 14 12 14Z", "M6 24h36m-21.93 6.106c1.267.937 2.577 1.405 3.93 1.405 1.352 0 2.698-.468 4.038-1.405") }
    private val meaningless by lazy { outline("BoardMeaningless", "m12 6-6 6m36 24-6 6M22 6 6 22M32 6 6 32M42 6 6 42m36-26L16 42m26-16L26 42") }
    private val sandbox by lazy { outline("BoardSandbox", "M12 4h24", "m10.777 30 7.242-14.961V4h12.01v11.039L37.245 30", "M7.794 43.673a3.273 3.273 0 0 1-1.52-4.372L10.777 30S18 35 24 30c6-5 13.246 0 13.246 0l4.49 9.305A3.273 3.273 0 0 1 38.787 44H9.22c-.494 0-.981-.112-1.426-.327Z") }

    fun forSlug(slug: String?): ImageVector = when (slug) {
        null -> allBoards
        "daily" -> daily
        "tech" -> tech
        "info" -> info
        "review" -> review
        "trade" -> trade
        "carpool" -> carpool
        "promotion" -> promotion
        "life" -> life
        "dev" -> dev
        "photo-share" -> photo
        "expose" -> expose
        "meaningless" -> meaningless
        "sandbox" -> sandbox
        "inside" -> Icons.Default.Lock
        else -> Icons.Default.Info
    }
}
