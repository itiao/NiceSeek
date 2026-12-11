package io.github.nodyssey.platform

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
import android.view.WindowManager.LayoutParams.SOFT_INPUT_MASK_ADJUST
import androidx.test.core.app.ApplicationProvider
import io.github.nodyssey.MainActivity
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class AndroidImeCompatibilityTest {
    @Test
    fun `main window resizes for the IME instead of panning the WebView`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val activity = context.packageManager.getActivityInfo(ComponentName(context, MainActivity::class.java), 0)

        assertEquals(SOFT_INPUT_ADJUST_RESIZE, activity.softInputMode and SOFT_INPUT_MASK_ADJUST)
    }
}
