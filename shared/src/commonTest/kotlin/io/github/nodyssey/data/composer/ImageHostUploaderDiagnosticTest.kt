package io.github.nodyssey.data.composer

import io.github.nodyssey.data.imagehost.HostedImage
import io.github.nodyssey.data.imagehost.ImageHostConfig
import io.github.nodyssey.data.imagehost.ImageHostProvider
import io.github.nodyssey.data.imagehost.ImageHostRepository
import io.github.nodyssey.data.imagehost.ImageHostUpload
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

class ImageHostUploaderDiagnosticTest {
    @Test
    fun `fingerprints the exact prepared bytes before repository upload`() = kotlinx.coroutines.test.runTest {
        val payload = byteArrayOf(0x52, 0x49, 0x46, 0x46, 1)
        val prepared = ImageHostUpload(payload, "photo.webp", "image/webp")
        var diagnosticComputed = false
        var observed: ImageUploadDiagnostic? = null
        val repository = object : ImageHostRepository {
            override val current: Flow<ImageHostConfig> = emptyFlow()
            override val selected: Flow<ImageHostProvider> = emptyFlow()
            override fun config(provider: ImageHostProvider): Flow<ImageHostConfig> = emptyFlow()
            override suspend fun select(provider: ImageHostProvider) = Unit
            override suspend fun save(config: ImageHostConfig) = Unit
            override suspend fun disconnect(provider: ImageHostProvider) = Unit
            override suspend fun upload(upload: ImageHostUpload, onProgress: (Float) -> Unit): HostedImage {
                assertTrue(diagnosticComputed)
                assertSame(payload, upload.bytes)
                return HostedImage("1", "photo.webp", "https://example.test/image.webp")
            }
            override suspend fun images(expected: ImageHostConfig?): List<HostedImage> = emptyList()
            override suspend fun delete(expected: ImageHostConfig, image: HostedImage) = Unit
        }
        val preparer = object : ImagePreparer {
            override suspend fun prepare(source: String, displayName: String): ImageHostUpload = prepared
            override suspend fun original(source: String, displayName: String): ImageHostUpload = prepared
        }
        val uploader = ImageHostUploader(repository, preparer) { bytes ->
            assertSame(payload, bytes)
            diagnosticComputed = true
            ImageUploadDiagnostic(bytes.size.toLong(), "a".repeat(64))
        }

        val url = uploader.upload(
            attachment = ImageAttachment(id = "1", source = "content://image", name = "photo.webp"),
            onProgress = {},
            onPrepared = { observed = it },
        )

        assertEquals("https://example.test/image.webp", url)
        assertEquals(ImageUploadDiagnostic(payload.size.toLong(), "a".repeat(64)), observed)
    }
}
