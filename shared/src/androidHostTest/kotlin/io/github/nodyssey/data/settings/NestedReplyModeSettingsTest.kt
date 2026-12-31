package io.github.nodyssey.data.settings
import io.github.nodyssey.data.testPreferenceStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
class NestedReplyModeSettingsTest {
    @Test fun defaultsToGroupedAndPersistsEveryMode() = runTest {
        val store = testPreferenceStore(backgroundScope)
        val settings = SettingsRepository(store)
        assertEquals(NestedReplyMode.GROUPED, settings.settings.first().nestedReplyMode)
        NestedReplyMode.entries.forEach { mode ->
            settings.setNestedReplyMode(mode)
            assertEquals(mode, settings.settings.first().nestedReplyMode)
        }
    }
}
