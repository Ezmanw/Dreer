package dev.dreer.core

/** How guest graphics calls reach the host GPU. */
enum class GpuMode {
    /** Vulkan over virtio (Venus native-context path). Needs a host Vulkan driver. */
    VIRTIO_VENUS,

    /** Google's gfxstream protocol for GLES and Vulkan guests. */
    GFXSTREAM,

    /** virglrenderer translating GL 2.x/3.x calls onto host OpenGL. */
    VIRGL,

    /** No host GPU use. Guest uses a CPU rasterizer. */
    SOFTWARE,
}

/**
 * Picks a [GpuMode] from the guest Android version.
 *
 * Older guests only speak fixed-function or early GLES, so the host GPU path gains little
 * and a CPU rasterizer is the safe default. Newer guests expect GLES 3 and Vulkan, which
 * VIRGL cannot fully provide, so they move to gfxstream and then Venus.
 *
 * The thresholds are keyed to [VmConfig.apiLevel] and are provisional until the
 * API numbering question in docs/ARCHITECTURE.md is settled.
 */
object GpuModeSelector {
    private const val SOFTWARE_MAX_API = 4
    private const val VIRGL_MAX_API = 9
    private const val GFXSTREAM_MAX_API = 13

    fun forApiLevel(apiLevel: Int): GpuMode = when {
        apiLevel <= SOFTWARE_MAX_API -> GpuMode.SOFTWARE
        apiLevel <= VIRGL_MAX_API -> GpuMode.VIRGL
        apiLevel <= GFXSTREAM_MAX_API -> GpuMode.GFXSTREAM
        else -> GpuMode.VIRTIO_VENUS
    }
}
