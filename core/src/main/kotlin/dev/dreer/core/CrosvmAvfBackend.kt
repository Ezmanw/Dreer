package dev.dreer.core

/**
 * AVF backend that runs guests through crosvm on protected KVM.
 *
 * Only ARM64 guests on API 8 and newer are supported, matching [BackendSelector].
 * Stub: [isAvailable] is false and [start] is not implemented.
 */
class CrosvmAvfBackend : HypervisorBackend {
    override val id: String = "crosvm-avf"

    override fun isAvailable(): Boolean = false

    override fun supports(config: VmConfig): Boolean =
        config.arch == Arch.ARM64 && config.apiLevel >= BackendSelector.ACCEL_MIN_API

    override fun start(config: VmConfig): VmHandle =
        TODO("crosvm/AVF launch is not implemented yet")
}
