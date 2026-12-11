package io.github.nodyssey.data.probe

import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Shares only a manually verified panel origin with its own WebView cookie store. */
internal class ProbeChallengeCookieJar(
    private val delegate: CookieJar,
    private val isTrustedOrigin: (String) -> Boolean,
) : CookieJar {
    private val allowedOrigins = mutableSetOf<String>()

    fun allowOrigin(value: String) {
        val url = value.toHttpUrlOrNull() ?: return
        if (url.scheme != "https" || url.username.isNotEmpty() || url.password.isNotEmpty()) return
        val origin = url.originString()
        if (!isTrustedOrigin(origin)) return
        synchronized(allowedOrigins) { allowedOrigins += origin }
    }

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (isAllowed(url)) delegate.saveFromResponse(url, cookies)
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> =
        if (isAllowed(url)) delegate.loadForRequest(url) else emptyList()

    private fun isAllowed(url: HttpUrl): Boolean {
        if (url.scheme != "https") return false
        val origin = url.originString()
        if (!isTrustedOrigin(origin)) return false
        return synchronized(allowedOrigins) { origin in allowedOrigins }
    }

    private fun HttpUrl.originString(): String =
        newBuilder().encodedPath("/").query(null).fragment(null).build().toString().removeSuffix("/")
}
