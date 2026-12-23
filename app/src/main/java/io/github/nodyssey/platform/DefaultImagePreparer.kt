package io.github.nodyssey.platform

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import androidx.core.net.toUri
import io.github.nodyssey.data.composer.ImagePreparer
import io.github.nodyssey.data.composer.originalUpload
import io.github.nodyssey.data.imagehost.ImageHostError
import io.github.nodyssey.data.imagehost.ImageHostException
import io.github.nodyssey.data.imagehost.ImageHostUpload
import io.github.plaza.core.AppDispatchers
import kotlinx.coroutines.withContext

/**
 * Reads selected files for post and reply uploads without decoding or re-encoding them.
 *
 * In particular, animated WebP files must retain their RIFF animation chunks and source bytes. Known
 * image signatures are used only to choose a matching MIME type and extension; unknown signatures
 * are still passed through using the provider's MIME type when available.
 */
class DefaultImagePreparer(
    context: Context,
    private val dispatchers: AppDispatchers,
) : ImagePreparer {
    private val resolver: ContentResolver = context.applicationContext.contentResolver

    override suspend fun prepare(source: String, displayName: String): ImageHostUpload =
        withContext(dispatchers.io) {
            val uri = runCatching { source.toUri() }.getOrNull()
                ?: throw ImageHostException(ImageHostError.Unparsable, detail = displayName)
            val mimeType = runCatching { resolver.getType(uri) }.getOrNull().orEmpty()
            val bytes = readAll(uri, displayName)
            originalUpload(bytes, displayName)
                ?: ImageHostUpload(bytes, displayName, mimeType.ifBlank { MIME_OCTET })
        }

    override suspend fun original(source: String, displayName: String): ImageHostUpload =
        withContext(dispatchers.io) {
            val uri = runCatching { source.toUri() }.getOrNull()
                ?: throw ImageHostException(ImageHostError.Unparsable, detail = displayName)
            originalUpload(readAll(uri, displayName), displayName)
        } ?: prepare(source, displayName)

    private fun readAll(uri: Uri, displayName: String): ByteArray =
        runCatching { resolver.openInputStream(uri)?.use { it.readBytes() } }
            .getOrNull()
            ?: throw ImageHostException(ImageHostError.Unparsable, detail = displayName)

    private companion object {
        const val MIME_OCTET = "application/octet-stream"
    }
}
