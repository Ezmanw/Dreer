package dev.dreer.core

import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Runs QEMU as a child process. The binaries ship as `lib<name>.so` in jniLibs so the
 * system extracts them to nativeLibraryDir, the one place an app may execute from.
 * Until those binaries are bundled, [isAvailable] is false and the app says so.
 */
class QemuBackend(
    private val nativeLibDir: File? = null,
    private val vmsDir: File? = null,
    private val imagesDir: File? = null,
    private val accel: () -> AccelMode = { AccelMode.TCG },
) : HypervisorBackend {
    override val id: String = "qemu"

    private val running = ConcurrentHashMap<String, Process>()

    private fun binary(arch: Arch): File? =
        nativeLibDir?.let { File(it, "lib${QemuCommandBuilder.binaryFor(arch)}.so") }?.takeIf { it.canExecute() }

    override fun isAvailable(): Boolean = Arch.values().any { binary(it) != null }

    override fun supports(config: VmConfig): Boolean = binary(config.arch) != null

    override fun start(config: VmConfig): VmHandle {
        val bin = checkNotNull(binary(config.arch)) { "No QEMU binary bundled for ${config.arch}" }
        val root = File(checkNotNull(vmsDir) { "vmsDir not set" }, config.name).apply { mkdirs() }
        val imageDir = File(checkNotNull(imagesDir) { "imagesDir not set" }, config.apiLevel.toString())
        val paths = VmPaths(root, imageDir)
        if (paths.isBundle) {
            val missing = listOf(paths.kernel, paths.ramdisk, paths.bundleDisk).filter { !it.exists() }
            check(missing.isEmpty()) { "Missing image files: ${missing.joinToString { it.name }}" }
            // Each VM gets its own writable copy of the disk. Zero blocks are skipped so it stays sparse.
            if (!paths.vmDisk.exists()) copySparse(paths.bundleDisk, paths.vmDisk)
        } else {
            val missing = listOf(paths.systemImage, paths.kernel, paths.ramdisk).filter { !it.exists() }
            check(missing.isEmpty()) { "Missing image files: ${missing.joinToString { it.name }}" }
            if (!paths.userdata.exists()) {
                java.io.RandomAccessFile(paths.userdata, "rw").use { it.setLength(config.diskGb * 1024L * 1024L * 1024L) }
            }
        }
        val cmd = listOf(bin.path) + QemuCommandBuilder.build(config, accel(), paths)
        val process = ProcessBuilder(cmd)
            .directory(root)
            .redirectErrorStream(true)
            .redirectOutput(File(root, "qemu.log"))
            .start()
        running[config.name] = process
        return object : VmHandle {
            override val id = config.name
            override fun stop() {
                running.remove(config.name)?.destroy()
            }
        }
    }

    companion object {
        /** Copies [src] to [dst], seeking over all-zero blocks so [dst] stays sparse. */
        fun copySparse(src: File, dst: File) {
            val tmp = File(dst.path + ".part")
            java.io.RandomAccessFile(src, "r").use { input ->
                java.io.RandomAccessFile(tmp, "rw").use { output ->
                    output.setLength(input.length())
                    val buf = ByteArray(1 shl 20)
                    val zero = ByteArray(buf.size)
                    var pos = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        if (!java.util.Arrays.equals(buf, 0, n, zero, 0, n)) {
                            output.seek(pos); output.write(buf, 0, n)
                        }
                        pos += n
                    }
                }
            }
            tmp.renameTo(dst)
        }
    }
}
