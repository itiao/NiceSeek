package io.github.nodyssey.data.settings

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.nodyssey.data.testPreferenceStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class ScrollDampingSettingsTest {
    @Test
    fun `moderate is the default and selected levels persist while unknown values fall back`() = runTest {
        val store = testPreferenceStore(backgroundScope)
        val settings = SettingsRepository(store)
        assertEquals(ScrollDamping.MODERATE, settings.settings.first().scrollDamping)
        settings.setScrollDamping(ScrollDamping.STRONG)
        assertEquals(ScrollDamping.STRONG, SettingsRepository(store).settings.first().scrollDamping)
        store.edit { it[stringPreferencesKey("scroll_damping")] = "UNKNOWN" }
        assertEquals(ScrollDamping.MODERATE, settings.settings.first().scrollDamping)
    }
}
