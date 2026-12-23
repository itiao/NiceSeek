package io.github.nodyssey.ui.composer

import android.content.ClipboardManager
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import io.github.nodyssey.data.composer.ImageAttachment
import io.github.nodyssey.data.composer.ImageUploadDiagnostic
import io.github.nodyssey.data.composer.UploadStatus
import io.github.plaza.designsys.theme.PlazaTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h800dp")
class UploadDiagnosticUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `diagnostic is readable and copied in full without triggering failed upload retry`() {
        val sha256 = "0123456789abcdef".repeat(4)
        var retryCount = 0
        composeRule.setContent {
            PlazaTheme {
                AttachmentTray(
                    attachments = listOf(
                        ImageAttachment(
                            id = "1",
                            source = "content://image",
                            name = "photo.webp",
                            status = UploadStatus.FAILED,
                            uploadDiagnostic = ImageUploadDiagnostic(9952270, sha256),
                        ),
                    ),
                    onRemove = {},
                    onRetry = { retryCount++ },
                )
            }
        }

        composeRule.onNodeWithContentDescription("查看上传字节诊断").performClick()
        composeRule.onNodeWithText("上传前字节诊断").assertExists()
        composeRule.onNodeWithText(sha256.chunked(16).joinToString("\n")).assertExists()
        composeRule.onNodeWithText("复制字节数与 SHA-256").performClick()

        composeRule.runOnIdle {
            val clipboard = ApplicationProvider.getApplicationContext<android.content.Context>()
                .getSystemService(ClipboardManager::class.java)
            assertEquals("9952270\n$sha256", clipboard.primaryClip?.getItemAt(0)?.text?.toString())
            assertEquals(0, retryCount)
        }
    }
}
