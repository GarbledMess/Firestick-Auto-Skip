package io.github.garbledmess.autoskip.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The whole rules file (app/src/main/assets/rules.json). */
@Serializable
data class RuleSet(
    val version: Int,
    /** Rules applied to every app unless that app sets inheritDefaults = false. Keyed by [SkipType.key]. */
    val defaults: Map<String, SkipRule> = emptyMap(),
    /** Per-app additions, keyed by Android package name. */
    val apps: Map<String, AppRules> = emptyMap(),
    /** Regexes (full match, case-insensitive) for text that means an unskippable ad is playing. */
    val adMarkers: List<String> = emptyList(),
    /** Packages the service never acts in (launcher, settings, this app). */
    val ignoredPackages: List<String> = emptyList(),
) {
    companion object {
        private val json = Json { ignoreUnknownKeys = true }
        fun parse(text: String): RuleSet = json.decodeFromString(serializer(), text)
    }
}

@Serializable
data class AppRules(
    val name: String? = null,
    val inheritDefaults: Boolean = true,
    val skips: Map<String, SkipRule> = emptyMap(),
    val adMarkers: List<String> = emptyList(),
)

@Serializable
data class SkipRule(
    /** Full resource ids ("pkg:id/name") or bare names ("name"). Matched before any text. */
    val viewIds: List<String> = emptyList(),
    /** Exact labels by language code ("en", "de"...). "*" applies to every language. */
    val text: Map<String, List<String>> = emptyMap(),
    /** Labels that must never be pressed even if they would otherwise match. */
    val exclude: List<String> = emptyList(),
    /** Only press when a clickable view is found; never fall back to the bare label. */
    val requireClickable: Boolean = false,
) {
    operator fun plus(other: SkipRule): SkipRule = SkipRule(
        viewIds = viewIds + other.viewIds,
        text = (text.keys + other.text.keys).associateWith { (text[it].orEmpty() + other.text[it].orEmpty()) },
        exclude = exclude + other.exclude,
        requireClickable = requireClickable || other.requireClickable,
    )
}
