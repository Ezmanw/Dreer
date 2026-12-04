package dev.dreer.core

/** One guest version Dreer can run. */
data class GuestImage(val apiLevel: Int, val displayName: String)

/**
 * Lists every guest version Android 1 through 17.
 *
 * Names follow the "Android N" pattern. Codenames are left out until the
 * API numbering question in docs/ARCHITECTURE.md is settled.
 */
object ImageCatalog {
    val images: List<GuestImage> = (MIN_GUEST_API_LEVEL..MAX_GUEST_API_LEVEL).map { level ->
        GuestImage(apiLevel = level, displayName = "Android $level")
    }

    fun find(apiLevel: Int): GuestImage? = images.firstOrNull { it.apiLevel == apiLevel }
}
