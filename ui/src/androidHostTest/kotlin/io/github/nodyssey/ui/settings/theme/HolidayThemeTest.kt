package io.github.nodyssey.ui.settings.theme
import io.github.nodyssey.data.settings.UserSettings
import io.github.nodyssey.data.testSettingsRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
class HolidayThemeTest {
    @Test fun enabledHolidayActivatesOnlyInsideItsLocalDatePeriod() {
        val settings = UserSettings(holidayTheme = true)
        assertNull(settings.activeHoliday(LocalDate(2026, 12, 23)))
        assertEquals(Holiday.CHRISTMAS, settings.activeHoliday(LocalDate(2026, 12, 25)))
        assertNull(settings.copy(holidayTheme = false).activeHoliday(LocalDate(2026, 12, 25)))
    }

    @Test fun eInkAndOccurrenceSkipAlwaysBeatTheSeasonalOverride() {
        val settings = UserSettings(holidayTheme = true)
        val christmas = LocalDate(2026, 12, 25)
        assertNull(settings.copy(einkMode = true).activeHoliday(christmas))
        assertNull(settings.copy(skippedHolidays = setOf("2026:CHRISTMAS")).activeHoliday(christmas))
        assertEquals(Holiday.NEW_YEAR, settings.activeHoliday(LocalDate(2027, 1, 1)))
        assertEquals(Holiday.CHRISTMAS, settings.activeHoliday(LocalDate(2027, 12, 25)))
    }

    @Test fun occurrenceSkipPersistsLocallyAndDisablingFeatureClearsIt() = runTest {
        val repository = testSettingsRepository(backgroundScope)
        repository.setHolidayTheme(true)
        repository.setHolidaySkipped("2026:CHRISTMAS", true)
        assertTrue("2026:CHRISTMAS" in repository.settings.first().skippedHolidays)
        assertNull(repository.settings.first().activeHoliday(LocalDate(2026, 12, 25)))
        repository.setHolidaySkipped("2026:CHRISTMAS", false)
        assertEquals(Holiday.CHRISTMAS, repository.settings.first().activeHoliday(LocalDate(2026, 12, 25)))
        repository.setHolidayTheme(false)
        val disabled = repository.settings.first()
        assertFalse(disabled.holidayTheme)
        assertTrue(disabled.skippedHolidays.isEmpty())
    }
}
