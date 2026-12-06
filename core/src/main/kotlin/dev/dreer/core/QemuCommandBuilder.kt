package dev.dreer.core

import java.io.File

/** Where a VM keeps its files. One directory per VM id. */
data class VmPaths(val root: File, val imageDir: File = root) {
    /** Read-only guest files come from the downloaded image set; writable state lives in [root]. */
    val systemImage = File(imageDir, "system.img")
    val kernel = File(imageDir, "kernel")
    val ramdisk = File(imageDir, "ramdisk.img")
    val userdata = File(root, "userdata.img")
    /** Present in Cuttlefish-style bundles: one partitioned disk plus a prebuilt kernel command line. */
    val cmdlineFile = File(imageDir, "cmdline.txt")
    val bundleDisk = File(imageDir, "disk.img")
    val vmDisk = File(root, "disk.img")
    val serialLog = File(root, "serial.log")
    val isBundle get() = cmdlineFile.exists()
    val displaySocket = File(root, "display.vnc")
    val sensorSocket = File(root, "sensors.sock")
    val qmpSocket = File(root, "qmp.sock")
    /** A saved running state: guest RAM and devices plus a matching copy of the disk. */
    val snapshotState = File(root, "snapshot.state")
    val snapshotDisk = File(root, "snapshot.disk")
    val hasSnapshot get() = snapshotState.exists() && snapshotDisk.exists()
}

/**
 * Pure function from (config, accel, paths) to a QEMU argument list, so it can be unit
 * tested without a device. The machine table is provisional: Android 1-3 guests need
 * an ARMv5/v6 board, 4.x an ARMv7 board, 5+ run on the generic `virt` board.
 */
object QemuCommandBuilder {
    const val USER_NETWORK = false

    fun binaryFor(arch: Arch): String = when (arch) {
        Arch.ARM -> "qemu-system-arm"
        Arch.ARM64 -> "qemu-system-aarch64"
        Arch.X86 -> "qemu-system-i386"
        Arch.X86_64 -> "qemu-system-x86_64"
    }

    fun build(config: VmConfig, accel: AccelMode, paths: VmPaths): List<String> {
        val args = mutableListOf<String>()
        args += listOf("-name", config.name)
        args += machineArgs(config, accel)
        args += listOf("-smp", config.cpuCores.toString(), "-m", config.ramMb.toString())

        if (paths.isBundle) {
            // Cuttlefish layout: everything lives on one GPT disk at PCI slot 3, matching the
            // androidboot.boot_devices value baked into cmdline.txt.
            args += listOf("-kernel", paths.kernel.path, "-initrd", paths.ramdisk.path)
            args += listOf("-append", paths.cmdlineFile.readText().trim())
            if (paths.hasSnapshot) args += listOf("-incoming", "file:${paths.snapshotState.path}")
            args += listOf("-drive", "if=none,id=disk,format=raw,file=${paths.vmDisk.path}")
            args += listOf("-device", "virtio-blk-pci,drive=disk,addr=0x3")
        } else {
            args += listOf("-kernel", paths.kernel.path, "-initrd", paths.ramdisk.path)
            args += listOf("-append", kernelCmdline(config))
            args += listOf("-drive", "if=none,id=system,format=raw,file=${paths.systemImage.path},readonly=on")
            args += listOf("-drive", "if=none,id=userdata,format=raw,file=${paths.userdata.path}")
            args += listOf("-device", "virtio-blk-pci,drive=system", "-device", "virtio-blk-pci,drive=userdata")
        }
        // The bundled QEMU is built without the "user" (slirp) network backend, so there is no
        // guest networking yet. Flip USER_NETWORK once the engine ships with slirp.
        if (USER_NETWORK) args += listOf("-netdev", "user,id=net0", "-device", "virtio-net-pci,netdev=net0")
        else args += listOf("-nic", "none")
        args += listOf("-serial", "file:${paths.serialLog.path}")

        args += gpuArgs(config.gpuMode)
        args += listOf("-device", "virtio-keyboard-pci", "-device", "virtio-tablet-pci")
        args += listOf("-vnc", "unix:${paths.displaySocket.path}")
        args += listOf("-qmp", "unix:${paths.qmpSocket.path},server=on,wait=off")

        if (config.sensorPassthrough.isNotEmpty()) {
            // Host sensor samples are written to this socket by SensorBridge; the guest
            // reads them from the virtio-serial port named dreer.sensors.
            args += listOf(
                "-chardev", "socket,id=sensors,path=${paths.sensorSocket.path},server=on,wait=off",
                "-device", "virtio-serial-pci",
                "-device", "virtserialport,chardev=sensors,name=dreer.sensors",
            )
        }
        args += listOf("-display", "none")
        return args
    }

    private fun machineArgs(config: VmConfig, accel: AccelMode): List<String> {
        val hw = accel == AccelMode.KVM || accel == AccelMode.AVF
        val accelArg = if (hw) "kvm" else "tcg,thread=multi"
        return when (config.arch) {
            Arch.ARM64 -> listOf("-M", "virt,gic-version=max", "-accel", accelArg, "-cpu", if (hw) "host" else "max")
            Arch.ARM -> when {
                config.apiLevel <= 3 -> listOf("-M", "versatilepb", "-accel", "tcg", "-cpu", "arm926")
                else -> listOf("-M", "virt", "-accel", "tcg", "-cpu", "cortex-a15")
            }
            Arch.X86, Arch.X86_64 -> listOf("-M", "q35", "-accel", "tcg,thread=multi", "-cpu", "max")
        }
    }

    private fun gpuArgs(mode: GpuMode): List<String> = when (mode) {
        GpuMode.SOFTWARE -> listOf("-device", "virtio-gpu-pci")
        GpuMode.VIRGL -> listOf("-device", "virtio-gpu-gl-pci")
        GpuMode.VIRTIO_VENUS -> listOf("-device", "virtio-gpu-gl-pci,venus=on,hostmem=256M,blob=on")
        GpuMode.GFXSTREAM -> listOf("-device", "virtio-gpu-rutabaga-pci,gfxstream-vulkan=on,cross-domain=on,hostmem=256M")
    }

    private fun kernelCmdline(config: VmConfig): String {
        val parts = mutableListOf("console=ttyAMA0", "androidboot.hardware=ranchu", "androidboot.dreer=1")
        if (config.root != RootMethod.NONE) parts += "androidboot.dreer.root=${config.root.name.lowercase()}"
        if (config.gapps) parts += "androidboot.dreer.gapps=1"
        return parts.joinToString(" ")
    }
}
