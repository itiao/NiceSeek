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
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import io.github.nodyssey.ui.resources.Res
import io.github.nodyssey.ui.resources.action_close
import io.github.nodyssey.ui.resources.post_copy_title_all
import io.github.nodyssey.ui.resources.post_select_title
import io.github.nodyssey.ui.resources.post_select_title_hint
import io.github.nodyssey.ui.resources.post_title_copied
import io.github.plaza.designsys.component.rememberClipboardCopy
import io.github.plaza.designsys.theme.Spacing
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import org.jetbrains.compose.resources.stringResource

/**
 * What a held press on a title took, so the card it sits in can stand down.
 *
 * A selection's long press does not consume the pointer — the thread's floors were built around the
 * same fact — so a card's tap and a card's long press both still fire on the release of a press that
 * was selecting a title. The title says what it took instead, and the card asks before it acts.
 *
 * [take] answers for the one release that follows, and the mark expires, so a press that ended
 * without a card action at all (a selection dragged past the tap slop) cannot swallow a tap a
 * second later.
 */
internal class TitlePressClaim {
    private var claimed: TimeMark? = null

    fun claim() {
        claimed = TimeSource.Monotonic.markNow()
    }

    /** True once, for the card action the release after the press may produce. */
    fun take(): Boolean {
        val mark = claimed ?: return false
        claimed = null
        return mark.elapsedNow() < CLAIM_WINDOW
    }

    private companion object {
        /** A release follows its press by milliseconds; a deliberate tap comes much later. */
        val CLAIM_WINDOW = 2.seconds
    }
}

@Composable
internal fun rememberTitlePressClaim(): TitlePressClaim = remember { TitlePressClaim() }

/**
 * A post title that a held press puts into the platform's own selection: the handles, the drag, and
 * the copy action in the system toolbar. No dialog — the words are selected where they are.
 *
 * The card around it has to stand down for that press, which is what [claim] is for: the title marks
 * the press as its own, and the card's own tap and long press ask before they act on the same
 * release. A tap on the title still belongs to the card, which is why nothing here consumes.
 *
 * [style], [color], [fontWeight], [maxLines] and [overflow] go straight to the `Text`, and [modifier]
 * goes to the selection container around it, so a list keeps its own type, its read mark and its
 * layout weight — the title is still drawn by whoever draws it.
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
    /** For a card whose tap or long press would otherwise act on the same release. */
    claim: TitlePressClaim? = null,
) {
    SelectionContainer(
        modifier = modifier.longPressAction(consumeAfterFiring = false) { claim?.claim() },
    ) {
        Text(
            text = title,
            style = style,
            color = color,
            fontWeight = fontWeight,
            maxLines = maxLines,
            overflow = overflow,
        )
    }
}

/**
 * The title in a selection container of its own, with 复制全部 for the whole line.
 *
 * Only the title takes part in native selection, so 全选 in the toolbar means the title rather than
 * whatever else the screen has to say. Reached from the thread's 选择并复制标题 row, which is the
 * way to a title that is no longer on screen.
 */
@Composable
internal fun PostTitleSelectionDialog(
    title: String,
    onDismiss: () -> Unit,
) {
    val copy = rememberClipboardCopy()
    val label = stringResource(Res.string.post_select_title)
    val copied = stringResource(Res.string.post_title_copied)
    val copyAndDismiss = {
        copy(label, title, copied)
        onDismiss()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(label) },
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
