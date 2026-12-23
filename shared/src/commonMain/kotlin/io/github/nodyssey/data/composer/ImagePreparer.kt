package io.github.nodyssey.data.composer

import io.github.nodyssey.data.imagehost.ImageHostUpload

/**
 * Turns whatever the photo picker handed back into bytes an image host will take.
 *
 * [source] is a string rather than a `Uri` because what the picker hands back is the platform's
 * business: the implementation that reads a `content://` URI lives in `platform/`, and everything
 * from here to the upload only needs bytes, a name and a type.
 */
interface ImagePreparer {
    suspend fun prepare(source: String, displayName: String): ImageHostUpload

    /**
     * The picked file's own bytes, untouched — 表情's 保留原图. On Android, [prepare] also preserves
     * source bytes for post and reply attachments. [originalUpload] derives a browser-friendly MIME
     * type and extension for common image signatures; when it cannot identify a format, the platform
     * implementation can still retain the bytes and use the provider MIME type instead.
     */
    suspend fun original(source: String, displayName: String): ImageHostUpload
}

/**
 * [bytes] read as whatever their magic number says, with [displayName] given the matching
 * extension — or null when they are none of GIF, PNG, JPEG and WebP, so the caller can retain the
 * bytes and use the source MIME type rather than guessing.
 *
 * This helper only identifies formats a browser commonly displays. It does not change [bytes]; the
 * platform preparer decides how to label an unrecognized file while preserving the original input.
 */
fun originalUpload(bytes: ByteArray, displayName: String): ImageHostUpload? {
    val (mime, extension) = sniffImageType(bytes) ?: return null
    return ImageHostUpload(bytes, displayName.withExtension(extension), mime)
}

private fun sniffImageType(bytes: ByteArray): Pair<String, String>? {
    fun at(index: Int) = bytes.getOrNull(index)?.toInt()?.and(0xFF) ?: -1
    return when {
        at(0) == 0x47 && at(1) == 0x49 && at(2) == 0x46 -> "image/gif" to "gif"

        at(0) == 0x89 && at(1) == 0x50 && at(2) == 0x4E && at(3) == 0x47 -> "image/png" to "png"

        at(0) == 0xFF && at(1) == 0xD8 -> "image/jpeg" to "jpg"

        at(0) == 0x52 && at(1) == 0x49 && at(2) == 0x46 && at(3) == 0x46 &&
            at(8) == 0x57 && at(9) == 0x45 && at(10) == 0x42 && at(11) == 0x50 -> "image/webp" to "webp"

        else -> null
    }
}

/** `IMG_0421.HEIC` → `IMG_0421.webp`; a name with no extension just gains one. */
fun String.withExtension(extension: String): String {
    val base = substringBeforeLast('.', missingDelimiterValue = this).ifBlank { "image" }
    return "$base.$extension"
}
