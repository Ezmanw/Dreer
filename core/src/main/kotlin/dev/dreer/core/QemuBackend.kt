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
        val paths = VmPaths(root)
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
}
