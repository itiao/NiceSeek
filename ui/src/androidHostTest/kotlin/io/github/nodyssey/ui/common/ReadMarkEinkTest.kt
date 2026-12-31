package io.github.nodyssey.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.font.FontWeight
import io.github.nodyssey.data.settings.ReadMarkStyle
import io.github.plaza.designsys.theme.LocalPlazaLayers
import io.github.plaza.designsys.theme.PlazaTheme
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.Test
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
class ReadMarkEinkTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `block uses paper grey with strong ink while dim uses grey title on paper`() {
        val observed = mutableStateOf<Map<ReadMarkStyle, ReadMarkColors>>(emptyMap())
        composeRule.setContent {
            PlazaTheme(einkMode = true) {
                CaptureReadMark(ReadMarkStyle.BLOCK) { colors ->
                    observed.value = observed.value + (ReadMarkStyle.BLOCK to colors)
                }
                CaptureReadMark(ReadMarkStyle.DIM) { colors ->
                    observed.value = observed.value + (ReadMarkStyle.DIM to colors)
                }
            }
        }
        composeRule.runOnIdle {
            val block = requireNotNull(observed.value[ReadMarkStyle.BLOCK])
            val dim = requireNotNull(observed.value[ReadMarkStyle.DIM])
            assertEquals(Color(0xFFE8E8E8), block.card)
            assertEquals(Color.Black, block.outline)
            assertEquals(Color.Black, block.title)
            assertEquals(FontWeight.SemiBold, block.weight)
            assertEquals(Color.White, dim.card)
            assertEquals(Color.Black, dim.outline)
            assertEquals(Color(0xFF3D3D3D), dim.title)
            assertEquals(FontWeight.Medium, dim.weight)
        }
    }
}

private data class ReadMarkColors(val card: Color, val outline: Color?, val title: Color, val weight: FontWeight)

@Composable
private fun CaptureReadMark(style: ReadMarkStyle, onCaptured: (ReadMarkColors) -> Unit) {
    CompositionLocalProvider(LocalReadMarkPaint provides ReadMarkPaint(style = style)) {
        val colors = ReadMarkColors(
            card = readMarkCardColor(isRead = true),
            outline = LocalPlazaLayers.current.cardBorder,
            title = readMarkTitleColor(isRead = true),
            weight = readMarkTitleWeight(isRead = true),
        )
        SideEffect { onCaptured(colors) }
    }
}
