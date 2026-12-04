package dev.dreer.app

import android.app.Application
import dev.dreer.app.data.AppState
import dev.dreer.app.data.ImageDownloader
import dev.dreer.app.data.VmController

class DreerApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // Record crashes so the next launch can show what went wrong.
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching {
                java.io.File(filesDir, "crash.log").writeText(
                    "Thread ${t.name}\n" + android.util.Log.getStackTraceString(e)
                )
            }
            previous?.uncaughtException(t, e)
        }
        AppState.downloader = ImageDownloader(this)
        AppState.refreshInstalled()
        AppState.installBundled()
        AppState.refreshCatalog()
        AppState.controller = VmController(this, AppState.vmRepository)
    }
}
