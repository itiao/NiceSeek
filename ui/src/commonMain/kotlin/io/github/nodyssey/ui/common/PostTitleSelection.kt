package io.github.nodyssey.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import io.github.nodyssey.ui.resources.Res
import io.github.nodyssey.ui.resources.action_close
import io.github.nodyssey.ui.resources.post_copy_title
import io.github.nodyssey.ui.resources.post_copy_title_all
import io.github.nodyssey.ui.resources.post_select_title
import io.github.nodyssey.ui.resources.post_select_title_hint
import io.github.nodyssey.ui.resources.post_title_copied
import io.github.plaza.designsys.component.rememberClipboardCopy
import io.github.plaza.designsys.theme.Spacing
import org.jetbrains.compose.resources.stringResource

/**
 * What a held press on a title took, so the card it sits in can stand down.
 *
 * A card's long press and a title's are two detectors on one press, and both fire at the same
 * timeout. Consumption cannot stop the card's: it acts on the timer, not on the release, so by the
 * time the title has consumed anything the card has already decided. The title therefore says what
 * it took, and the card asks before opening its own preview. Released when the dialog closes, which
 * is the earliest moment the claim can no longer matter: the dialog is modal, so nothing else can be
 * pressed while it is up.
 */
internal class TitlePressClaim {
    var claimed by mutableStateOf(false)
        private set

    fun claim() {
        claimed = true
    }

    fun release() {
        claimed = false
    }
}

@Composable
internal fun rememberTitlePressClaim(): TitlePressClaim = remember { TitlePressClaim() }

/**
 * A post title that a held press puts into a selection.
 *
 * The gesture belongs to the title rather than to the card it sits in, because the card already has
 * a long press of its own — the feed's preview, the space's card — and a reader who wants the words
 * is asking for something else than a reader who wants a peek at the thread. Holding the title
 * therefore opens [PostTitleSelectionDialog] and consumes the rest of the press, so the card's own
 * long press does not fire over it. A tap is left alone: that is why the press is watched rather
 * than claimed through `combinedClickable`.
 *
 * [style], [color], [fontWeight], [maxLines] and [overflow] go straight to the `Text`, so a list
 * keeps its own type and its read mark — the title is still drawn by whoever draws it, and only the
 * gesture is added here.
 */
@Composable
internal fun PostTitleText(
    title: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontWeight: FontWeight? = null,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    /** For a card that has a long press of its own; see [TitlePressClaim]. */
    claim: TitlePressClaim? = null,
) {
    var selecting by remember(title) { mutableStateOf(false) }
    val label = stringResource(Res.string.post_copy_title)
    val haptics = LocalHapticFeedback.current
    // The press below is installed once and keeps the lambda it was given, so it is handed the
    // state this composition holds rather than the one the row was first drawn with.
    val openSelection =
        rememberUpdatedState {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            claim?.claim()
            selecting = true
        }
    Text(
        text = title,
        style = style,
        color = color,
        fontWeight = fontWeight,
        maxLines = maxLines,
        overflow = overflow,
        modifier =
        modifier
            .semantics {
                onLongClick(label) {
                    openSelection.value()
                    true
                }
            }
            .longPressAction { openSelection.value() },
    )
    if (selecting) {
        PostTitleSelectionDialog(
            title = title,
            onDismiss = {
                selecting = false
                claim?.release()
            },
        )
    }
}

/**
 * The title in a selection container of its own, with 复制全部 for the whole line.
 *
 * Only the title takes part in native selection, so 全选 in the toolbar means the title rather than
 * whatever else the screen has to say. The copy and its confirmation live here rather than at each
 * caller: every way in — a title in a list, the thread's 选择并复制标题 row — copies the same thing
 * and should say the same sentence about it.
 */
@Composable
internal fun PostTitleSelectionDialog(
    title: String,
    onDismiss: () -> Unit,
) {
    val copy = rememberClipboardCopy()
    val label = stringResource(Res.string.post_copy_title)
    val copied = stringResource(Res.string.post_title_copied)
    val copyAndDismiss = {
        copy(label, title, copied)
        onDismiss()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.post_select_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                Text(
                    text = stringResource(Res.string.post_select_title_hint),
                    style = MaterialTheme.typography.bodySmall,
                )
                // Only the title participates in native selection and Select all.
                SelectionContainer {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.fillMaxWidth().padding(Spacing.md),
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = copyAndDismiss) { Text(stringResource(Res.string.post_copy_title_all)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_close)) }
        },
    )
}
