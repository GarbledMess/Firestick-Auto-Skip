package io.github.garbledmess.autoskip

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import dadb.AdbKeyPair
import dadb.Dadb
import java.io.File

/**
 * Turning the accessibility service on, easiest route first:
 *  1. The normal Settings > Accessibility toggle (often blank on Fire OS 8).
 *  2. Grant WRITE_SECURE_SETTINGS to ourselves over the Fire TV's own ADB (127.0.0.1:5555),
 *     then write the secure setting directly. Needs "ADB debugging" on and one "Allow" press on the TV.
 *  3. The same grant command from a phone or computer.
 */
object SelfEnabler {
    private const val ADB_HOST = "127.0.0.1"
    private const val ADB_PORT = 5555

    fun component(context: Context) = ComponentName(context, SkipService::class.java)

    fun isServiceEnabled(context: Context): Boolean {
        val list = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        val full = component(context).flattenToString()
        val short = component(context).flattenToShortString()
        return list.split(':').any { it.equals(full, true) || it.equals(short, true) }
    }

    fun hasSecureSettingsPermission(context: Context): Boolean =
        context.checkCallingOrSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    /** Writes the service into the enabled list. Only works once WRITE_SECURE_SETTINGS has been granted. */
    fun enableViaSecureSettings(context: Context): Boolean {
        if (!hasSecureSettingsPermission(context)) return false
        if (isServiceEnabled(context)) return true
        return try {
            val cr = context.contentResolver
            val current = Settings.Secure.getString(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
            val mine = component(context).flattenToString()
            val updated = (current.split(':').filter { it.isNotBlank() } + mine).distinct().joinToString(":")
            Settings.Secure.putString(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, updated)
            Settings.Secure.putInt(cr, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
            true
        } catch (e: SecurityException) {
            EventLog.add("Secure settings write refused: ${e.message}")
            false
        }
    }

    fun grantCommand(context: Context) =
        "adb shell pm grant ${context.packageName} android.permission.WRITE_SECURE_SETTINGS"

    fun canUseLocalAdb(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O

    /**
     * Connects to this device's own ADB and runs the grant. Blocking: call off the main thread.
     * The TV shows "Allow debugging?" the first time; the connection waits up to [socketTimeoutMs].
     */
    fun grantViaLocalAdb(context: Context, socketTimeoutMs: Int = 60_000): Result<String> = runCatching {
        check(canUseLocalAdb()) { "Needs Fire OS 7 or newer (Android 8+)" }
        val dir = File(context.filesDir, "adb").apply { mkdirs() }
        val priv = File(dir, "adbkey")
        val pub = File(dir, "adbkey.pub")
        if (!priv.exists() || !pub.exists()) AdbKeyPair.generate(priv, pub)
        val keys = AdbKeyPair.read(priv, pub)
        Dadb.create(ADB_HOST, ADB_PORT, keys, 5_000, socketTimeoutMs).use { adb ->
            val cmd = "pm grant ${context.packageName} android.permission.WRITE_SECURE_SETTINGS"
            val res = adb.shell(cmd)
            check(res.exitCode == 0) { "pm grant failed (${res.exitCode}): ${res.allOutput.trim()}" }
            res.allOutput.trim().ifEmpty { "Granted" }
        }
    }
}
