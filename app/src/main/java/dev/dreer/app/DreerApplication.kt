package dev.dreer.app

import android.app.Application
import dev.dreer.app.data.AppState
import dev.dreer.app.data.ImageDownloader
import dev.dreer.app.data.VmController

class DreerApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        AppState.downloader = ImageDownloader(this)
        AppState.refreshInstalled()
        AppState.installBundled()
        AppState.refreshCatalog()
        AppState.controller = VmController(this, AppState.vmRepository)
    }
}
