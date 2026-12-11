package io.github.nodyssey.ui.settings

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import android.content.res.Resources
import android.os.LocaleList
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.edit
import io.github.nodyssey.data.settings.AppLanguage

@Composable
actual fun ApplyAppLanguage(language: AppLanguage?) {
    val context = LocalContext.current
    // Null means the store has not answered yet, and there is nothing to apply — see the note on
    // the expect. Acting on it would read as 跟随系统 and undo whatever the reader had chosen.
    if (language == null) return
    LaunchedEffect(context, language) { AndroidAppLanguage.applyLanguage(context, language) }
}

/**
 * 语言, as this platform stores and applies it.
 *
 * Public because `:app` has to reach it: [wrap] belongs in `attachBaseContext`, which is a shell's
 * business and runs long before any composition exists. The rest of this object is the settings
 * screen's half and stays internal.
 *
 * **Why this is hand-rolled.** The platform's own answer is per-app language —
 * `LocaleManager.setApplicationLocales`, which persists the choice in the system, shows it under
 * *Settings › Apps › Language*, and applies it before the process starts. Two things rule it out
 * here. It arrived in API 33 and this app's `minSdk` is 26, and the androidx backport that covers
 * the gap — `AppCompatDelegate.setApplicationLocales` — only applies below 33 through
 * `AppCompatActivity`, which this app does not have and cannot cheaply acquire: it is a
 * `ComponentActivity` under a Material 3 theme, and `AppCompatActivity` requires a `Theme.AppCompat`
 * to inflate at all. This build ships only the unqualified Simplified Chinese resources, so
 * [AppLanguage.SYSTEM] deliberately keeps the device locale unchanged; resource lookup falls back to
 * that default bundle while WebView, number formatting, and `Accept-Language` retain the device's
 * actual locale.
 *
 * `LocaleManager` can be reconsidered after the minSdk reaches 33 and the AppCompat constraint no
 * longer applies. It would buy nothing on screen even then: the platform applies a per-app language
 * by handing the activity a configuration change, and Compose Resources reads neither the
 * configuration nor the `Context` — see `ProvideAppLanguage`.
 */
object AndroidAppLanguage {
    /**
     * The chosen [AppLanguage], by name, mirrored out of DataStore so that [wrap] can read it.
     *
     * `attachBaseContext` runs before anything asynchronous can have finished, and the settings
     * store is a suspending `Flow` — so the one value the platform needs before the first frame is
     * kept where a synchronous read can get at it. DataStore stays the source of truth; this is a
     * cache of one field, written only after that field has changed.
     *
     * The *choice* rather than a derived device locale. [AppLanguage.SYSTEM] must follow the current
     * system configuration, including for a process started only by WorkManager; retaining a locale
     * derived at an earlier launch would make background resources stale after the device language
     * changes. [wrap] therefore installs only explicit app-language overrides.
     */
    private const val PREFERENCES = "app_language"
    private const val KEY_LANGUAGE = "language"

    /**
     * Applies [language], and does nothing when it is already in force.
     *
     * Nothing is what the common case is: this runs on every composition of the root, and only a
     * launch whose stored answer disagrees with the one being applied has any work to do.
     */
    internal fun applyLanguage(context: Context, language: AppLanguage) {
        val preferences = preferences(context)
        if (storedLanguage(preferences) == language) return
        preferences.edit { putString(KEY_LANGUAGE, language.name) }
        setProcessLocales(desiredTag(language))
    }

    /**
     * The base context a shell should hand to `super.attachBaseContext`, carrying the stored locale.
     *
     * Two things happen here and neither of them is the screen — that is `ProvideAppLanguage`, out
     * of composition state. Setting the process default is what a WebView, `Accept-Language` and
     * the number formats read. The returned configuration context is what `:app`'s own
     * `res/values-…` are read through — the notification channel names and bodies, which is all
     * that is left there, and which a process woken by WorkManager alone still has to get right.
     *
     * Only an explicit app-language choice produces a tag here. [AppLanguage.SYSTEM] returns no
     * override and leaves the platform configuration intact, so a worker started after a device
     * language change reads the current system locale.
     */
    fun wrap(base: Context): Context {
        val tag = desiredTag(storedLanguage(preferences(base))) ?: return base
        val locales = LocaleList.forLanguageTags(tag)
        LocaleList.setDefault(locales)
        val configuration = Configuration(base.resources.configuration)
        configuration.setLocales(locales)
        return base.createConfigurationContext(configuration)
    }

    /**
     * An explicit app-language override, or null to follow the device.
     *
     * [AppLanguage.SYSTEM] always leaves the system locale intact. This app ships only its
     * unqualified Simplified Chinese resource bundle, which is the fallback for Traditional system
     * locales too; rewriting `zh-Hant-HK` to `zh-TW` would only change process/WebView locale data.
     */
    internal fun desiredTag(language: AppLanguage): String? = language.tag

    /** The locale list [language] means on this device, for a composition to read a bundle by. */
    internal fun localesFor(language: AppLanguage): LocaleList =
        desiredTag(language)?.let(LocaleList::forLanguageTags) ?: systemLocales()

    private fun setProcessLocales(tag: String?) {
        val locales = tag?.let(LocaleList::forLanguageTags) ?: systemLocales()
        if (!locales.isEmpty) LocaleList.setDefault(locales)
    }

    /**
     * The device's languages, not this app's.
     *
     * `Resources.getSystem()` is the one resource object [wrap] never touches, which is what makes
     * it the honest answer to "what would this device be in if we had not interfered".
     */
    private fun systemLocales(): LocaleList = Resources.getSystem().configuration.locales

    private fun preferences(context: Context) =
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

    /** What the mirror holds, with a store nobody has written yet reading as [AppLanguage.SYSTEM]. */
    private fun storedLanguage(preferences: SharedPreferences): AppLanguage =
        AppLanguage.ofName(preferences.getString(KEY_LANGUAGE, null))
}
