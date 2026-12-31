package io.github.plaza.designsys.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.Test
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
class ThemeSchemeOverrideTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `temporary scheme override applies normally but eink remains authoritative`() {
        val seasonal = lightColorScheme(primary = Color(0xFF8A3B32), surface = Color(0xFFFFF3E4))
        val einkEnabled = mutableStateOf(false)
        val observed = mutableStateOf<Triple<Color, Color, Boolean>?>(null)
        composeRule.setContent {
            PlazaTheme(
                darkTheme = true,
                softPalette = PlazaSoftPalette.PAPER,
                schemeOverride = seasonal,
                einkMode = einkEnabled.value,
            ) {
                val scheme = MaterialTheme.colorScheme
                val isEink = LocalEinkMode.current
                SideEffect { observed.value = Triple(scheme.primary, scheme.surface, isEink) }
            }
        }
        composeRule.runOnIdle {
            assertEquals(Triple(seasonal.primary, seasonal.surface, false), observed.value)
            einkEnabled.value = true
        }
        composeRule.runOnIdle {
            assertEquals(Triple(Color.Black, Color.White, true), observed.value)
        }
    }
}
