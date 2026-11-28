package io.github.nodyssey.di

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.nodyssey.core.VpsCurrency
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class VpsCalculatorContainerTest {
    @Test
    fun `retired graph cancels a forced exchange rate refresh`() = runTest {
        val container = DefaultAppContainer(ApplicationProvider.getApplicationContext<Context>())
        val repository = try {
            container.vpsCalculatorRepository
        } finally {
            container.shutdown()
        }
        try {
            repository.getExchangeRate(VpsCurrency.USD, forceRefresh = true)
            fail("Expected the retired graph to cancel the refresh")
        } catch (expected: CancellationException) {
            assertEquals("Site graph retired", expected.message)
        }
    }
}
