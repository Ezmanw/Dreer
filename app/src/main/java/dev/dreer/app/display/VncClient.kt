package dev.dreer.app.display

import android.graphics.Bitmap
import android.net.LocalSocket
import android.net.LocalSocketAddress
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File

/**
 * Minimal RFB 3.8 client over QEMU's unix-socket VNC. Raw encoding only, security "None".
 * Raw is slow, fine for bring-up; a shared-memory or virtio-gpu scanout path replaces it later.
 * UNTESTED against a live guest.
 */
class VncClient(private val socketFile: File, private val onFrame: (Bitmap) -> Unit) {
    @Volatile private var running = false
    /** Last connection problem, shown on the boot screen so a stuck start is explained. */
    @Volatile var lastError: String? = null
    private var socket: LocalSocket? = null
    private var out: DataOutputStream? = null
    private var bitmap: Bitmap? = null

    fun start() {
        running = true
        Thread({
            while (running) {
                runCatching { loop() }.onFailure { lastError = "${it.javaClass.simpleName}: ${it.message}" }
                runCatching { socket?.close() }
                if (running) Thread.sleep(700) // QEMU may not have created the socket yet
            }
        }, "dreer-vnc").start()
    }

    fun stop() {
        running = false
        runCatching { socket?.close() }
    }

    /** Pointer event in framebuffer coordinates. buttons: bit0 = left. */
    fun pointer(x: Int, y: Int, buttons: Int) {
        val o = out ?: return
        synchronized(o) {
            runCatching {
                o.writeByte(5); o.writeByte(buttons); o.writeShort(x); o.writeShort(y); o.flush()
            }
        }
    }

    private fun loop() {
        val s = LocalSocket().also { socket = it }
        s.connect(LocalSocketAddress(socketFile.path, LocalSocketAddress.Namespace.FILESYSTEM))
        val inp = DataInputStream(s.inputStream.buffered())
        val o = DataOutputStream(s.outputStream.buffered()).also { out = it }

        val ver = ByteArray(12); inp.readFully(ver)
        o.write("RFB 003.008\n".toByteArray()); o.flush()
        val nTypes = inp.readUnsignedByte()
        require(nTypes > 0) { "VNC handshake refused" }
        val types = ByteArray(nTypes); inp.readFully(types)
        require(types.contains(1)) { "VNC server requires auth" }
        o.writeByte(1); o.flush()
        require(inp.readInt() == 0) { "VNC security failed" }
        o.writeByte(1); o.flush() // ClientInit: shared

        val w = inp.readUnsignedShort(); val h = inp.readUnsignedShort()
        inp.skipBytes(16) // server pixel format, we set our own
        val nameLen = inp.readInt(); inp.skipBytes(nameLen)

        // 32bpp, depth 24, little endian, true colour, R<<16 G<<8 B (matches ARGB_8888 ints).
        o.writeByte(0); o.write(ByteArray(3))
        o.writeByte(32); o.writeByte(24); o.writeByte(0); o.writeByte(1)
        o.writeShort(255); o.writeShort(255); o.writeShort(255)
        o.writeByte(16); o.writeByte(8); o.writeByte(0); o.write(ByteArray(3))
        // SetEncodings: raw only
        o.writeByte(2); o.writeByte(0); o.writeShort(1); o.writeInt(0)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { bitmap = it }
        requestUpdate(o, incremental = false, w, h)

        while (running) {
            val type = inp.readUnsignedByte()
            if (type != 0) error("Unsupported server message $type")
            inp.readUnsignedByte()
            val rects = inp.readUnsignedShort()
            repeat(rects) {
                val rx = inp.readUnsignedShort(); val ry = inp.readUnsignedShort()
                val rw = inp.readUnsignedShort(); val rh = inp.readUnsignedShort()
                val enc = inp.readInt()
                require(enc == 0) { "Unsupported encoding $enc" }
                val buf = ByteArray(rw * rh * 4); inp.readFully(buf)
                val px = IntArray(rw * rh)
                for (i in px.indices) {
                    val b = buf[i * 4].toInt() and 0xFF
                    val g = buf[i * 4 + 1].toInt() and 0xFF
                    val r = buf[i * 4 + 2].toInt() and 0xFF
                    px[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                }
                bmp.setPixels(px, 0, rw, rx, ry, rw, rh)
            }
            onFrame(bmp.copy(Bitmap.Config.ARGB_8888, false))
            requestUpdate(o, incremental = true, w, h)
        }
    }

    private fun requestUpdate(o: DataOutputStream, incremental: Boolean, w: Int, h: Int) {
        synchronized(o) {
            o.writeByte(3); o.writeByte(if (incremental) 1 else 0)
            o.writeShort(0); o.writeShort(0); o.writeShort(w); o.writeShort(h); o.flush()
        }
    }
}
