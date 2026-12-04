package dev.dreer.app.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Process-wide state. Held here rather than in composables so it survives tab switches.
 * Swap these for real implementations once the :core engine is wired in.
 */
object AppState {
    val vmRepository: VmRepository = InMemoryVmRepository()

    /** Set by DreerApplication once a Context exists. */
    lateinit var controller: VmController
    lateinit var downloader: ImageDownloader

    private val _installed = MutableStateFlow<Set<Int>>(emptySet())
    val installed: StateFlow<Set<Int>> = _installed.asStateFlow()

    private val _settings = MutableStateFlow(DreerSettings(cpuAcceleration = kvmAvailable))
    val settings: StateFlow<DreerSettings> = _settings.asStateFlow()

    fun setInstalled(version: Int, isInstalled: Boolean) {
        _installed.update { if (isInstalled) it + version else it - version }
    }

    fun updateSettings(transform: (DreerSettings) -> DreerSettings) {
        _settings.update(transform)
    }
}
