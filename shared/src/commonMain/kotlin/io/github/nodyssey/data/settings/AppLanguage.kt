package io.github.nodyssey.data.settings

/**
 * 语言 — which of the app's translations the interface is drawn in.
 *
 * [SYSTEM] follows the device and [SIMPLIFIED_CHINESE] selects the app's Simplified Chinese copy.
 * The old English and Traditional Chinese enum names remain only to recognise existing callers;
 * they are not selectable and stored values from those choices fall back to [SYSTEM].
 *
 * [tag] is the BCP 47 tag the platform is asked to switch to, and it is the tag the resource
 * directory is keyed by rather than the most precise name for the language. Legacy tags remain
 * available for migration compatibility, but are never returned by [ofName].
 */
enum class AppLanguage(val tag: String?) {
    /** No override: the device's own language list decides, and a change to it takes effect at once. */
    SYSTEM(null),

    SIMPLIFIED_CHINESE("zh-CN"),

    TRADITIONAL_CHINESE("zh-TW"),

    ENGLISH("en"),
    ;

    companion object {
        /** The only choices presented by the settings selector. */
        val selectable: List<AppLanguage> = listOf(SYSTEM, SIMPLIFIED_CHINESE)

        /**
         * Decode a stored name without restoring a locale whose catalog is no longer shipped.
         * Older builds persisted enum names; accept their former locale tags as well so a stale
         * preference cannot select a removed catalog or make locale setup fail.
         */
        fun ofName(stored: String?): AppLanguage {
            val normalized = stored?.replace('_', '-')?.lowercase()
            if (normalized in LEGACY_LOCALE_VALUES) return SYSTEM
            return entries.firstOrNull { it.name == stored }?.takeIf { it in selectable } ?: SYSTEM
        }
    }
}

/**
 * Whether a BCP 47 tag names a reader of Traditional Chinese.
 *
 * Needed because the app ships its Traditional strings under a *region* qualifier — `values-zh-rTW`
 * — and not under the script qualifier that describes them. The script qualifier is the honest name
 * for that bundle and it is the one this file would rather use, but Compose Resources resolves a
 * locale by matching qualifiers in a fixed order, and a `zh` item carrying no region is preferred
 * over the unqualified default for *every* Chinese environment. So a `values-b+zh+Hant` bundle is
 * handed to a Simplified reader whenever the platform reports no script — which a `zh_CN` locale on
 * the desktop JVM does not, and which Android is nowhere required to. Failing that way round is not
 * a fallback, it is the wrong language; keyed by region instead, the same gap resolves to the
 * default, which is Simplified. See `filterByLocale` in
 * `org.jetbrains.compose.resources.ResourceEnvironment`.
 *
 * The cost of that choice is this function: `zh-Hant-HK` and `zh-MO` have to be recognised here and
 * turned into `zh-TW` before the platform is asked, because nothing downstream will do it. Delete
 * both halves the day Compose Resources can alias one bundle to several qualifiers.
 */
fun isTraditionalChineseTag(tag: String): Boolean {
    val subtags = tag.substringBefore('@').split('-', '_').filter { it.isNotEmpty() }
    val language = subtags.firstOrNull() ?: return false
    if (!language.equals("zh", ignoreCase = true)) return false
    val rest = subtags.drop(1)
    // An explicit script settles it in either direction, and `Hans` is checked first so that a tag
    // naming both a Simplified script and one of the regions below is read as its script says.
    if (rest.any { it.equals("HANS", ignoreCase = true) }) return false
    if (rest.any { it.equals("HANT", ignoreCase = true) }) return true
    return rest.any { subtag -> TRADITIONAL_REGIONS.any { it.equals(subtag, ignoreCase = true) } }
}

/**
 * The language list a process should run under so that a Traditional Chinese reader whose device
 * names a script, region or extension the `values-zh-rTW` bundle cannot hit directly — including
 * iOS Taiwan (`zh-Hant-TW`), `zh-Hant-HK`, `zh-MO@calendar=gregorian` or a bare `zh-Hant` — is
 * handed `zh-TW`; null when [preferred] already leads with an exact `zh-TW` tag or is not
 * Traditional Chinese. Only the first entry decides, as it does for the resource lookup; the rest
 * keep their order, without a second `zh-TW`.
 */
fun narrowedForTraditionalChinese(preferred: List<String>): List<String>? {
    val head = preferred.firstOrNull() ?: return null
    if (!isTraditionalChineseTag(head)) return null
    if (isExactTraditionalTag(head)) return null
    val traditional = checkNotNull(AppLanguage.TRADITIONAL_CHINESE.tag)
    return listOf(traditional) + preferred.drop(1).filterNot(::isExactTraditionalTag)
}

private fun isExactTraditionalTag(tag: String): Boolean {
    val subtags = tag.split('-', '_')
    return subtags.size == 2 &&
        subtags[0].equals("zh", ignoreCase = true) &&
        subtags[1].equals("TW", ignoreCase = true)
}

/** The three regions whose Chinese is written in the traditional script. */
private val TRADITIONAL_REGIONS = listOf("TW", "HK", "MO")

private val LEGACY_LOCALE_VALUES = setOf(
    "english", "en", "en-us",
    "traditional-chinese", "zh-tw", "zh-rtw", "zh-hant", "zh-hant-tw", "zh-hant-hk", "zh-hant-mo",
    "zh-hk", "zh-mo",
)
