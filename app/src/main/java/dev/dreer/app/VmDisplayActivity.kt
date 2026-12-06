package dev.dreer.app

import android.app.PictureInPictureParams
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.delay
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import dev.dreer.app.display.VncClient
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.dreer.app.data.AppState
import dev.dreer.app.ui.theme.DreerTheme

/** Shows the guest screen via VNC and enters picture-in-picture when the user leaves. */
class VmDisplayActivity : ComponentActivity() {
    private val frames = MutableStateFlow<Bitmap?>(null)
    private var vnc: VncClient? = null

    override fun onDestroy() {
        vnc?.stop()
        super.onDestroy()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val vmId = intent.getStringExtra(EXTRA_VM_ID)
        val vmName = vmId?.let { AppState.vmRepository.getVm(it)?.name } ?: "No VM selected"
        if (vmId != null) {
            vnc = VncClient(File(filesDir, "vms/$vmName/display.vnc")) {
                if (frames.value == null) AppState.controller.markBooted(vmId)
                frames.value = it
            }.also { it.start() }
        }
        if (intent.getBooleanExtra(EXTRA_START_IN_PIP, false)) {
            window.decorView.post { enterPip() }
        }
        setContent {
            DreerTheme {
                Surface(Modifier.fillMaxSize()) {
                    val frame by frames.collectAsState()
                    val bmp = frame
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        if (bmp == null) {
                            var seconds by remember { mutableIntStateOf(0) }
                            var diag by remember { mutableStateOf("") }
                            LaunchedEffect(Unit) {
                                while (true) {
                                    delay(1000); seconds++
                                    if (seconds % 3 == 0) {
                                        val vm = vmId?.let { AppState.vmRepository.getVm(it) }
                                        diag = withContext(Dispatchers.IO) {
                                            (vm?.let { AppState.controller.diagnostics(it) } ?: "") +
                                                (vnc?.lastError?.let { "\nDisplay: $it" } ?: "")
                                        }
                                    }
                                }
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
                                CircularProgressIndicator()
                                Text("Starting $vmName", modifier = Modifier.padding(top = 16.dp), style = MaterialTheme.typography.titleMedium)
                                Text("%d:%02d".format(seconds / 60, seconds % 60), style = MaterialTheme.typography.headlineSmall)
                                Text(
                                    AppState.controller.accelLabel(),
                                    modifier = Modifier.padding(top = 8.dp),
                                    style = MaterialTheme.typography.bodySmall,
                                    textAlign = TextAlign.Center,
                                )
                                Text(
                                    "Dreer " + packageManager.getPackageInfo(packageName, 0).versionName,
                                    modifier = Modifier.padding(top = 8.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                )
                                if (diag.isNotEmpty()) Text(
                                    diag,
                                    modifier = Modifier.padding(top = 16.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                )
                            }
                        } else {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = vmName,
                                modifier = Modifier.fillMaxSize().pointerInput(bmp.width, bmp.height) {
                                    awaitEachGesture {
                                        val down = awaitFirstDown()
                                        fun send(p: androidx.compose.ui.geometry.Offset, b: Int) = vnc?.pointer(
                                            (p.x / size.width * bmp.width).toInt().coerceIn(0, bmp.width - 1),
                                            (p.y / size.height * bmp.height).toInt().coerceIn(0, bmp.height - 1), b)
                                        send(down.position, 1)
                                        do {
                                            val ev = awaitPointerEvent()
                                            ev.changes.forEach { it.consume(); send(it.position, if (it.pressed) 1 else 0) }
                                        } while (ev.changes.any { it.pressed })
                                    }
                                },
                            )
                        }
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
