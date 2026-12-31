package io.github.nodyssey.ui.settings.theme

import io.github.plaza.designsys.theme.PlazaSoftPalette
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ThemePresetsTest {
    @Test
    fun `ink paper is a selectable fixed preset with its own stable id`() {
        val paper = presetById("ink_paper")

        assertEquals("ink_paper", paper.id)
        assertEquals(PlazaSoftPalette.PAPER, paper.softPalette)
        assertTrue(paper.hasFixedColors)
        assertTrue(ThemePresets.any { it.id == "ink_paper" })
    }
}
