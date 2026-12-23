package io.github.nodyssey.platform

import org.junit.Assert.assertEquals
import org.junit.Test

class ImageUploadByteDiagnosticTest {
    @Test
    fun `reports exact size and full lowercase sha256 for supplied bytes`() {
        val diagnostic = imageUploadByteDiagnostic("hello".encodeToByteArray())

        assertEquals(5L, diagnostic.byteCount)
        assertEquals("2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824", diagnostic.sha256)
        assertEquals(64, diagnostic.sha256.length)
    }
}
