package io.github.nodyssey.ui.settings

import android.annotation.SuppressLint
import android.content.Context
import androidx.compose.runtime.Composable
import io.github.nodyssey.core.ActiveSite
import io.github.nodyssey.core.Site

@Composable
actual fun rememberSiteSwitch(): (Site) -> Unit = { }

/** Android no longer exposes site switching. */
actual val siteSwitchRestartsApp: Boolean = false

/**
 * 站点, as this platform stores and applies it — the same shape, and for the same reason, as
 * [AndroidAppLanguage].
 *
 * The existing preference file is read only to overwrite a previous site choice during upgrade.
 * The app always installs NodeSeek before creating its graph and leaves all old site data on disk.
 */
object AndroidActiveSite {
    private const val PREFERENCES = "active_site"
    private const val KEY_SITE = "site"

    /** Called from attachBaseContext, before the graph decides which site-specific files to open. */
    @SuppressLint("UseKtx")
    fun install(context: Context) {
        ActiveSite.install(Site.NODESEEK)
        val preferences = preferences(context)
        if (preferences.getString(KEY_SITE, null) != Site.NODESEEK.storedValue) {
            // Preserve the legacy preference file name so an old non-NodeSeek choice cannot reappear.
            preferences.edit().putString(KEY_SITE, Site.NODESEEK.storedValue).commit()
        }
    }

    private fun preferences(context: Context) =
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
}
