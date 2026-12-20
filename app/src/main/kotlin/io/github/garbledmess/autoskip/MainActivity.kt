package io.github.garbledmess.autoskip

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.provider.Settings
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import io.github.garbledmess.autoskip.core.SkipType
import kotlin.concurrent.thread

/** Setup, settings and diagnostics on one remote-friendly screen. Built in code to keep the spike small. */
class MainActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var status: TextView
    private lateinit var setupBox: LinearLayout
    private lateinit var setupResult: TextView
    private lateinit var delayButton: Button
    private lateinit var serverButton: Button
    private lateinit var serverInfo: TextView
    private lateinit var diagnostics: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(48), dp(27), dp(48), dp(27))
        }
        setContentView(ScrollView(this).apply { addView(col, MATCH_PARENT, WRAP_CONTENT) })

        col.addView(text("Auto Skip", 28f, bold = true))
        status = text("", 18f)
        col.addView(status)

        // Setup
        setupBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        setupBox.addView(header("Turn it on"))
        setupBox.addView(button("Turn on automatically (no computer)") { autoEnable() })
        setupBox.addView(button("Open Accessibility settings") { openAccessibilitySettings() })
        setupBox.addView(button("Show command for a phone or computer") {
            setupResult.text = "From another device on the same Wi-Fi, connect ADB to this Fire TV and run:\n\n" +
                SelfEnabler.grantCommand(this) + "\n\nThen come back here; the app turns itself on."
        })
        setupResult = text("", 16f)
        setupBox.addView(setupResult)
        col.addView(setupBox)

        // Skips
        col.addView(header("What to skip"))
        col.addView(switch("Auto Skip on", prefs.masterEnabled) { prefs.masterEnabled = it })
        SkipType.entries.forEach { type ->
            col.addView(switch(type.label, prefs.isTypeEnabled(type)) { prefs.setTypeEnabled(type, it) })
        }
        delayButton = button("") {
            val steps = Prefs.DELAY_STEPS
            prefs.delayMs = steps[(steps.indexOf(prefs.delayMs) + 1) % steps.size]
            refresh()
        }
        col.addView(delayButton)
        col.addView(switch("Show a message when something is skipped", prefs.showToast) { prefs.showToast = it })
        col.addView(switch("Mute during ads that can't be skipped", prefs.muteAds) { prefs.muteAds = it })

        // Diagnostics
        col.addView(header("Help improve detection"))
        col.addView(text("Capture mode saves the layout of the screen (button names, not pictures) whenever something " +
            "skip-like is showing. Play a few episodes, then download the captures from your phone.", 16f))
        col.addView(switch("Capture mode", prefs.captureMode) { prefs.captureMode = it; refresh() })
        serverButton = button("") {
            if (CaptureServer.isRunning) CaptureServer.stop()
            else runCatching { CaptureServer.start(this) }.onFailure { serverInfo.text = "Could not start: ${it.message}" }
            refresh()
        }
        col.addView(serverButton)
        serverInfo = text("", 16f)
        col.addView(serverInfo)
        diagnostics = text("", 14f).apply { typeface = Typeface.MONOSPACE }
        col.addView(diagnostics)
    }

    override fun onResume() {
        super.onResume()
        // If the grant was done from another device, finish the job now.
        SelfEnabler.enableViaSecureSettings(this)
        refresh()
    }

    private fun refresh() {
        val enabled = SelfEnabler.isServiceEnabled(this)
        val running = SkipService.running
        status.text = when {
            enabled && running -> "Status: running. ${prefs.skipCount} skips so far."
            enabled -> "Status: switched on, waiting for the system to start it."
            else -> "Status: not switched on yet."
        }
        status.setTextColor(if (enabled) Color.rgb(120, 220, 120) else Color.rgb(255, 170, 60))
        setupBox.visibility = if (enabled) View.GONE else View.VISIBLE
        delayButton.text = "Delay before pressing: ${prefs.delayMs / 1000.0} s"
        serverButton.text = if (CaptureServer.isRunning) "Stop capture download page" else "Start capture download page"
        val count = TreeCapture.list(this).size
        serverInfo.text = if (CaptureServer.isRunning) {
            "$count captures. On your phone (same Wi-Fi) open:\n" + CaptureServer.urls().joinToString("\n")
        } else "$count captures saved."
        diagnostics.text = "Recent activity:\n" + EventLog.recent().joinToString("\n").ifEmpty { "(nothing yet)" }
    }

    private fun autoEnable() {
        if (SelfEnabler.enableViaSecureSettings(this)) { refresh(); return }
        if (!SelfEnabler.canUseLocalAdb()) {
            setupResult.text = "This Fire TV is too old for the no-computer route. Use Accessibility settings or the command."
            return
        }
        setupResult.text = "Connecting to this Fire TV's own ADB...\nIf a box asks \"Allow USB debugging?\", " +
            "tick \"Always allow\" and press Allow."
        thread {
            val result = SelfEnabler.grantViaLocalAdb(this)
            runOnUiThread {
                setupResult.text = result.fold(
                    onSuccess = {
                        if (SelfEnabler.enableViaSecureSettings(this)) "Done." else "Permission granted but turning on failed: see Recent activity."
                    },
                    onFailure = {
                        "Couldn't connect: ${it.message}\n\nCheck Settings > My Fire TV > Developer options > " +
                            "ADB debugging is ON, then try again. (No Developer options? Open My Fire TV > About and " +
                            "press OK on the device name 7 times.)"
                    },
                )
                refresh()
            }
        }
    }

    private fun openAccessibilitySettings() {
        try {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        } catch (e: ActivityNotFoundException) {
            setupResult.text = "This Fire TV has no Accessibility settings page. Use the automatic option instead."
        }
    }

    private fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    private fun text(s: String, size: Float, bold: Boolean = false) = TextView(this).apply {
        text = s
        setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
        if (bold) setTypeface(typeface, Typeface.BOLD)
        setPadding(0, dp(4), 0, dp(4))
    }

    private fun header(s: String) = text(s, 22f, bold = true).apply { setPadding(0, dp(20), 0, dp(6)) }

    private fun button(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        setOnClickListener { onClick() }
        layoutParams = LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT)
    }

    @Suppress("UseSwitchCompatOrMaterialCode")
    private fun switch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) = Switch(this).apply {
        text = label
        isChecked = checked
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
        setPadding(0, dp(6), 0, dp(6))
        setOnCheckedChangeListener { _, on -> onChange(on) }
    }
}
