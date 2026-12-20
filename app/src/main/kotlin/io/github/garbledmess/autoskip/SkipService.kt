package io.github.garbledmess.autoskip

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import io.github.garbledmess.autoskip.core.Match
import io.github.garbledmess.autoskip.core.RuleEngine
import io.github.garbledmess.autoskip.core.SkipThrottle
import java.util.Locale

/**
 * Watches whatever app is on screen and presses skip buttons that match rules.json.
 * Scans are batched: the first event schedules a scan [SCAN_DELAY_MS] later and further
 * events in that window are ignored, so a constantly-updating player can't starve it.
 */
class SkipService : AccessibilityService() {
    private val main = Handler(Looper.getMainLooper())
    private lateinit var prefs: Prefs
    private lateinit var engine: RuleEngine
    private val throttle = SkipThrottle(cooldownMs = 8_000)
    private var scanPending = false
    private var lastPackage: String? = null
    private var mutedByUs = false
    private val lastCapture = HashMap<String, Long>()

    private val scanRunnable = Runnable {
        scanPending = false
        try {
            scan()
        } catch (e: RuntimeException) {
            // Nodes can vanish mid-scan when the player redraws; just try again on the next event.
            EventLog.add("Scan error: ${e.javaClass.simpleName}")
        }
    }

    override fun onServiceConnected() {
        prefs = Prefs(this)
        engine = RulesRepository.get(this).second
        running = true
        EventLog.add("Service started")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || !::prefs.isInitialized || !prefs.masterEnabled) return
        if (!scanPending) {
            scanPending = true
            main.postDelayed(scanRunnable, SCAN_DELAY_MS)
        }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        running = false
        if (mutedByUs) setMuted(false)
        main.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun scan() {
        val rootInfo = rootInActiveWindow ?: return
        val pkg = rootInfo.packageName?.toString() ?: return
        if (pkg != lastPackage) {
            if (mutedByUs) setMuted(false)
            lastPackage = pkg
        }
        if (engine.isIgnored(pkg)) return

        val root = AndroidUiNode(rootInfo)
        val languages = listOf(Locale.getDefault().language, "en").distinct()
        val now = SystemClock.elapsedRealtime()

        for (m in engine.find(pkg, root, languages, prefs.enabledTypes())) {
            if (!throttle.shouldFire("$pkg|${m.type.key}|${m.label}", now)) continue
            val target = (m.target as AndroidUiNode).info
            val delay = prefs.delayMs
            if (delay <= 0) {
                press(pkg, m, target)
            } else {
                main.postDelayed({ if (target.refresh() && target.isVisibleToUser) press(pkg, m, target) }, delay.toLong())
            }
        }

        if (prefs.muteAds) {
            val ad = engine.isAdShowing(pkg, root)
            if (ad && !mutedByUs) { setMuted(true); EventLog.add("Ad on screen in $pkg, muted") }
            if (!ad && mutedByUs) { setMuted(false); EventLog.add("Ad finished, unmuted") }
        } else if (mutedByUs) {
            setMuted(false)
        }

        if (prefs.captureMode) maybeCapture(pkg, root, now)
    }

    private fun press(pkg: String, m: Match, node: AccessibilityNodeInfo) {
        var ok = node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        if (!ok) {
            // Some TV players only act on the focused view.
            node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
            ok = node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        }
        val how = m.matchedBy.name.lowercase(Locale.ROOT).replace('_', ' ')
        EventLog.add("${if (ok) "Pressed" else "Could not press"} ${m.type.label} in $pkg (\"${m.label}\", by $how)")
        if (ok) {
            prefs.skipCount = prefs.skipCount + 1
            if (prefs.showToast) Toast.makeText(this, "Skipped: ${m.type.label}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun maybeCapture(pkg: String, root: AndroidUiNode, now: Long) {
        val last = lastCapture[pkg]
        if (last != null && now - last < CAPTURE_GAP_MS) return
        if (!engine.looksInteresting(root)) return
        lastCapture[pkg] = now
        val file = TreeCapture.save(this, pkg, root.toJson())
        EventLog.add("Captured screen: ${file.name}")
    }

    @Suppress("DEPRECATION")
    private fun setMuted(mute: Boolean) {
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, if (mute) AudioManager.ADJUST_MUTE else AudioManager.ADJUST_UNMUTE, 0)
        } else {
            am.setStreamMute(AudioManager.STREAM_MUSIC, mute)
        }
        mutedByUs = mute
    }

    companion object {
        private const val SCAN_DELAY_MS = 250L
        private const val CAPTURE_GAP_MS = 10_000L
        @Volatile var running = false
            private set
    }
}
