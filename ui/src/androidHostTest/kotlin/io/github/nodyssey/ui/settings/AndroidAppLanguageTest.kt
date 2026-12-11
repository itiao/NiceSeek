package io.github.nodyssey.ui.settings

import io.github.nodyssey.data.settings.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AndroidAppLanguageTest {
    @Test
    fun `system selection does not rewrite a Traditional device locale`() {
        assertNull(AndroidAppLanguage.desiredTag(AppLanguage.SYSTEM))
    }

    @Test
    fun `explicit locale selection still installs its own tag`() {
        assertEquals(
            AppLanguage.SIMPLIFIED_CHINESE.tag,
            AndroidAppLanguage.desiredTag(AppLanguage.SIMPLIFIED_CHINESE),
        )
    }
}
