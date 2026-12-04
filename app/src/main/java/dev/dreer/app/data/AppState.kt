package dev.dreer.app.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Process-wide state. Held here rather than in composables so it survives tab switches.
 * Swap these for real implementations once the :core engine is wired in.
 */
sealed interface DownloadState {
    data class Progress(val percent: Int) : DownloadState
    data class Failed(val message: String) : DownloadState
}

object AppState {
    val vmRepository: VmRepository = InMemoryVmRepository()

    /** Set by DreerApplication once a Context exists. */
    lateinit var controller: VmController
    lateinit var downloader: ImageDownloader

    private val _installed = MutableStateFlow<Set<Int>>(emptySet())
    val installed: StateFlow<Set<Int>> = _installed.asStateFlow()

    private val _settings = MutableStateFlow(DreerSettings(cpuAcceleration = kvmAvailable))
    val settings: StateFlow<DreerSettings> = _settings.asStateFlow()

    private val _downloads = MutableStateFlow<Map<Int, DownloadState>>(emptyMap())
    val downloads: StateFlow<Map<Int, DownloadState>> = _downloads.asStateFlow()

    /** Versions the catalog has an image for. Null while loading. */
    private val _available = MutableStateFlow<Set<Int>?>(null)
    val available: StateFlow<Set<Int>?> = _available.asStateFlow()

    private val _catalogError = MutableStateFlow<String?>(null)
    val catalogError: StateFlow<String?> = _catalogError.asStateFlow()

    private val pool = java.util.concurrent.Executors.newCachedThreadPool()

    /** Marks versions already on disk as installed (state is otherwise lost on restart). */
    fun refreshInstalled() {
        _installed.value = (1..17).filter { downloader.isInstalled(it) }.toSet()
    }

    /** Unpacks images shipped inside the APK on first launch, so no download is needed. */
    fun installBundled() {
        for (version in 1..17) {
            if (downloader.isInstalled(version) || !downloader.hasBundledImage(version)) continue
            _downloads.update { it + (version to DownloadState.Progress(0)) }
            pool.execute {
                val err = downloader.installFromAssets(version) { p ->
                    _downloads.update { it + (version to DownloadState.Progress(p)) }
                }
                if (err == null) {
                    _downloads.update { it - version }
                    setInstalled(version, true)
                } else {
                    _downloads.update { it + (version to DownloadState.Failed(err)) }
                }
            }
        }
    }

    fun refreshCatalog() {
        _catalogError.value = null
        pool.execute {
            runCatching { downloader.fetchCatalog() }
                .onSuccess { list -> _available.value = list.map { it.version }.toSet() }
                .onFailure {
                    _available.value = emptySet()
                    _catalogError.value = "Can't reach the image catalog: ${it.message ?: "network error"}"
                }
        }
    }

    fun startDownload(version: Int) {
        if (_downloads.value[version] is DownloadState.Progress) return
        _downloads.update { it + (version to DownloadState.Progress(0)) }
        pool.execute {
            val err = runCatching {
                val src = downloader.fetchCatalog().firstOrNull { it.version == version }
                    ?: return@runCatching "No image for Android $version yet"
                downloader.download(src) { p -> _downloads.update { it + (version to DownloadState.Progress(p)) } }
            }.getOrElse { it.message ?: "Download failed" }
            if (err == null) {
                _downloads.update { it - version }
                setInstalled(version, true)
            } else {
                _downloads.update { it + (version to DownloadState.Failed(err)) }
            }
        }
    }

    fun setInstalled(version: Int, isInstalled: Boolean) {
        _installed.update { if (isInstalled) it + version else it - version }
    }

    fun updateSettings(transform: (DreerSettings) -> DreerSettings) {
        _settings.update(transform)
    }
}
