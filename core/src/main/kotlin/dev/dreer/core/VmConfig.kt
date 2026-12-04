package dev.dreer.core

/** Lowest guest Android version Dreer accepts. See docs/ARCHITECTURE.md, "Open questions". */
const val MIN_GUEST_API_LEVEL = 2

/** Highest guest Android version Dreer accepts. See docs/ARCHITECTURE.md, "Open questions". */
const val MAX_GUEST_API_LEVEL = 17

/** CPU architectures a guest can be built for. */
enum class Arch { ARM, ARM64, X86, X86_64 }

/** Root solution injected into a guest image. */
enum class RootMethod { NONE, MAGISK, KERNELSU }

/**
 * Describes one guest VM.
 *
 * [apiLevel] is the Android version number Dreer uses for guest selection, not necessarily the AOSP API level.
 * [gpuMode] defaults to the value chosen for [apiLevel] by [GpuModeSelector].
 */
data class VmConfig(
    val name: String,
    val apiLevel: Int,
    val arch: Arch,
    val cpuCores: Int,
    val ramMb: Int,
    val diskGb: Int,
    val gapps: Boolean = false,
    val root: RootMethod = RootMethod.NONE,
    val gpuMode: GpuMode = GpuModeSelector.forApiLevel(apiLevel),
    val sensorPassthrough: Set<SensorKind> = emptySet(),
) {
    init {
        require(name.isNotBlank()) { "VM name must not be blank" }
        require(apiLevel in MIN_GUEST_API_LEVEL..MAX_GUEST_API_LEVEL) {
            "apiLevel $apiLevel is outside $MIN_GUEST_API_LEVEL..$MAX_GUEST_API_LEVEL"
        }
        require(cpuCores >= 1) { "cpuCores must be at least 1" }
        require(ramMb >= 128) { "ramMb must be at least 128" }
        require(diskGb >= 1) { "diskGb must be at least 1" }
    }
}
