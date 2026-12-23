package io.github.nodyssey.data.composer

import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class ImageUploadQueueDiagnosticTest {
    @Test
    fun `keeps pre-request diagnostic on its attachment after upload completes`() = runTest {
        val diagnostic = ImageUploadDiagnostic(5L, "b".repeat(64))
        val uploader = object : ImageUploader {
            override suspend fun upload(attachment: ImageAttachment, onProgress: (Float) -> Unit): String =
                error("the queue must request the diagnostic-capable overload")

            override suspend fun upload(
                attachment: ImageAttachment,
                onProgress: (Float) -> Unit,
                onPrepared: (ImageUploadDiagnostic) -> Unit,
            ): String {
                onPrepared(diagnostic)
                return "https://example.test/image.webp"
            }
        }
        val queue = ImageUploadQueue(this, uploader, newId = { "attachment-1" })

        queue.enqueue(listOf(PickedImage("content://image", "photo.webp")))
        advanceUntilIdle()

        val attachment = queue.attachments.value.single()
        assertEquals(UploadStatus.UPLOADED, attachment.status)
        assertEquals(diagnostic, attachment.uploadDiagnostic)
    }
}
