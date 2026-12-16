package io.github.nodyssey.ui.postlist

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kyant.backdrop.Backdrop
import io.github.nodyssey.data.FeedPost
import io.github.nodyssey.model.PostContent
import io.github.nodyssey.ui.resources.Res
import io.github.nodyssey.ui.resources.post_body_empty
import io.github.nodyssey.ui.resources.post_preview_author_board
import io.github.nodyssey.ui.resources.post_preview_body_empty
import io.github.nodyssey.ui.resources.post_preview_load_failed
import io.github.nodyssey.ui.resources.post_preview_loading
import io.github.nodyssey.ui.resources.post_preview_title
import io.github.nodyssey.ui.resources.post_preview_view_details
import io.github.nodyssey.ui.richtext.PostRichContent
import io.github.plaza.designsys.component.UserAvatar
import io.github.plaza.designsys.theme.GlassSurfaceStyle
import io.github.plaza.designsys.theme.LocalPlazaDarkTheme
import io.github.plaza.designsys.theme.LocalPlazaLayers
import io.github.plaza.designsys.theme.glassChromeSurface
import io.github.plaza.designsys.theme.glassNavigationContainerColor
import org.jetbrains.compose.resources.stringResource

/** Reuses the existing navigation capture when available; the dialog does not add a permanent source. */
internal val LocalPostPreviewBackdrop = staticCompositionLocalOf<Backdrop?> { null }

internal val postPreviewDialogProperties = DialogProperties(
    dismissOnBackPress = true,
    dismissOnClickOutside = true,
    usePlatformDefaultWidth = false,
)

@Composable
internal fun PostPreviewDialog(
    post: FeedPost,
    body: PostContent?,
    loading: Boolean,
    loadFailed: Boolean,
    onDismiss: () -> Unit,
    onOpenPost: () -> Unit,
) {
    val summary = post.summary
    val layers = LocalPlazaLayers.current
    val darkTheme = LocalPlazaDarkTheme.current
    val shape = RoundedCornerShape(26.dp)
    Dialog(
        onDismissRequest = onDismiss,
        properties = postPreviewDialogProperties,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 560.dp)
                .heightIn(max = 680.dp)
                .glassChromeSurface(
                    layers = layers,
                    darkTheme = darkTheme,
                    shape = shape,
                    backdrop = LocalPostPreviewBackdrop.current,
                    surfaceTint = layers.glassNavigationContainerColor(darkTheme),
                    style = GlassSurfaceStyle.Control,
                ),
            shape = shape,
            color = Color.Transparent,
            tonalElevation = 0.dp,
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    UserAvatar(
                        url = summary.avatarUrl,
                        name = summary.authorName,
                        size = 40.dp,
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = stringResource(Res.string.post_preview_title),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = summary.title,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = stringResource(
                                Res.string.post_preview_author_board,
                                summary.authorName,
                                summary.categoryTitle.orEmpty(),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .heightIn(max = 440.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                ) {
                    when {
                        body != null && body.nodes.isNotEmpty() ->
                            PostRichContent(
                                nodes = body.nodes,
                                onLinkClick = { onOpenPost() },
                                onImageClick = { onOpenPost() },
                                // PostBody is a fixed base style; bodyLarge carries the in-app reading-size scale.
                                textStyle = MaterialTheme.typography.bodyLarge,
                                selectable = false,
                            )

                        body != null ->
                            Text(
                                text = stringResource(Res.string.post_body_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )

                        loading ->
                            Row(
                                modifier = Modifier.padding(vertical = 24.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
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
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onOpenPost) {
                        Text(stringResource(Res.string.post_preview_view_details))
                    }
                }
            }
        }
    }
}
