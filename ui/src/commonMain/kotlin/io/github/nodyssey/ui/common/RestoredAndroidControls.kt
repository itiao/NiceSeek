package io.github.nodyssey.ui.common

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * A platform-neutral switch for the UI controls retained by the Android shell.
 *
 * The shared UI never detects Android; the Android root opts in, while other shells keep the default.
 */
val LocalRestoredAndroidControls = staticCompositionLocalOf { false }

/** True only where the restored five-action bottom bar is actually drawn. */
val LocalFiveItemBottomNavigation = staticCompositionLocalOf { false }
