package io.github.garbledmess.autoskip

import android.content.Context
import io.github.garbledmess.autoskip.core.RuleEngine
import io.github.garbledmess.autoskip.core.RuleSet

/** Loads rules.json bundled in the APK. Remote rule updates are a later milestone. */
object RulesRepository {
    @Volatile private var cached: Pair<RuleSet, RuleEngine>? = null

    fun get(context: Context): Pair<RuleSet, RuleEngine> = cached ?: synchronized(this) {
        cached ?: run {
            val text = context.assets.open("rules.json").bufferedReader().use { it.readText() }
            val set = RuleSet.parse(text)
            (set to RuleEngine(set)).also { cached = it }
        }
    }
}
