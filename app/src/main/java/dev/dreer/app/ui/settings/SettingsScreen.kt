package dev.dreer.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.dreer.app.BuildConfig
import dev.dreer.app.data.AppState
import dev.dreer.app.data.kvmAvailable
import dev.dreer.app.ui.ToggleItem

@Composable
fun SettingsScreen() {
    val s by AppState.settings.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            SettingsCard("Acceleration") {
                ToggleItem(
                    title = "GPU acceleration",
                    subtitle = "Render VM display on the host GPU",
                    checked = s.gpuAcceleration,
                ) { v -> AppState.updateSettings { it.copy(gpuAcceleration = v) } }
                ToggleItem(
                    title = "CPU acceleration (KVM / AVF)",
                    subtitle = if (kvmAvailable) "KVM detected on this device" else "KVM not detected on this device",
                    checked = s.cpuAcceleration,
                ) { v -> AppState.updateSettings { it.copy(cpuAcceleration = v) } }
            }
        }
        item {
            SettingsCard("Devices") {
                ToggleItem(
                    title = "Sensor passthrough",
                    subtitle = "Expose host sensors to the guest",
                    checked = s.sensorPassthrough,
                ) { v -> AppState.updateSettings { it.copy(sensorPassthrough = v) } }
            }
        }
        item {
            SettingsCard("Guest defaults") {
                ToggleItem(
                    title = "Default GApps",
                    subtitle = "Preselect Google Apps for new VMs",
                    checked = s.defaultGapps,
                ) { v -> AppState.updateSettings { it.copy(defaultGapps = v) } }
                ToggleItem(
                    title = "Root / kernel root",
                    subtitle = "Allow root access inside guests",
                    checked = s.kernelRoot,
                ) { v -> AppState.updateSettings { it.copy(kernelRoot = v) } }
            }
        }
        item {
            SettingsCard("About") {
                ListItem(
                    headlineContent = { Text("Dreer") },
                    supportingContent = { Text("Universal Android VM manager") },
                )
                ListItem(
                    headlineContent = { Text("Version") },
                    supportingContent = { Text(BuildConfig.VERSION_NAME) },
                )
            }
        }
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    ElevatedCard(Modifier.fillMaxWidth()) {
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp),
        )
        content()
    }
}
