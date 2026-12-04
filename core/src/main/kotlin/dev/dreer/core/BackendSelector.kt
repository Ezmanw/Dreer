package dev.dreer.core

/** The VMM to use for a guest and the acceleration it should request. */
data class BackendSelection(val backend: HypervisorBackend, val accel: AccelMode)

/**
 * Chooses a hypervisor backend and acceleration mode for a guest.
 *
 * Rules, applied in order:
 *
 * 1. Android 1-4 guests (ARMv5/ARMv6 era) always use QEMU TCG. These guests expect
 *    32-bit ARMv5TE or ARM11-class CPUs. Hardware virtualization exposes the host core
 *    to the guest, so it cannot present that CPU model. Many current ARM64 cores also
 *    lack AArch32 at EL0, so KVM or AVF cannot run these images at all. TCG translates
 *    the instructions in software. It is slow, but it is the only path that is correct.
 *
 * 2. Guests on API 8 and newer that are ARM64 prefer AVF when the host offers it. AVF
 *    (protected KVM via crosvm) is the platform-supported way to run guests on Android hosts.
 *
 * 3. Otherwise ARM64 guests on API 8 and newer use QEMU with KVM when the host offers it.
 *    KVM only accelerates a guest that matches the host architecture, so this rule is
 *    limited to ARM64 guests on an ARM64 host.
 *
 * 4. Everything else falls back to QEMU TCG. This covers ARM32 and x86 guests, guests
 *    between API 5 and 7, and hosts without KVM or AVF.
 */
class BackendSelector(
    private val qemu: HypervisorBackend,
    private val avf: HypervisorBackend,
    private val host: HostCapabilities,
) {
    fun select(config: VmConfig): BackendSelection {
        if (config.apiLevel <= TCG_ONLY_MAX_API) {
            return BackendSelection(qemu, AccelMode.TCG)
        }

        if (config.arch == Arch.ARM64 && config.apiLevel >= ACCEL_MIN_API) {
            val accel = host.availableAccel()
            if (AccelMode.AVF in accel && avf.isAvailable() && avf.supports(config)) {
                return BackendSelection(avf, AccelMode.AVF)
            }
            if (AccelMode.KVM in accel && qemu.isAvailable() && qemu.supports(config)) {
                return BackendSelection(qemu, AccelMode.KVM)
            }
        }

        return BackendSelection(qemu, AccelMode.TCG)
    }

    companion object {
        /** Guests at or below this API level are always TCG. */
        const val TCG_ONLY_MAX_API = 4

        /** Guests at or above this API level may use AVF or KVM. */
        const val ACCEL_MIN_API = 8
    }
}
