package io.github.nodyssey.platform

import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.ServerSocket
import java.nio.charset.StandardCharsets.ISO_8859_1
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit.SECONDS

class AndroidBrotliTest {
    @Test
    fun `client negotiates and transparently decodes Brotli responses`() {
        val body = "Brotli response decoded successfully"
        val compressed =
            byteArrayOf(
                0x1b, 0x23, 0x00, 0xf8.toByte(), 0x1d, 0x09, 0x76, 0xec.toByte(), 0xc8.toByte(), 0x3a, 0x87.toByte(),
                0x8c.toByte(), 0xca.toByte(), 0x29, 0x85.toByte(), 0xca.toByte(), 0xe4.toByte(), 0x92.toByte(), 0x6c,
                0x8c.toByte(), 0xae.toByte(), 0x41, 0xd2.toByte(), 0xd8.toByte(), 0xde.toByte(), 0x24, 0x08, 0xb6.toByte(),
                0x44, 0x53, 0xeb.toByte(), 0x1c, 0x14, 0x7f, 0x02, 0x50, 0x1f, 0x31, 0x00,
            )
        ServerSocket(0).use { server ->
            val requestHeaders = CompletableFuture<String>()
            val executor = Executors.newSingleThreadExecutor()
            try {
                executor.submit {
                    server.accept().use { socket ->
                        socket.soTimeout = 5_000
                        val input = socket.getInputStream().bufferedReader(ISO_8859_1)
                        val headers = buildString {
                            while (true) {
                                val line = input.readLine() ?: break
                                if (line.isEmpty()) break
                                appendLine(line)
                            }
                        }
                        requestHeaders.complete(headers)
                        val output = socket.getOutputStream()
                        output.write(
                            "HTTP/1.1 200 OK\r\nContent-Encoding: br\r\nContent-Length: ${compressed.size}\r\nConnection: close\r\n\r\n"
                                .toByteArray(ISO_8859_1),
                        )
                        output.write(compressed)
                        output.flush()
                    }
                }

                val client = OkHttpClient.Builder().addAndroidBrotliSupport().build()
                val request = Request.Builder().url("http://127.0.0.1:${server.localPort}/brotli").build()
                client.newCall(request).execute().use { response ->
                    assertEquals(body, response.body.string())
                }
                assertTrue(requestHeaders.get(5, SECONDS).contains("accept-encoding: br", ignoreCase = true))
            } finally {
                server.close()
                executor.shutdownNow()
            }
        }
    }
}
