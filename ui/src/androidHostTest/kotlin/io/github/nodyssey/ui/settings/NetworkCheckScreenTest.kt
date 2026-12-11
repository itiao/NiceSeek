package io.github.nodyssey.ui.settings

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.nodyssey.data.diagnostics.DeviceIdentity
import io.github.nodyssey.data.diagnostics.EgressComparison
import io.github.nodyssey.data.diagnostics.EgressSide
import io.github.nodyssey.data.diagnostics.EgressTrace
import io.github.nodyssey.data.diagnostics.IpFamily
import io.github.nodyssey.data.diagnostics.NetworkEnvironment
import io.github.nodyssey.data.diagnostics.NetworkTransport
import io.github.nodyssey.data.diagnostics.PostResponseDiagnostic
import io.github.nodyssey.data.diagnostics.SessionSummary
import io.github.nodyssey.ui.login.WebViewInspection
import io.github.plaza.designsys.theme.PlazaTheme
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h1800dp")
class NetworkCheckScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @After
    fun disableRemoteInspectionAfterTest() {
        WebViewInspection.setEnabled(false)
    }

    @Test
    fun `VPN true is rendered as connected`() {
        assertVpnState(true, "已连接")
    }

    @Test
    fun `VPN false is rendered as disconnected`() {
        assertVpnState(false, "未连接")
    }

    @Test
    fun `VPN null is rendered as unknown`() {
        assertVpnState(null, "未知")
    }

    @Test
    fun `search failure and egress comparison are rendered in the diagnostic report`() {
        composeRule.setContent {
            PlazaTheme {
                NetworkCheckScreen(
                    state = NetworkCheckUiState(
                        searchFailure = SEARCH_FAILURE,
                        egress = EGRESS,
                    ),
                    onBack = {},
                    onRerun = {},
                )
            }
        }

        composeRule.onNodeWithText("最近一次搜索请求失败").assertExists()
        composeRule.onAllNodesWithText(SEARCH_FAILURE.requestedUrl).assertCountEquals(2)
        composeRule.onNodeWithText("出口对比").assertExists()
        composeRule.onNodeWithText("原生请求").assertExists()
        composeRule.onNodeWithText("HKG", substring = true).assertExists()
        composeRule.onNodeWithText("不同").assertExists()
    }

    @Test
    fun `the diagnostic screen switch enables remote WebView inspection`() {
        WebViewInspection.setEnabled(false)
        composeRule.setContent {
            PlazaTheme {
                NetworkCheckScreen(
                    state = NetworkCheckUiState(),
                    onBack = {},
                    onRerun = {},
                )
            }
        }

        composeRule.onNode(hasClickAction() and hasText("chrome://inspect", substring = true)).performClick()
        composeRule.runOnIdle { assertTrue(WebViewInspection.enabled.value) }
    }

    private fun assertVpnState(vpnActive: Boolean?, expectedValue: String) {
        composeRule.setContent {
            PlazaTheme {
                NetworkCheckScreen(
                    state = NetworkCheckUiState(environment = vpnEnvironment(vpnActive)),
                    onBack = {},
                    onRerun = {},
                )
            }
        }
        composeRule.onNodeWithText("VPN").assertExists()
        composeRule.onNodeWithText(expectedValue).assertExists()
    }

    private companion object {
        fun vpnEnvironment(vpnActive: Boolean?) =
            NetworkEnvironment(
                device = DeviceIdentity(model = "Test device", osVersion = "Test OS"),
                appVersion = "test",
                transport = NetworkTransport.WIFI,
                vpnActive = vpnActive,
                metered = false,
                proxy = null,
                dohServers = emptyList(),
                customTabsProvider = null,
                defaultBrowser = null,
                session = SessionSummary(
                    signedIn = false,
                    hasClearance = false,
                    cookieNames = emptyList(),
                    webView = null,
                ),
            )

        val SEARCH_FAILURE =
            PostResponseDiagnostic(
                recordedAtMillis = 1_794_643_682_000L,
                requestedUrl = "https://www.nodeseek.com/search?keyword=regression-check",
                finalUrl = "https://www.nodeseek.com/search?keyword=regression-check",
                statusCode = 403,
                server = "cloudflare",
                cfRay = null,
                cfMitigated = false,
                contentType = "html",
                sampledBytes = 128,
                bodyFeatures = listOf("cf-block-page"),
                sentCookieNames = listOf("session"),
                receivedCookieNames = emptyList(),
                remoteAddress = null,
                protocol = "h2",
                tlsVersion = "TLSv1.3",
                routeEchBytes = null,
            )
        val EGRESS =
            EgressComparison(
                native = EgressSide.Answered(EgressTrace(IpFamily.V4, "HKG", "HK", "http/2", "TLSv1.3")),
                webView = EgressSide.Answered(EgressTrace(IpFamily.V6, "NRT", "JP", "http/3", "TLSv1.3")),
                sameAddress = false,
            )
    }
}
