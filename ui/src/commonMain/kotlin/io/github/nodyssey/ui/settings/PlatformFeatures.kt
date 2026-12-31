package io.github.nodyssey.ui.settings

import androidx.compose.runtime.Composable

/** Full polling also checks mail, keyword rules and tracked threads at a user-selected interval. */
enum class NotificationPolling { NONE, FORUM_ONLY, FULL }

/**
 * Whether this shell schedules the forum, mail, keyword and tracked-thread poller.
 *
 * Kept as the platform actual so the iOS target needs no change; the polling mode is derived below.
 */
internal expect val platformHasBackgroundNotificationPolling: Boolean

internal val platformNotificationPolling: NotificationPolling
    get() = if (platformHasBackgroundNotificationPolling) NotificationPolling.FULL else NotificationPolling.NONE

/** Whether this shell can compare the installed version with published packages. */
internal expect val platformHasUpdateChecks: Boolean

/** Whether this shell downloads and installs updates inside the app. */
internal expect val platformHasInAppUpdates: Boolean

/** Whether Compose runs the back stack here, so 预测式返回动画 has an animation to turn off. */
internal expect val platformHasPredictiveBack: Boolean

/**
 * Whether this device is a tablet/iPad where wide-screen split-view vs full-page layout can be
 * chosen in 设置. Phones never enter two-pane navigation and hide this control.
 */
@Composable
internal expect fun rememberPadLayoutOptionAvailable(): Boolean

/**
 * Whether the in-app web view passes the site's own security check.
 *
 * Android's WebView is a real Chromium and passes; iOS's WKWebView is the one the check page names
 * — 「不支持iOS的应用内嵌浏览器」 — which decides which sentence [SiteError.SecurityCheck]'s state
 * shows. The desktop answers as Android does: there is no embedded browser there at all, so the
 * copy that offers the page in a browser is the honest one.
 */
internal expect val embeddedWebViewPassesSiteSecurityCheck: Boolean
