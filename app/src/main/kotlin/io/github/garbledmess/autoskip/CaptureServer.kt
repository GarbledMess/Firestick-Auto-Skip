package io.github.garbledmess.autoskip

import android.content.Context
import java.io.IOException
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread

/**
 * A tiny web page on the home network listing saved captures, so they can be downloaded
 * from a phone without a computer or ADB. Only runs while switched on in the app.
 */
object CaptureServer {
    const val PORT = 8765
    @Volatile private var server: ServerSocket? = null
    private val safeName = Regex("[A-Za-z0-9._-]+\\.json")

    val isRunning: Boolean get() = server != null

    fun start(context: Context) {
        if (server != null) return
        val app = context.applicationContext
        val ss = ServerSocket(PORT)
        server = ss
        thread(isDaemon = true, name = "capture-server") {
            while (!ss.isClosed) {
                val s = try { ss.accept() } catch (e: IOException) { break }
                thread(isDaemon = true) { handle(app, s) }
            }
        }
    }

    fun stop() {
        server?.close()
        server = null
    }

    fun urls(): List<String> = runCatching {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback }
            .flatMap { it.inetAddresses.toList() }
            .filterIsInstance<Inet4Address>()
            .map { "http://${it.hostAddress}:$PORT/" }
    }.getOrDefault(emptyList())

    private fun handle(context: Context, socket: Socket) = socket.use { s ->
        s.soTimeout = 10_000
        val requestLine = s.getInputStream().bufferedReader().readLine() ?: return@use
        val path = requestLine.split(' ').getOrNull(1) ?: "/"
        val out = s.getOutputStream()
        fun send(status: String, type: String, body: ByteArray, extra: String = "") {
            out.write(("HTTP/1.0 $status\r\nContent-Type: $type\r\nContent-Length: ${body.size}\r\n$extra" +
                "Connection: close\r\n\r\n").toByteArray())
            out.write(body)
            out.flush()
        }
        val name = path.removePrefix("/f/")
        when {
            path == "/" -> {
                val rows = TreeCapture.list(context).joinToString("") { "<li><a href=\"/f/${it.name}\">${it.name}</a></li>" }
                val html = "<!doctype html><meta name=viewport content='width=device-width'>" +
                    "<h1>Auto Skip captures</h1><ul>${rows.ifEmpty { "<li>None yet</li>" }}</ul>"
                send("200 OK", "text/html; charset=utf-8", html.toByteArray())
            }
            path.startsWith("/f/") && safeName.matches(name) -> {
                val f = TreeCapture.list(context).firstOrNull { it.name == name }
                if (f == null) send("404 Not Found", "text/plain", "Not found".toByteArray())
                else send("200 OK", "application/json", f.readBytes(), "Content-Disposition: attachment; filename=\"$name\"\r\n")
            }
            else -> send("404 Not Found", "text/plain", "Not found".toByteArray())
        }
    }
}
