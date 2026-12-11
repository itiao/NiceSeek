package io.github.nodyssey.ui.tools

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import io.github.plaza.core.net.UserAgent
import io.github.nodyssey.data.probe.ProbeError
import io.github.nodyssey.data.probe.ProbeKind
import io.github.nodyssey.data.probe.ProbePanel
import io.github.nodyssey.data.probe.ProbeSnapshot
import io.github.nodyssey.data.probe.ProbeTurnstileChallenge
import io.github.plaza.designsys.theme.PlazaTheme
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h800dp")
class ProbeTurnstileFormTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `CFSM form renders Turnstile inline and does not save on challenge load`() {
        val panel = ProbePanel(
            id = "cfsm",
            name = "CF-Server-Monitor",
            address = "https://1wq.boom.de5.net",
            kind = ProbeKind.CFSM,
            snapshot = ProbeSnapshot(emptyList(), 0L),
        )
        var loadedAddress: String? = null
        var tokenSubmitted = false
        var saved = false

        composeRule.setContent {
            PlazaTheme {
                ProbeEditorSheet(
                    editor = ProbeEditorState(panel = panel, error = ProbeError.TURNSTILE_REQUIRED),
                    onDismiss = {},
                    onSave = { _, _, _, _ -> saved = true },
                    onRemove = {},
                    turnstileUserAgent = UserAgent("test-user-agent", isWebViewDefault = false),
                    onLoadTurnstileChallenge = { address, kind ->
                        loadedAddress = address
                        ProbeTurnstileChallenge(
                            origin = address,
                            siteKey = "1x00000000000000000000AA",
                        )
                    },
                    onSubmitTurnstileToken = { _, _, _ -> tokenSubmitted = true },
                )
            }
        }

        composeRule.waitUntil(timeoutMillis = 5_000) { loadedAddress != null }
        composeRule.onNodeWithContentDescription("验证面板").assertIsDisplayed()
        assertFalse("loading the widget must not submit a challenge token", tokenSubmitted)
        assertFalse("loading the widget must not retry panel save", saved)
    }
}
