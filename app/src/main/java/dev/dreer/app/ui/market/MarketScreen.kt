package dev.dreer.app.ui.market

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.dreer.app.data.AndroidReleases
import dev.dreer.app.data.AppState

@Composable
fun MarketScreen() {
    val installed by AppState.installed.collectAsStateWithLifecycle()
    val ctx = androidx.compose.ui.platform.LocalContext.current

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Text(
                "Android releases",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        items(AndroidReleases, key = { it.version }) { release ->
            val isInstalled = release.version in installed
            ElevatedCard(Modifier.fillMaxWidth()) {
                ListItem(
                    headlineContent = {
                        Text("Android ${release.version}" + (release.codename?.let { " · $it" } ?: ""))
                    },
                    supportingContent = {
                        Text("API ${release.apiLevel ?: "TBA"} · ~${release.sizeMb} MB (placeholder)")
                    },
                    trailingContent = {
                        if (isInstalled) {
                            OutlinedButton(onClick = { AppState.downloader.delete(release.version); AppState.setInstalled(release.version, false) }) {
                                Text("Installed")
                            }
                        } else {
                            FilledTonalButton(onClick = {
                                Thread {
                                    val src = runCatching { AppState.downloader.fetchCatalog() }.getOrNull()
                                        ?.firstOrNull { it.version == release.version }
                                    val err = if (src == null) "No image source for Android ${release.version} yet"
                                    else AppState.downloader.download(src) {}
                                    if (err == null) AppState.setInstalled(release.version, true)
                                    else android.os.Handler(android.os.Looper.getMainLooper()).post {
                                        android.widget.Toast.makeText(ctx, err, android.widget.Toast.LENGTH_LONG).show()
                                    }
                                }.start()
                            }) {
                                Text("Download")
                            }
                        }
                    },
                )
            }
        }

        item {
            Spacer(Modifier.height(8.dp))
            Text(
                "Custom ROMs",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        item {
            ElevatedCard(Modifier.fillMaxWidth()) {
                CustomRomRow("LineageOS", "Community ROM (placeholder)")
                CustomRomRow("DerpFest", "Community ROM (placeholder)")
                CustomRomRow("Import your own", "Local image file (placeholder)")
            }
        }
    }
}

@Composable
private fun CustomRomRow(title: String, subtitle: String) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle) },
        trailingContent = {
            AssistChip(onClick = {}, enabled = false, label = { Text("Soon") })
        },
    )
}
