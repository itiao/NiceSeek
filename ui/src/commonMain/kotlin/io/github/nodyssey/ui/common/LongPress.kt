package io.github.nodyssey.ui.common

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChangeIgnoreConsumed
import kotlinx.coroutines.withTimeout

/**
 * Fires once when a press is held without moving.
 *
 * Hand-rolled rather than `combinedClickable` because it sits *above* something that wants the
 * press for itself: a chip consumes the pointer down for its own ripple, and a card reads a long
 * press as its own gesture, so anything watching on the main pass either never sees a gesture start
 * or sees the one underneath it fire too. Reading the initial pass gets the press first, and
 * watching for slop means a scroll or a drag still cancels it.
 *
 * Once it fires, the rest of that gesture is its own: every change up to the lift is consumed, so
 * the chip under the finger does not read the lift as a tap as well, and the card underneath does
 * not open its own long press over the one that already happened. A long press that opens an editor
 * and then also taps the thing it was held on is two actions for one gesture.
 *
 * [enabled] is read per gesture rather than keyed on, so a caller can switch it off without the
 * node being replaced mid-press — the home board strip does exactly that the moment its editor
 * opens, with the finger that opened it still down.
 *
 * Three callers so far: the home board strip and 我的主题 in 主题, both a row of chips whose long
 * press opens an editor, and a post title, which a card would otherwise take as a preview.
 */
fun Modifier.longPressAction(
    enabled: () -> Boolean = { true },
    /**
     * Whether the rest of the gesture is consumed once it fires.
     *
     * On for a press that is the whole gesture. Off for one that only has to say something about a
     * gesture something else is already using: text selection takes the drag and the lift, and a
     * detector that swallowed them would leave a selection that cannot be extended.
     */
    consumeAfterFiring: Boolean = true,
    onLongPress: () -> Unit,
): Modifier =
    pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (!enabled()) return@awaitEachGesture
            val heldStill =
                try {
                    withTimeout(viewConfiguration.longPressTimeoutMillis) {
                        var travelled = Offset.Zero
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            travelled += change.positionChangeIgnoreConsumed()
                            if (travelled.getDistance() > viewConfiguration.touchSlop) break
                        }
                    }
                    // Lifted, or moved far enough to be a scroll: either way, not a long press.
                    false
                } catch (_: PointerEventTimeoutCancellationException) {
                    true
                }
            if (heldStill) {
                onLongPress()
                do {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (consumeAfterFiring) event.changes.forEach { it.consume() }
                } while (event.changes.any { it.pressed })
            }
        }
    }
