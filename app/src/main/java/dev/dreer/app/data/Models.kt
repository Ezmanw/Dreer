package dev.dreer.app.data

import java.io.File

data class VmGroup(val id: String, val name: String)

/** [androidApiLevel] holds the Android release number, 1..17. */
data class Vm(
    val id: String,
    val name: String,
    val androidApiLevel: Int,
    val gapps: Boolean,
    val root: Boolean,
    val groupId: String? = null,
    val running: Boolean = false,
    /** True from Start until the guest's screen first appears. */
    val booting: Boolean = false,
)

/** Market catalog entry. [apiLevel] is null where the API level is not yet published. */
data class AndroidRelease(
    val version: Int,
    val apiLevel: Int?,
    val codename: String?,
    val sizeMb: Int,
)

/** Placeholder sizes until a real image catalog exists. */
val AndroidReleases: List<AndroidRelease> = listOf(
    AndroidRelease(1, 1, null, 512),
    AndroidRelease(2, 5, "Eclair", 512),
    AndroidRelease(3, 11, "Honeycomb", 512),
    AndroidRelease(4, 14, "Ice Cream Sandwich", 512),
    AndroidRelease(5, 21, "Lollipop", 512),
    AndroidRelease(6, 23, "Marshmallow", 512),
    AndroidRelease(7, 24, "Nougat", 512),
    AndroidRelease(8, 26, "Oreo", 512),
    AndroidRelease(9, 28, "Pie", 512),
    AndroidRelease(10, 29, null, 512),
    AndroidRelease(11, 30, null, 512),
    AndroidRelease(12, 31, "Snow Cone", 512),
    AndroidRelease(13, 33, "Tiramisu", 512),
    AndroidRelease(14, 34, "Upside Down Cake", 512),
    AndroidRelease(15, 35, "Vanilla Ice Cream", 512),
    AndroidRelease(16, 36, "Baklava", 512),
    AndroidRelease(17, null, null, 512),
)

data class DreerSettings(
    val gpuAcceleration: Boolean = true,
    val cpuAcceleration: Boolean = false,
    val sensorPassthrough: Boolean = false,
    val defaultGapps: Boolean = true,
    val kernelRoot: Boolean = false,
)

/** True when the host exposes KVM. AVF (Android Virtualization Framework) is not probed yet. */
val kvmAvailable: Boolean = File("/dev/kvm").exists()
