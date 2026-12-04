package dev.dreer.core

/** Custom ROM families Dreer knows how to repackage. */
enum class RomFlavor { LINEAGEOS, DERPFEST, GENERIC_AOSP }

/** Input to a ROM build: either a raw system image or a ROM zip. */
sealed interface RomSource {
    data class SystemImage(val path: String) : RomSource

    data class RomZip(val path: String) : RomSource
}

/** A GApps package to install into the image. */
data class GappsPackage(val name: String, val path: String)

data class RomBuildRequest(
    val source: RomSource,
    val flavor: RomFlavor,
    val outputPath: String,
    val gapps: GappsPackage? = null,
    val root: RootMethod = RootMethod.NONE,
    /**
     * True when the guest kernel already carries KernelSU support.
     * KernelSU needs this, while Magisk patches the boot image and does not.
     */
    val kernelRootSupport: Boolean = false,
)

sealed interface RomBuildResult {
    data class Success(
        val outputPath: String,
        val gappsApplied: Boolean,
        val root: RootMethod,
    ) : RomBuildResult

    data class Failure(val reason: String) : RomBuildResult
}

/** Turns a ROM source into a bootable Dreer guest image. */
interface RomBuilder {
    /** Imports the source, applies GApps, injects root and writes the image to [RomBuildRequest.outputPath]. */
    fun build(request: RomBuildRequest): RomBuildResult
}

/** Stub builder. It validates the request and then reports that building is not implemented. */
class StubRomBuilder : RomBuilder {
    override fun build(request: RomBuildRequest): RomBuildResult {
        if (request.root == RootMethod.KERNELSU && !request.kernelRootSupport) {
            return RomBuildResult.Failure("KernelSU requires a kernel with root support")
        }
        return RomBuildResult.Failure("RomBuilder is not implemented yet")
    }
}
