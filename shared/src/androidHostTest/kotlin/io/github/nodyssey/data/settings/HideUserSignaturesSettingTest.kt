package io.github.nodyssey.data.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class HideUserSignaturesSettingTest {
    @Test
    fun `signature visibility defaults to shown and persists the reader choice`() = runTest {
        val directory = Files.createTempDirectory("signature-settings").toFile().apply { deleteOnExit() }
        val dataStore =
            PreferenceDataStoreFactory.create(scope = this) {
                File(directory, "settings.preferences_pb")
            }
        val repository = SettingsRepository(dataStore)

        assertFalse(repository.settings.first().hideUserSignatures)

        repository.setHideUserSignatures(true)
        assertTrue(SettingsRepository(dataStore).settings.first().hideUserSignatures)

        repository.setHideUserSignatures(false)
        assertFalse(SettingsRepository(dataStore).settings.first().hideUserSignatures)
    }
}
