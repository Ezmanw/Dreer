package dev.dreer.core

/**
 * QEMU backend. Covers TCG for every guest and KVM for same-architecture guests.
 *
 * Stub: no QEMU binary is bundled yet, so [isAvailable] is false and [start] is not implemented.
 */
class QemuBackend : HypervisorBackend {
    override val id: String = "qemu"

    override fun isAvailable(): Boolean = false

    override fun supports(config: VmConfig): Boolean = true

    override fun start(config: VmConfig): VmHandle =
        TODO("QEMU launch is not implemented yet")
}
