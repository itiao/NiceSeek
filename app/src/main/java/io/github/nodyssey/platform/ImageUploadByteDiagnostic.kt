package io.github.nodyssey.platform

import io.github.nodyssey.data.composer.ImageUploadDiagnostic
import java.security.MessageDigest

/** Fingerprints the exact prepared byte array Android hands to the image-host repository. */
internal fun imageUploadByteDiagnostic(bytes: ByteArray): ImageUploadDiagnostic {
    val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
    val hex = "0123456789abcdef"
    val encoded = CharArray(digest.size * 2)
    digest.forEachIndexed { index, byte ->
        val value = byte.toInt() and 0xff
        encoded[index * 2] = hex[value ushr 4]
        encoded[index * 2 + 1] = hex[value and 0x0f]
    }
    return ImageUploadDiagnostic(byteCount = bytes.size.toLong(), sha256 = String(encoded))
}
