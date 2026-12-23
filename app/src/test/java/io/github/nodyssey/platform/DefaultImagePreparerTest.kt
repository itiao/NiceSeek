package io.github.nodyssey.platform

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import io.github.plaza.core.AppDispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.io.ByteArrayInputStream

@RunWith(RobolectricTestRunner::class)
class DefaultImagePreparerTest {
    @Test
    fun `animated WebP payload is passed through without losing animation frames`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val uri = Uri.parse("content://upload.test/animated.webp")
        val sourceBytes =
            requireNotNull(javaClass.classLoader?.getResourceAsStream("animated-two-frame.webp"))
                .use { it.readBytes() }

        assertEquals(2, countOccurrences(sourceBytes, "ANMF".encodeToByteArray()))
        shadowOf(context.contentResolver).registerInputStream(uri, ByteArrayInputStream(sourceBytes))

        val prepared = DefaultImagePreparer(context, AppDispatchers()).prepare(uri.toString(), "animated.webp")

        assertArrayEquals(sourceBytes, prepared.bytes)
        assertEquals("image/webp", prepared.mimeType)
        assertEquals("animated.webp", prepared.fileName)
    }

    private fun countOccurrences(bytes: ByteArray, needle: ByteArray): Int =
        (0..bytes.size - needle.size).count { start ->
            needle.indices.all { offset -> bytes[start + offset] == needle[offset] }
        }
}
