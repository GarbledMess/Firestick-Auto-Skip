package io.github.garbledmess.autoskip

import android.content.Context
import android.content.SharedPreferences
import io.github.garbledmess.autoskip.core.SkipType

/** All user settings, stored on the device only. */
class Prefs(context: Context) {
    private val sp: SharedPreferences = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var masterEnabled: Boolean
        get() = sp.getBoolean("master", true)
        set(v) = sp.edit().putBoolean("master", v).apply()

    fun isTypeEnabled(type: SkipType): Boolean = sp.getBoolean("type_${type.key}", type in DEFAULT_ON)
    fun setTypeEnabled(type: SkipType, on: Boolean) = sp.edit().putBoolean("type_${type.key}", on).apply()
    fun enabledTypes(): Set<SkipType> = SkipType.entries.filter { isTypeEnabled(it) }.toSet()

    /** Wait this long after a button appears before pressing it, so the user can see it. */
    var delayMs: Int
        get() = sp.getInt("delay_ms", 0)
        set(v) = sp.edit().putInt("delay_ms", v.coerceIn(0, 5000)).apply()

    var showToast: Boolean
        get() = sp.getBoolean("toast", true)
        set(v) = sp.edit().putBoolean("toast", v).apply()

    /** Mute while an unskippable ad is showing. Off by default. */
    var muteAds: Boolean
        get() = sp.getBoolean("mute_ads", false)
        set(v) = sp.edit().putBoolean("mute_ads", v).apply()

    /** Save a copy of the screen layout whenever skip-like text is on screen (for writing new rules). */
    var captureMode: Boolean
        get() = sp.getBoolean("capture", false)
        set(v) = sp.edit().putBoolean("capture", v).apply()

    var skipCount: Int
        get() = sp.getInt("skip_count", 0)
        set(v) = sp.edit().putInt("skip_count", v).apply()

    companion object {
        /** Next episode and still-watching keep a binge going, so they start off. */
        val DEFAULT_ON = setOf(SkipType.INTRO, SkipType.RECAP, SkipType.CREDITS, SkipType.AD)
        val DELAY_STEPS = listOf(0, 500, 1000, 2000, 3000, 5000)
    }
}
