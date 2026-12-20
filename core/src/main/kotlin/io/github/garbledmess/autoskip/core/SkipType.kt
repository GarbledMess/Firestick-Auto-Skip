package io.github.garbledmess.autoskip.core

/** Every kind of on-screen button the app knows how to press. [key] is the name used in rules.json and settings. */
enum class SkipType(val key: String, val label: String) {
    INTRO("intro", "Intro"),
    RECAP("recap", "Recap"),
    CREDITS("credits", "Credits / outro"),
    NEXT_EPISODE("next_episode", "Next episode"),
    STILL_WATCHING("still_watching", "Still watching?"),
    AD("ad", "Skippable ad");

    companion object {
        fun fromKey(key: String): SkipType? = entries.firstOrNull { it.key == key }
    }
}
