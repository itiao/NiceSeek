package io.github.nodyssey.ui.login

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WebViewDiagnosticLogTest {
    @Test
    fun `trusted URL classification never emits URL or credentials`() {
        val secretUrl = "https://www.nodeseek.com/signIn?token=private#fragment"
        val summary = WebViewDiagnosticLog.safeSummary("load-error", secretUrl, -2)
        assertTrue("forum-origin" in summary)
        listOf("secret", "signIn", "token", "private", "fragment").forEach { assertFalse(it in summary) }
    }

    @Test
    fun `probe challenge navigation stays on panel origin or Cloudflare challenge host`() {
        val origin = requireNotNull(probeChallengeOrigin("https://probe.example:8443/api/servers"))
        org.junit.Assert.assertEquals("https://probe.example:8443", origin)
        assertTrue(isProbeChallengeNavigationAllowed(origin, "https://probe.example:8443/api/servers"))
        assertTrue(isProbeChallengeNavigationAllowed(origin, "https://challenges.cloudflare.com/turnstile/v0/b/abc"))
        assertFalse(isProbeChallengeNavigationAllowed(origin, "https://evil.example/"))
        assertFalse(isProbeChallengeNavigationAllowed(origin, "http://probe.example:8443/"))
        assertFalse(isProbeChallengeNavigationAllowed(origin, "https://user:pass@probe.example:8443/"))
    }

    @Test
    fun `probe challenge origin rejects insecure and forum origins`() {
        org.junit.Assert.assertNull(probeChallengeOrigin("http://probe.example/"))
        org.junit.Assert.assertNull(probeChallengeOrigin("https://user:pass@probe.example/"))
        org.junit.Assert.assertNull(probeChallengeOrigin("https://www.nodeseek.com/"))
    }

    @Test
    fun `untrusted URL is reduced to a fixed origin label`() {
        val url = "https://private.example/path?token=private"
        val summary = WebViewDiagnosticLog.safeSummary("http-error", url, 403)
        assertTrue("external-origin" in summary)
        assertFalse("private.example" in summary)
    }
}
