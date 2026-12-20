package io.github.garbledmess.autoskip.core

/** Stops the same button being pressed again while it is still on screen or fading out. */
class SkipThrottle(private val cooldownMs: Long = 4_000) {
    private val lastFired = HashMap<String, Long>()

    fun shouldFire(key: String, nowMs: Long): Boolean {
        val last = lastFired[key]
        if (last != null && nowMs - last < cooldownMs) return false
        lastFired[key] = nowMs
        if (lastFired.size > 200) lastFired.entries.removeIf { nowMs - it.value > cooldownMs }
        return true
    }
}
