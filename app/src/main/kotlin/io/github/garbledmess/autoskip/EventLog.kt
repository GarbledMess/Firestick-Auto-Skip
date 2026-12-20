package io.github.garbledmess.autoskip

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Last few things the service did, shown in Diagnostics. In memory only. */
object EventLog {
    private const val MAX = 50
    private val entries = ArrayDeque<String>()
    private val fmt = SimpleDateFormat("HH:mm:ss", Locale.UK)

    @Synchronized
    fun add(message: String) {
        entries.addFirst("${fmt.format(Date())}  $message")
        while (entries.size > MAX) entries.removeLast()
    }

    @Synchronized
    fun recent(n: Int = 15): List<String> = entries.take(n)
}
