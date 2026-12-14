package io.github.plaza.designsys.component

import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density

/** Fling behavior for a list meant to be read through rather than operated. */
@Composable
fun rememberReadingFlingBehavior(): FlingBehavior =
    LocalReadingFlingBehavior.current ?: ScrollableDefaults.flingBehavior()

/** Scale Compose's Android fling friction while preserving the default mouse-wheel path. */
@Composable
fun ProvideReadingFling(friction: Float, content: @Composable () -> Unit) {
    if (!platformDampsReadingFling) {
        content()
        return
    }
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density * friction, density.fontScale)) {
        val flingBehavior = if (friction == ReadingFlingFriction.STANDARD) null else ScrollableDefaults.flingBehavior()
        CompositionLocalProvider(
            LocalDensity provides density,
            LocalReadingFlingBehavior provides flingBehavior,
            content = content,
        )
    }
}

/** Multipliers of the platform friction: moderate yields about 65%, strong about 52% of travel. */
object ReadingFlingFriction {
    const val STANDARD = 1f
    const val MODERATE = 1.8f
    const val STRONG = 2.4f
}

private val LocalReadingFlingBehavior = staticCompositionLocalOf<FlingBehavior?> { null }

val readingFlingDampingConfigurable: Boolean
    get() = platformDampsReadingFling

internal expect val platformDampsReadingFling: Boolean
