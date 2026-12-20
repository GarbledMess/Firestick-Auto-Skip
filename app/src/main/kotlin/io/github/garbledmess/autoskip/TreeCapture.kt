package io.github.garbledmess.autoskip

import android.content.Context
import io.github.garbledmess.autoskip.core.Capture
import io.github.garbledmess.autoskip.core.JsonUiNode
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Saves screen layouts (button ids and labels, no images) for writing new rules. Keeps the newest [KEEP]. */
object TreeCapture {
    private const val KEEP = 100

    fun dir(context: Context): File = File(context.filesDir, "captures").apply { mkdirs() }

    fun list(context: Context): List<File> =
        dir(context).listFiles { f -> f.name.endsWith(".json") }.orEmpty().sortedByDescending { it.name }

    fun save(context: Context, pkg: String, root: JsonUiNode): File {
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.UK).format(Date())
        val version = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull()
        val file = File(dir(context), "$stamp-$pkg.json")
        file.writeText(Capture.encode(Capture(pkg, stamp, version, root)))
        list(context).drop(KEEP).forEach { it.delete() }
        return file
    }
}
