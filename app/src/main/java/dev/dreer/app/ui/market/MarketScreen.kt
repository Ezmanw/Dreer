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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.dreer.app.data.AndroidReleases
import dev.dreer.app.data.AppState
import dev.dreer.app.data.DownloadState

@Composable
fun MarketScreen() {
    val installed by AppState.installed.collectAsStateWithLifecycle()
    val downloads by AppState.downloads.collectAsStateWithLifecycle()
    val available by AppState.available.collectAsStateWithLifecycle()
    val catalogError by AppState.catalogError.collectAsStateWithLifecycle()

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
        catalogError?.let { msg ->
            item {
                ElevatedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text(msg, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = { AppState.refreshCatalog() }) { Text("Retry") }
                    }
                }
            }
        }
        items(AndroidReleases, key = { it.version }) { release ->
            val isInstalled = release.version in installed
            val state = downloads[release.version]
            val hasImage = available?.contains(release.version) == true
            ElevatedCard(Modifier.fillMaxWidth()) {
                Column {
                    ListItem(
                        headlineContent = {
                            Text("Android ${release.version}" + (release.codename?.let { " · $it" } ?: ""))
                        },
                        supportingContent = {
                            Text(
                                when {
                                    state is DownloadState.Progress -> "Downloading… ${state.percent}%"
                                    state is DownloadState.Failed -> state.message
                                    isInstalled -> "Downloaded"
                                    available == null -> "Checking…"
                                    hasImage -> "API ${release.apiLevel ?: "TBA"} · large download, use Wi-Fi"
                                    else -> "API ${release.apiLevel ?: "TBA"} · no image available yet"
                                },
                                color = if (state is DownloadState.Failed) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                        trailingContent = {
                            when {
                                state is DownloadState.Progress -> Text("${state.percent}%")
                                isInstalled -> OutlinedButton(onClick = {
                                    AppState.downloader.delete(release.version)
                                    AppState.setInstalled(release.version, false)
                                }) { Text("Delete") }
                                state is DownloadState.Failed -> FilledTonalButton(onClick = { AppState.startDownload(release.version) }) { Text("Retry") }
                                else -> FilledTonalButton(
                                    enabled = hasImage,
                                    onClick = { AppState.startDownload(release.version) },
                                ) { Text(if (hasImage) "Download" else "Soon") }
                            }
                        },
                    )
                    if (state is DownloadState.Progress) {
                        LinearProgressIndicator(
                            progress = { state.percent / 100f },
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                }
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
