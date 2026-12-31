package io.github.nodyssey.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Optional hook for configuring the Material modal-sheet window.
 * Android supplies it at the app root; other targets keep the common no-op default.
 */
internal val LocalConfigureModalSheetWindow =
    staticCompositionLocalOf<(@Composable () -> Unit)?> { null }
