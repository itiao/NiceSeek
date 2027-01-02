package io.github.nodyssey.ui.postlist

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.nodyssey.data.FeedPost
import io.github.nodyssey.model.PostContent
import io.github.nodyssey.ui.common.BoardTag
import io.github.nodyssey.ui.common.PostBadges
import io.github.nodyssey.ui.common.PostTitleText
import io.github.nodyssey.ui.common.UserNoteTag
import io.github.nodyssey.ui.common.postCardTitleStyle
import io.github.nodyssey.ui.resources.Res
import io.github.nodyssey.ui.resources.post_preview_body_empty
import io.github.nodyssey.ui.resources.post_preview_load_failed
import io.github.nodyssey.ui.resources.post_preview_loading
import io.github.nodyssey.ui.resources.post_preview_title
import io.github.nodyssey.ui.resources.post_preview_view_details
import io.github.nodyssey.ui.richtext.PostRichContent
import io.github.plaza.designsys.component.LayerCardShape
import io.github.plaza.designsys.component.PlazaBackHandler
import io.github.plaza.designsys.component.PlazaSpinner
import io.github.plaza.designsys.component.UserAvatar
import io.github.plaza.designsys.theme.LocalPlazaLayers
import io.github.plaza.designsys.theme.Spacing
import io.github.plaza.designsys.theme.cardBorderStroke
import io.github.plaza.designsys.theme.cardShadow
import org.jetbrains.compose.resources.stringResource

/** The preview body keeps the feed's typeface and matches the post title's configured font size. */
@Composable
internal fun postPreviewBodyTextStyle(titleStyle: TextStyle = postCardTitleStyle()): TextStyle =
    MaterialTheme.typography.bodyLarge.copy(
        fontSize = titleStyle.fontSize,
        lineHeight = 24.sp,
        letterSpacing = 0.2.sp,
    )

@Composable
internal fun PostPreviewOverlay(
    post: FeedPost,
    body: PostContent?,
    loading: Boolean,
    loadFailed: Boolean,
    onDismiss: () -> Unit,
    onOpenPost: () -> Unit,
    onOpenContentUrl: (String) -> Unit = {},
    onOpenImage: (String) -> Unit = {},
) {
    val summary = post.summary
    val layers = LocalPlazaLayers.current
    val previewTitle = stringResource(Res.string.post_preview_title)
    val visible = remember { MutableTransitionState(false) }
    var closeAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    LaunchedEffect(visible) { visible.targetState = true }

    fun closeAfterTransition(action: () -> Unit) {
        if (visible.targetState) {
            closeAction = action
            visible.targetState = false
        }
    }

    LaunchedEffect(visible.currentState, visible.targetState, visible.isIdle) {
        if (visible.isIdle && !visible.currentState && !visible.targetState) {
            closeAction?.let { action ->
                closeAction = null
                action()
            }
        }
    }
    PlazaBackHandler(onBack = { closeAfterTransition(onDismiss) })

    Dialog(
        onDismissRequest = { closeAfterTransition(onDismiss) },
        properties = PREVIEW_DIALOG_PROPERTIES,
    ) {
        val previewTitleStyle = postCardTitleStyle()
        val previewBodyStyle = postPreviewBodyTextStyle(previewTitleStyle)
        val previewSideInset = with(LocalDensity.current) { previewTitleStyle.fontSize.toDp() }
        AnimatedVisibility(
            visibleState = visible,
            enter = fadeIn(tween(PREVIEW_TRANSITION_DURATION_MS, easing = PREVIEW_EASE_OUT_CUBIC)),
            exit = fadeOut(tween(PREVIEW_TRANSITION_DURATION_MS, easing = PREVIEW_EASE_OUT_CUBIC)),
            label = "post-preview-scrim",
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { closeAfterTransition(onDismiss) },
                    ),
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(vertical = Spacing.sm),
                ) {
                    val cardMaxHeight = maxHeight * PREVIEW_MAX_HEIGHT_FRACTION
                    AnimatedVisibility(
                        visibleState = visible,
                        modifier = Modifier.align(Alignment.Center).fillMaxWidth(),
                        enter =
                        fadeIn(tween(PREVIEW_TRANSITION_DURATION_MS, easing = PREVIEW_EASE_OUT_CUBIC)) +
                            scaleIn(
                                animationSpec = tween(PREVIEW_TRANSITION_DURATION_MS, easing = PREVIEW_EASE_OUT_CUBIC),
                                initialScale = PREVIEW_INITIAL_SCALE,
                                transformOrigin = TransformOrigin(0.5f, 0.5f),
                            ),
                        exit =
                        fadeOut(tween(PREVIEW_TRANSITION_DURATION_MS, easing = PREVIEW_EASE_OUT_CUBIC)) +
                            scaleOut(
                                animationSpec = tween(PREVIEW_TRANSITION_DURATION_MS, easing = PREVIEW_EASE_OUT_CUBIC),
                                targetScale = PREVIEW_INITIAL_SCALE,
                                transformOrigin = TransformOrigin(0.5f, 0.5f),
                            ),
                        label = "post-preview-card",
                    ) {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = previewSideInset),
                            contentAlignment = Alignment.Center,
                        ) {
                            Surface(
                                modifier = Modifier
                                    .widthIn(max = PREVIEW_MAX_WIDTH)
                                    .fillMaxWidth()
                                    .heightIn(max = cardMaxHeight)
                                    .cardShadow(LayerCardShape, layers.shadows)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = {},
                                    )
                                    .testTag(PREVIEW_CARD_TEST_TAG)
                                    .semantics {
                                        isTraversalGroup = true
                                        paneTitle = previewTitle
                                    },
                                shape = LayerCardShape,
                                color = layers.card,
                                border = layers.cardBorderStroke,
                                tonalElevation = 0.dp,
                            ) {
                                Column {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = PREVIEW_CONTENT_INSET, vertical = Spacing.md),
                                        verticalArrangement = Arrangement.spacedBy(PREVIEW_LINE_GAP),
                                    ) {
                                        PostTitleText(
                                            title = summary.title,
                                            style = previewTitleStyle,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(PREVIEW_META_GAP),
                                        ) {
                                            UserAvatar(
                                                url = summary.avatarUrl,
                                                name = summary.authorName,
                                                size = PREVIEW_AVATAR_SIZE,
                                            )
                                            Row(
                                                modifier = Modifier.weight(1f),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(PREVIEW_META_GAP),
                                            ) {
                                                Text(
                                                    text = summary.authorName,
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false),
                                                )
                                                UserNoteTag(summary.authorUid, Modifier.weight(1f, fill = false))
                                                BoardTag(title = summary.categoryTitle, slug = summary.categorySlug)
                                            }
                                            PostBadges(summary)
                                        }
                                    }
                                    Column(
                                        modifier = Modifier
                                            .weight(1f, fill = false)
                                            .heightIn(max = PREVIEW_BODY_MAX_HEIGHT)
                                            .verticalScroll(rememberScrollState())
                                            .padding(horizontal = PREVIEW_CONTENT_INSET, vertical = Spacing.md),
                                    ) {
                                        when {
                                            body != null && body.nodes.isNotEmpty() ->
                                                PostRichContent(
                                                    nodes = body.nodes,
                                                    onLinkClick = { url ->
                                                        closeAfterTransition {
                                                            onDismiss()
                                                            onOpenContentUrl(url)
                                                        }
                                                    },
                                                    onImageClick = { url ->
                                                        closeAfterTransition {
                                                            onDismiss()
                                                            onOpenImage(url)
                                                        }
                                                    },
                                                    textStyle = previewBodyStyle,
                                                    selectable = false,
                                                )

                                            body != null ->
                                                Text(
                                                    text = stringResource(Res.string.post_preview_body_empty),
                                                    style = previewBodyStyle,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )

                                            loading ->
                                                Row(
                                                    modifier = Modifier.padding(vertical = Spacing.lg),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(PREVIEW_META_GAP),
                                                ) {
                                                    PlazaSpinner(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                                                    Text(
                                                        text = stringResource(Res.string.post_preview_loading),
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                }

                                            loadFailed ->
                                                Text(
                                                    text = stringResource(Res.string.post_preview_load_failed),
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )

                                            else ->
                                                Text(
                                                    text = stringResource(Res.string.post_preview_body_empty),
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                        }
                                    }
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = PREVIEW_CONTENT_INSET, vertical = 2.dp),
                                        horizontalArrangement = Arrangement.End,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        PreviewDetailsButton(
                                            label = stringResource(Res.string.post_preview_view_details),
                                            onClick = { closeAfterTransition(onOpenPost) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PreviewDetailsButton(label: String, onClick: () -> Unit) {
    val height = ButtonDefaults.ExtraSmallContainerHeight
    FilledTonalButton(
        onClick = onClick,
        shapes = ButtonDefaults.shapesFor(height),
        colors =
        ButtonDefaults.filledTonalButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
        contentPadding = ButtonDefaults.contentPaddingFor(height),
        modifier = Modifier.heightIn(min = height),
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

private val PREVIEW_DIALOG_PROPERTIES = DialogProperties(
    dismissOnBackPress = false,
    dismissOnClickOutside = false,
    usePlatformDefaultWidth = false,
)

private val PREVIEW_EASE_OUT_CUBIC = CubicBezierEasing(0.215f, 0.61f, 0.355f, 1f)
private val PREVIEW_AVATAR_SIZE = 20.dp
private val PREVIEW_CONTENT_INSET = 14.dp
private val PREVIEW_META_GAP = 6.dp
private val PREVIEW_LINE_GAP = 6.dp
private val PREVIEW_BODY_MAX_HEIGHT = 440.dp
private val PREVIEW_MAX_WIDTH = 560.dp
private const val PREVIEW_CARD_TEST_TAG = "post-preview-card"
private const val PREVIEW_TRANSITION_DURATION_MS = 200
private const val PREVIEW_INITIAL_SCALE = 0.96f
private const val PREVIEW_MAX_HEIGHT_FRACTION = 0.82f
