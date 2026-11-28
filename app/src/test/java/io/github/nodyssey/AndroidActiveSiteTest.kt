package io.github.nodyssey

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.nodyssey.core.ActiveSite
import io.github.nodyssey.core.Site
import io.github.nodyssey.ui.settings.AndroidActiveSite
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class AndroidActiveSiteTest {
    @Test
    fun `an old saved site is overwritten before Android builds its graph`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val preferences = context.getSharedPreferences("active_site", Context.MODE_PRIVATE)
        val originalSite = ActiveSite.current
        try {
            preferences.edit().putString("site", "DEEPFLOOD").commit()

            AndroidActiveSite.install(context)

            assertEquals(Site.NODESEEK, ActiveSite.current)
            assertEquals(Site.NODESEEK.storedValue, preferences.getString("site", null))
        } finally {
            preferences.edit().clear().commit()
            ActiveSite.install(originalSite)
        }
    }
}
