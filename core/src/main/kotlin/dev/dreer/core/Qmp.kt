package dev.dreer.core

import android.net.LocalSocket
import android.net.LocalSocketAddress
import java.io.BufferedReader
import java.io.Closeable
import java.io.File
import java.io.InputStreamReader

/** Minimal QMP client: one request at a time, returns the raw JSON line of the reply. */
class Qmp(socketFile: File) : Closeable {
    private val socket = LocalSocket().also {
        it.connect(LocalSocketAddress(socketFile.path, LocalSocketAddress.Namespace.FILESYSTEM))
    }
    private val reader = BufferedReader(InputStreamReader(socket.inputStream))
    private val out = socket.outputStream

    init {
        reader.readLine() // greeting
        command("qmp_capabilities")
    }

    fun command(name: String, argsJson: String? = null): String {
        val args = if (argsJson == null) "" else ""","arguments":$argsJson"""
        out.write("""{"execute":"$name"$args}""".plus("\n").toByteArray())
        out.flush()
        while (true) {
            val line = reader.readLine() ?: error("QMP closed")
            if (line.contains("\"return\"") || line.contains("\"error\"")) return line
        }
    }

    override fun close() = runCatching { socket.close() }.let { }
}
