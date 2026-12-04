package dev.dreer.app

import android.app.PictureInPictureParams
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.dreer.app.data.AppState
import dev.dreer.app.ui.theme.DreerTheme

/** Stub VM display. Shows a placeholder surface and enters picture-in-picture when the user leaves. */
class VmDisplayActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val vmId = intent.getStringExtra(EXTRA_VM_ID)
        val vmName = vmId?.let { AppState.vmRepository.getVm(it)?.name } ?: "No VM selected"
        if (intent.getBooleanExtra(EXTRA_START_IN_PIP, false)) {
            window.decorView.post { enterPip() }
        }
        setContent {
            DreerTheme {
                Surface(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("Display surface placeholder: $vmName")
                    }
                }
            }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        enterPip()
    }

    private fun enterPip() {
        if (isInPictureInPictureMode) return
        if (!packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) return
        enterPictureInPictureMode(PictureInPictureParams.Builder().build())
    }

    companion object {
        const val EXTRA_VM_ID = "dev.dreer.app.extra.VM_ID"
        const val EXTRA_START_IN_PIP = "dev.dreer.app.extra.START_IN_PIP"
    }
}
