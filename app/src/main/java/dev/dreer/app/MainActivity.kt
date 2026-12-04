package dev.dreer.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.verticalScroll
import dev.dreer.app.ui.DreerApp
import dev.dreer.app.ui.theme.DreerTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val crashFile = java.io.File(filesDir, "crash.log")
        setContent {
            DreerTheme {
                val crashState = androidx.compose.runtime.remember {
                    androidx.compose.runtime.mutableStateOf<String?>(crashFile.takeIf { it.exists() }?.readText())
                }
                DreerApp()
                crashState.value?.let { text ->
                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = { crashFile.delete(); crashState.value = null },
                        title = { androidx.compose.material3.Text("Dreer crashed last time") },
                        text = {
                            androidx.compose.material3.Text(
                                text.take(1500),
                                style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                                modifier = androidx.compose.ui.Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()),
                            )
                        },
                        confirmButton = {
                            androidx.compose.material3.TextButton(onClick = {
                                val cm = getSystemService(android.content.ClipboardManager::class.java)
                                cm.setPrimaryClip(android.content.ClipData.newPlainText("crash", text))
                            }) { androidx.compose.material3.Text("Copy") }
                        },
                        dismissButton = {
                            androidx.compose.material3.TextButton(onClick = { crashFile.delete(); crashState.value = null }) {
                                androidx.compose.material3.Text("Dismiss")
                            }
                        },
                    )
                }
            }
        }
    }
}
