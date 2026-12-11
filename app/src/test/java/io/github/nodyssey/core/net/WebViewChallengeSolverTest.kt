package io.github.nodyssey.core.net

import io.github.plaza.core.net.ChallengeSolution
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WebViewChallengeSolverTest {
    @Test
    fun `ordinary platform exception falls back as not solved and settles pending call`() = runBlocking {
        var cleanedUp = false

        val result = runWebViewChallengeSafely(onFailure = { cleanedUp = true }) {
            throw IllegalStateException("WebView unavailable")
        }

        assertEquals(ChallengeSolution.NotSolved, result)
        assertTrue(cleanedUp)
    }

    @Test
    fun `cancellation propagates without being converted to not solved`() {
        val cancellation = CancellationException("caller cancelled")
        var cleanedUp = false

        try {
            runBlocking {
                runWebViewChallengeSafely(onFailure = { cleanedUp = true }) {
                    throw cancellation
                }
            }
            throw AssertionError("Expected cancellation to propagate")
        } catch (caught: CancellationException) {
            assertEquals("caller cancelled", caught.message)
        }

        assertFalse(cleanedUp)
    }
}
