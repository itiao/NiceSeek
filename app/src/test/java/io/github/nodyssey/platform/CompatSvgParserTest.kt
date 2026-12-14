package io.github.nodyssey.platform

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import coil3.BitmapImage
import coil3.ImageLoader
import coil3.annotation.ExperimentalCoilApi
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.fetch.SourceFetchResult
import coil3.request.Options
import coil3.size.Size
import coil3.svg.Svg
import coil3.svg.SvgDecoder
import kotlinx.coroutines.test.runTest
import okio.Buffer
import okio.FileSystem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalCoilApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CompatSvgParserTest {
    /**
     * The regression this exists for, stated as the difference it makes: the same bytes that the
     * stock parser refuses parse fine through ours. A `Check.Place` report is a character grid, so
     * `ch` is on the root and on every row in the file, and AndroidSVG treats a unit it cannot name
     * as fatal — one attribute is enough to lose the whole picture.
     */
    @Test
    fun `a report the stock parser refuses parses through the compat one`() {
        val report = fixture("check-place-ip-report.svg")

        val stock = runCatching { Svg.Parser.DEFAULT.parse(Buffer().writeUtf8(report)) }
        assertTrue("The stock parser was expected to fail on `ch`", stock.isFailure)

        val svg = CompatSvgParser().parse(Buffer().writeUtf8(report))
        assertTrue("Rewritten document should have a width", svg.width > 0f)
    }

    /**
     * The height comes back exact because `47em` at the document's own `font-size: 14px` is 658px and
     * nothing about the font enters into it. The width is `74ch`, which does depend on the font being
     * measured, so it is only asserted to be in the neighbourhood of 74 characters.
     */
    @Test
    fun `the document keeps the size the report was laid out at`() {
        val svg = CompatSvgParser().parse(Buffer().writeUtf8(fixture("check-place-ip-report.svg")))

        assertEquals(658f, svg.height, 0.5f)
        assertTrue("Unexpected width ${svg.width}", svg.width in 500f..700f)
    }

    @Test
    fun `ch lengths become em, which AndroidSVG resolves against the document's own font size`() {
        val rewritten =
            rewriteForAndroidSvg(
                """<svg width="10ch" height="2em"><rect x="1.5ch" y="0em" width="6ch"/></svg>""",
                GridMetrics,
            )

        assertNotNull(rewritten)
        assertTrue(rewritten!!, rewritten.contains("""x="0.9em""""))
        assertTrue(rewritten, rewritten.contains("""width="3.6em""""))
    }

    /**
     * The root is the one place the rewrite has to commit to pixels: AndroidSVG answers -1 when asked
     * how wide a font-relative document is, and an SVG with neither an intrinsic size nor a viewBox
     * gives Coil nothing to scale.
     */
    @Test
    fun `the root gets an absolute size, taken from the stylesheet's font size`() {
        val rewritten =
            rewriteForAndroidSvg(
                """<svg width="10ch" height="2em"><style>* { font-size: 14px; }</style></svg>""",
                GridMetrics,
            )

        assertTrue(rewritten!!, rewritten.contains("""width="84px""""))
        assertTrue(rewritten, rewritten.contains("""height="28px""""))
    }

    /** A `ch` in what the report *says* is text, not a length. Rewriting it would corrupt the report. */
    @Test
    fun `ch in text content is left alone`() {
        val rewritten =
            rewriteForAndroidSvg(
                """<svg width="10ch"><text x="0ch"><tspan>disk 5ch queue</tspan></text></svg>""",
                GridMetrics,
            )

        assertTrue(rewritten!!, rewritten.contains("disk 5ch queue"))
        assertTrue(rewritten, rewritten.contains("""x="0em""""))
    }

    @Test
    fun `text is dropped to its centre only where the document asked for a central baseline`() {
        val centred =
            rewriteForAndroidSvg(
                """<svg width="1ch"><style>text { dominant-baseline: central; }</style><text y="1em">a</text></svg>""",
                GridMetrics,
            )
        assertTrue(centred!!, centred.contains("""<text dy="0.35em" y="1em">"""))

        val plain =
            rewriteForAndroidSvg(
                """<svg width="1ch"><text y="1em">a</text></svg>""",
                GridMetrics,
            )
        assertTrue(plain!!, plain.contains("""<text y="1em">"""))
    }

    /**
     * The report says it is 10 columns wide; drawn in a font where `#` takes two columns, its one
     * line needs 20. Sizing to the declaration would clip half the line off the right edge, which is
     * what 网络质量's Braille sparklines did.
     */
    @Test
    fun `the root widens to fit a line whose glyphs are wider than their columns`() {
        val rewritten =
            rewriteForAndroidSvg(
                """<svg width="10ch" height="2em"><style>* { font-size: 10px; }</style>""" +
                    """<text x="0ch"><tspan>##########</tspan></text></svg>""",
                WideGlyphMetrics,
            )

        assertTrue(rewritten!!, rewritten.contains("""width="200px""""))
        assertTrue("height must not follow the width", rewritten.contains("""height="20px""""))
    }

    /** Null means "this one is already fine" — the caller then hands the parser the original bytes. */
    @Test
    fun `an SVG AndroidSVG already understands is not rewritten`() {
        assertNull(
            rewriteForAndroidSvg(
                """<svg width="100" height="100" viewBox="0 0 100 100"><circle cx="50" cy="50" r="40"/></svg>""",
                GridMetrics,
            ),
        )
    }

    @Test
    fun `textLength scales glyph advance to the requested report width`() {
        val rewritten =
            rewriteForAndroidSvg(
                """<svg width="200" height="40"><style>* { font-size: 10px; }</style>""" +
                    """<text x="14" y="20" textLength="90" lengthAdjust="spacingAndGlyphs">##########</text></svg>""",
                WideGlyphMetrics,
            )
        assertNotNull(rewritten)
        assertTrue(
            rewritten!!,
            rewritten.contains("""transform="translate(14,0) scale(0.45,1) translate(-14,0)"""),
        )
    }

    /** A vector decode keeps intrinsic geometry instead of baking the request size into a bitmap. */
    @Test
    fun `vector decoding preserves viewBox dimensions across request sizes`() = runTest {
        val markup =
            """<svg viewBox="0 0 200 100" width="100%" height="100%"><rect width="200" height="100" fill="#ff0000"/></svg>"""
        val thumbnail = decodeVector(markup, Size(64, 64))
        val large = decodeVector(markup, Size(1010, 2000))
        assertTrue("Vector SVG should not be sampled", !thumbnail.isSampled)
        assertTrue("Vector SVG should not become a bitmap", thumbnail.image !is BitmapImage)
        assertEquals(200, thumbnail.image.width)
        assertEquals(100, thumbnail.image.height)
        assertEquals(200, large.image.width)
        assertEquals(100, large.image.height)
    }

    @Test
    fun `vector rendering stays within the viewport when drawn on a scaled canvas`() = runTest {
        val markup =
            """<svg viewBox="0 0 100 50"><rect width="50" height="50" fill="#ff0000"/>""" +
                """<rect x="50" width="50" height="50" fill="#0000ff"/></svg>"""
        val decoded = decodeVector(markup, Size.ORIGINAL)
        val bitmap = Bitmap.createBitmap(400, 200, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.scale(2f, 2f)
        decoded.image.draw(canvas)
        assertEquals(Color.RED, bitmap.getPixel(50, 50))
        assertEquals(Color.BLUE, bitmap.getPixel(150, 50))
        assertEquals(Color.TRANSPARENT, bitmap.getPixel(300, 150))
    }

    /** A font in which the grid is exactly a grid: every character one `ch` wide. */
    private object GridMetrics : SvgTextMetrics {
        override val chWidthEm = 0.6f
        override val centralBaselineDyEm = 0.35f

        override fun widthOf(text: String, fontSizePx: Float) = text.length * chWidthEm * fontSizePx
    }

    /** A font where one glyph is wider than its column — Braille and box drawing on Android. */
    private object WideGlyphMetrics : SvgTextMetrics {
        override val chWidthEm = GridMetrics.chWidthEm
        override val centralBaselineDyEm = GridMetrics.centralBaselineDyEm

        override fun widthOf(text: String, fontSizePx: Float) =
            text.sumOf { if (it == '#') 2.0 else chWidthEm.toDouble() }.toFloat() * fontSizePx
    }

    private suspend fun decodeVector(markup: String, size: Size) =
        requireNotNull(
            SvgDecoder.Factory(parser = CompatSvgParser(), renderToBitmap = false)
                .create(
                    result =
                    SourceFetchResult(
                        source = ImageSource(source = Buffer().writeUtf8(markup), fileSystem = FileSystem.SYSTEM),
                        mimeType = "image/svg+xml",
                        dataSource = DataSource.MEMORY,
                    ),
                    options = Options(context = ApplicationProvider.getApplicationContext(), size = size),
                    imageLoader = ImageLoader(ApplicationProvider.getApplicationContext()),
                )?.decode(),
        )

    private fun fixture(name: String): String =
        requireNotNull(javaClass.classLoader?.getResourceAsStream("fixtures/$name")) {
            "Missing fixture: $name"
        }.bufferedReader().use { it.readText() }
}
