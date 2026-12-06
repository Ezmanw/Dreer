package dev.dreer.app.data

import android.content.Context
import dev.dreer.core.AccelMode
import dev.dreer.core.Arch
import dev.dreer.core.GpuMode
import dev.dreer.core.GpuModeSelector
import dev.dreer.core.QemuBackend
import dev.dreer.core.RootMethod
import dev.dreer.core.SensorKind
import dev.dreer.core.VmConfig
import dev.dreer.core.VmHandle
import java.io.File

/** Bridges the UI's VM list to the :core engine. */
class VmController(context: Context, private val repo: VmRepository) {
    private val appFilesDir = context.filesDir
    private val backend = QemuBackend(
        nativeLibDir = File(context.applicationInfo.nativeLibraryDir),
        vmsDir = File(context.filesDir, "vms"),
        imagesDir = File(context.filesDir, "images"),
        accel = {
            if (AppState.settings.value.cpuAcceleration && kvmAvailable) AccelMode.KVM else AccelMode.TCG
        },
    )
    private val handles = HashMap<String, VmHandle>()

    private fun validate(vm: Vm): String? {
        if (!backend.isAvailable()) {
            return "No VM engine bundled yet. QEMU binaries are not part of this build."
        }
        if (!AppState.downloader.isInstalled(vm.androidApiLevel)) {
            return "Android ${vm.androidApiLevel} isn't downloaded yet. Get it from the Market tab first."
        }
        val config = runCatching { toConfig(vm) }.getOrElse { return it.message }
        if (!backend.supports(config)) return "No engine for ${config.arch} in this build."
        return null
    }

    /** Copies disks and launches QEMU. Slow (the first start copies the multi-GB disk), so never call on the UI thread. */
    private fun launch(vm: Vm): String? {
        startErrors.remove(vm.id)
        return try {
            handles[vm.id] = backend.start(toConfig(vm))
            null
        } catch (t: Throwable) {
            val msg = "${t.javaClass.simpleName}: ${t.message ?: "failed to start"}"
            startErrors[vm.id] = msg
            msg
        }
    }

    /** Why the last start attempt failed, kept so the VM screen can show it. */
    private val startErrors = java.util.concurrent.ConcurrentHashMap<String, String>()

    /**
     * Quick checks run now; the heavy work runs on a background thread so the UI never freezes.
     * [onStarted] fires as soon as the checks pass (open the VM screen), [onError] on any failure.
     */
    fun startAsync(vm: Vm, onStarted: () -> Unit, onError: (String) -> Unit) {
        validate(vm)?.let { onError(it); return }
        repo.upsertVm(vm.copy(running = true, booting = true))
        onStarted()
        Thread {
            val err = launch(vm)
            if (err != null) {
                repo.getVm(vm.id)?.let { repo.upsertVm(it.copy(running = false, booting = false)) }
                android.os.Handler(android.os.Looper.getMainLooper()).post { onError(err) }
            }
        }.start()
    }

    /**
     * Stops the VM. A VM that has finished starting is first saved to a snapshot (this can take
     * a few seconds), so the next Start resumes instead of booting from scratch.
     */
    fun stop(vm: Vm) {
        val handle = handles.remove(vm.id)
        val canSave = repo.getVm(vm.id)?.booting == false
        Thread {
            if (canSave) backend.saveSnapshot(vm.name)
            handle?.stop()
            repo.getVm(vm.id)?.let { repo.upsertVm(it.copy(running = false, booting = false)) }
        }.start()
    }

    /** Called when the guest's screen first appears. */
    fun markBooted(vmId: String) {
        repo.getVm(vmId)?.takeIf { it.booting }?.let { repo.upsertVm(it.copy(booting = false)) }
    }

    /** Live status for the boot screen: process state plus the tail of QEMU's and the guest's logs. */
    fun diagnostics(vm: Vm): String {
        val dir = File(appFilesDir, "vms/${vm.name}")
        fun tail(f: File, n: Int): String = runCatching {
            java.io.RandomAccessFile(f, "r").use { r ->
                val len = r.length(); val start = maxOf(0L, len - 4096)
                r.seek(start); val b = ByteArray((len - start).toInt()); r.readFully(b)
                String(b).lines().filter { it.isNotBlank() }.takeLast(n).joinToString("\n") { it.take(110) }
            }
        }.getOrDefault("")
        return buildString {
            startErrors[vm.id]?.let { append("START FAILED: ").append(it).append("\n") }
            append(backend.processStatus(vm.name))
            if (startErrors[vm.id] == null && backend.processStatus(vm.name) == "QEMU not started") {
                append(" (preparing the VM disk, this can take a few minutes the first time)")
            }
            tail(File(dir, "qemu.log"), 3).takeIf { it.isNotEmpty() }?.let { append("\n").append(it) }
            tail(File(dir, "serial.log"), 4).takeIf { it.isNotEmpty() }?.let { append("\n\nGuest log:\n").append(it) }
        }
    }

    /** Human-readable acceleration mode, shown while booting so slow starts are explained. */
    fun accelLabel(): String =
        if (AppState.settings.value.cpuAcceleration && kvmAvailable) "Hardware accelerated (KVM)"
        else "Software emulation (no hardware acceleration), first boot can take several minutes. Later starts resume from a saved snapshot."


    private fun toConfig(vm: Vm): VmConfig {
        val s = AppState.settings.value
        val gpu = if (s.gpuAcceleration) GpuModeSelector.forApiLevel(vm.androidApiLevel) else GpuMode.SOFTWARE
        return VmConfig(
            name = vm.name,
            apiLevel = vm.androidApiLevel,
            arch = if (vm.androidApiLevel <= 4) Arch.ARM else Arch.ARM64,
            cpuCores = 4,
            ramMb = 4096,
            diskGb = 16,
            gapps = vm.gapps,
            root = if (vm.root) RootMethod.MAGISK else RootMethod.NONE,
            gpuMode = gpu,
            sensorPassthrough = if (s.sensorPassthrough) SensorKind.values().toSet() else emptySet(),
        )
    }
}
