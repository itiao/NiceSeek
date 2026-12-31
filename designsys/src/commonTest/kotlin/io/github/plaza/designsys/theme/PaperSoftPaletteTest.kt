package io.github.plaza.designsys.theme

import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import kotlin.math.max
import kotlin.math.min
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class PaperSoftPaletteTest {
    @Test
    fun `paper palette keeps warm paper by day and near black ink by night`() {
        val light = PlazaSoftPalette.PAPER.colorScheme(darkTheme = false)
        val dark = PlazaSoftPalette.PAPER.colorScheme(darkTheme = true)

        assertEquals(0xFFFFFCF4.toInt(), light.surface.toArgb())
        assertEquals(0xFF11110F.toInt(), dark.surface.toArgb())
        assertNotEquals(EInkColorScheme.surface, light.surface)
        assertNotEquals(EInkColorScheme.surface, dark.surface)
        assertTrue(light.surface.luminance() > dark.surface.luminance())
        assertTrue(contrastRatio(light.onSurface, light.surface) >= 7.0)
        assertTrue(contrastRatio(dark.onSurface, dark.surface) >= 7.0)
    }

    private fun contrastRatio(first: androidx.compose.ui.graphics.Color, second: androidx.compose.ui.graphics.Color): Double {
        val a = first.luminance().toDouble()
        val b = second.luminance().toDouble()
        return (max(a, b) + 0.05) / (min(a, b) + 0.05)
    }
}
