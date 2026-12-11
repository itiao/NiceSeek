package io.github.nodyssey.ui.settings

import io.github.nodyssey.data.diagnostics.AppIdentity
import io.github.nodyssey.data.diagnostics.DeviceIdentity
import io.github.nodyssey.data.diagnostics.EgressComparison
import io.github.nodyssey.data.diagnostics.EgressSide
import io.github.nodyssey.data.diagnostics.EgressTrace
import io.github.nodyssey.data.diagnostics.IpFamily
import io.github.nodyssey.data.diagnostics.NetworkDiagnostics
import io.github.nodyssey.data.diagnostics.NetworkEnvironment
import io.github.nodyssey.data.diagnostics.NetworkTransport
import io.github.nodyssey.data.diagnostics.PostResponseDiagnostic
import io.github.nodyssey.data.diagnostics.ProbeResult
import io.github.nodyssey.data.diagnostics.ProbeTarget
import io.github.nodyssey.data.diagnostics.ProbeTiming
import io.github.nodyssey.data.diagnostics.SessionSummary
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NetworkCheckViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val diagnostics = FakeNetworkDiagnostics()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `the second probe does not start until the first has answered`() = runTest(dispatcher) {
        NetworkCheckViewModel(diagnostics)
        advanceUntilIdle()
        assertEquals(listOf(ProbeTarget.FORUM), diagnostics.started)
        diagnostics.answer(ProbeTarget.FORUM)
        advanceUntilIdle()
        assertEquals(listOf(ProbeTarget.FORUM, ProbeTarget.UPDATES), diagnostics.started)
    }

    @Test
    fun `recent search failure and egress comparison are included in state`() = runTest(dispatcher) {
        diagnostics.postFailure = failure("post")
        diagnostics.searchFailure = failure("search")
        diagnostics.egress =
            EgressComparison(
                native = EgressSide.Answered(EgressTrace(IpFamily.V4, "HKG", "HK", "http/2", "TLSv1.3")),
                webView = EgressSide.Answered(EgressTrace(IpFamily.V6, "NRT", "JP", "http/3", "TLSv1.3")),
                sameAddress = false,
            )
        val viewModel = NetworkCheckViewModel(diagnostics)
        advanceUntilIdle()
        diagnostics.answer(ProbeTarget.FORUM)
        advanceUntilIdle()
        diagnostics.answer(ProbeTarget.UPDATES)
        advanceUntilIdle()

        assertEquals(diagnostics.postFailure, viewModel.uiState.value.postFailure)
        assertEquals(diagnostics.searchFailure, viewModel.uiState.value.searchFailure)
        assertEquals(diagnostics.egress, viewModel.uiState.value.egress)
        assertEquals(1, diagnostics.egressCalls)
    }

    @Test
    fun `asking again while a run is in flight does not start a second one`() = runTest(dispatcher) {
        val viewModel = NetworkCheckViewModel(diagnostics)
        advanceUntilIdle()
        viewModel.run()
        viewModel.run()
        advanceUntilIdle()
        assertEquals(listOf(ProbeTarget.FORUM), diagnostics.started)
    }
}

private fun failure(query: String) =
    PostResponseDiagnostic(
        recordedAtMillis = 1_794_643_682_000L,
        requestedUrl = "https://www.nodeseek.com/search?keyword=$query",
        finalUrl = "https://www.nodeseek.com/search?keyword=$query",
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

private class FakeNetworkDiagnostics : NetworkDiagnostics {
    val started = mutableListOf<ProbeTarget>()
    private val pending = mutableMapOf<ProbeTarget, CompletableDeferred<ProbeResult>>()
    var postFailure: PostResponseDiagnostic? = null
    var searchFailure: PostResponseDiagnostic? = null
    var egress: EgressComparison? = null
    var egressCalls = 0

    override suspend fun recentPostFailure(): PostResponseDiagnostic? = postFailure
    override suspend fun recentSearchFailure(): PostResponseDiagnostic? = searchFailure
    override suspend fun egressComparison(): EgressComparison? {
        egressCalls++
        return egress
    }

    override suspend fun environment(): NetworkEnvironment =
        NetworkEnvironment(
            device = DeviceIdentity("Pixel 8", "Android 15 (API 35)"),
            appVersion = "1.2.12",
            transport = NetworkTransport.WIFI,
            vpnActive = true,
            metered = false,
            proxy = null,
            dohServers = emptyList(),
            customTabsProvider = AppIdentity("Chrome", "com.android.chrome"),
            defaultBrowser = AppIdentity("Chrome", "com.android.chrome"),
            session = SessionSummary(
                signedIn = true,
                hasClearance = true,
                cookieNames = listOf("session", "cf_clearance"),
                webView = AppIdentity("Android System WebView 131.0.6778.39", "com.google.android.webview"),
            ),
        )

    override suspend fun probe(target: ProbeTarget): ProbeResult {
        started += target
        return pending.getOrPut(target) { CompletableDeferred() }.await()
    }

    fun answer(target: ProbeTarget) {
        pending.getOrPut(target) { CompletableDeferred() }.complete(ANSWER)
    }

    private companion object {
        val ANSWER =
            ProbeResult.Answered(
                statusCode = 200,
                timing = ProbeTiming(
                    dnsMillis = 12,
                    connectMillis = 40,
                    tlsMillis = 60,
                    firstByteMillis = 200,
                    totalMillis = 1_200,
                    bytes = 60_000,
                ),
            )
    }
}
