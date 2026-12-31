package io.github.nodyssey.ui.common

import android.os.Build
import android.view.View
import android.view.ViewTreeObserver
import android.view.Window
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider

@Composable
fun ProvideModalSheetWindowConfiguration(content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalConfigureModalSheetWindow provides { ConfigureModalSheetWindowAndroid() },
        content = content,
    )
}

@Composable
private fun ConfigureModalSheetWindowAndroid() {
    val view = LocalView.current
    DisposableEffect(view) {
        val window = view.findDialogWindow() ?: return@DisposableEffect onDispose {}
        val apply = Runnable { applyModalSheetImeConfig(window) }
        // Material's outer SideEffect can reset the dialog mode after the content composes and on
        // each parent recomposition. Reapply after the frame and just before draw.
        apply.run()
        view.post(apply)
        val decorView = window.decorView
        val preDrawListener =
            ViewTreeObserver.OnPreDrawListener {
                applyModalSheetImeConfig(window)
                true
            }
        decorView.viewTreeObserver.addOnPreDrawListener(preDrawListener)
        onDispose {
            view.removeCallbacks(apply)
            val observer = decorView.viewTreeObserver
            if (observer.isAlive) observer.removeOnPreDrawListener(preDrawListener)
        }
    }
}

private fun View.findDialogWindow(): Window? =
    generateSequence(parent) { it.parent }
        .filterIsInstance<DialogWindowProvider>()
        .firstOrNull()
        ?.window

private fun applyModalSheetImeConfig(window: Window) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && window.attributes.fitInsetsTypes != 0) {
        window.attributes = window.attributes.apply { fitInsetsTypes = 0 }
    }
    val currentMode = window.attributes.softInputMode
    val adjustMask = WindowManager.LayoutParams.SOFT_INPUT_MASK_ADJUST

    @Suppress("DEPRECATION")
    val desiredAdjust = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
    if ((currentMode and adjustMask) != desiredAdjust) {
        window.setSoftInputMode((currentMode and adjustMask.inv()) or desiredAdjust)
    }
}
