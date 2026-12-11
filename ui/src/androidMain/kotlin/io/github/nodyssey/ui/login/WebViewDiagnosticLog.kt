package io.github.nodyssey.ui.login

import android.util.Log
import io.github.nodyssey.core.NodeSeekSite

/** WebView error breadcrumbs intentionally omit URL paths, query strings, and server text. */
internal object WebViewDiagnosticLog {
    fun safeSummary(event: String, url: String, code: Int): String {
        val safeEvent = event.takeIf { it in EVENTS } ?: "web-error"
        val origin = if (NodeSeekSite.isTrustedWebViewUrl(url)) "forum-origin" else "external-origin"
        return "$safeEvent code=$code origin=$origin"
    }

    fun record(event: String, url: String, code: Int) {
        Log.w(TAG, safeSummary(event, url, code))
    }

    private val EVENTS = setOf("load-error", "http-error", "tls-error")
    private const val TAG = "NiceSeekWebViewDiag"
}
