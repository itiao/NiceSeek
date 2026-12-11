package io.github.nodyssey.data.probe

import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProbeChallengeCookieJarTest {
    @Test
    fun `trusted origin shares cookies after explicit opt in`() {
        val origin = "https://www.nodeseek.com"
        val cookie = sessionCookie("www.nodeseek.com")
        val delegate = RecordingCookieJar(listOf(cookie))
        val jar = ProbeChallengeCookieJar(delegate) { it == origin }

        jar.allowOrigin("$origin/probe/challenge")
        val url = "$origin/api/probe".toHttpUrl()
        jar.saveFromResponse(url, listOf(cookie))

        assertEquals(listOf(cookie), delegate.saved.single().second)
        assertEquals(listOf(cookie), jar.loadForRequest(url))
    }

    @Test
    fun `untrusted origin cannot opt in or read delegated cookies`() {
        val origin = "https://attacker.example"
        val delegate = RecordingCookieJar(listOf(sessionCookie("attacker.example")))
        val jar = ProbeChallengeCookieJar(delegate) { it == "https://www.nodeseek.com" }

        jar.allowOrigin("$origin/challenge")
        val url = "$origin/api/probe".toHttpUrl()
        jar.saveFromResponse(url, delegate.cookies)

        assertTrue(delegate.saved.isEmpty())
        assertTrue(jar.loadForRequest(url).isEmpty())
        assertEquals(0, delegate.loadCalls)
    }

    private fun sessionCookie(host: String): Cookie = Cookie.Builder()
        .name("session")
        .value("challenge")
        .hostOnlyDomain(host)
        .path("/")
        .secure()
        .build()

    private class RecordingCookieJar(val cookies: List<Cookie>) : CookieJar {
        val saved = mutableListOf<Pair<HttpUrl, List<Cookie>>>()
        var loadCalls = 0

        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            saved += url to cookies
        }

        override fun loadForRequest(url: HttpUrl): List<Cookie> {
            loadCalls++
            return cookies
        }
    }
}
