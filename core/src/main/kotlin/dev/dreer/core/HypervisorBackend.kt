package dev.dreer.core

/** A running guest. Returned by [HypervisorBackend.start]. */
interface VmHandle {
    val id: String

    fun stop()
}

/** A VMM that can run a guest, such as QEMU or crosvm under AVF. */
interface HypervisorBackend {
    val id: String

    /** True when this backend can run on the current host (binary present, device node usable). */
    fun isAvailable(): Boolean

    /** True when this backend can run [config], ignoring host availability. */
    fun supports(config: VmConfig): Boolean

    fun start(config: VmConfig): VmHandle
}

/** Reports which acceleration modes the host offers. */
interface HostCapabilities {
    fun availableAccel(): Set<AccelMode>
}

/** Host probe that reports only TCG. Used until the native probe exists. */
class StubHostCapabilities(
    private val accel: Set<AccelMode> = setOf(AccelMode.TCG),
) : HostCapabilities {
    override fun availableAccel(): Set<AccelMode> = accel
}
