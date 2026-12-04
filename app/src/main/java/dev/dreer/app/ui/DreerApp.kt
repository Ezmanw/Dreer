package dev.dreer.app.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import dev.dreer.app.R
import dev.dreer.app.ui.market.MarketScreen
import dev.dreer.app.ui.settings.SettingsScreen
import dev.dreer.app.ui.vms.VmsScreen

enum class Tab(@StringRes val label: Int, val icon: ImageVector) {
    VMS(R.string.tab_vms, Icons.Filled.Computer),
    MARKET(R.string.tab_market, Icons.Filled.Storefront),
    SETTINGS(R.string.tab_settings, Icons.Filled.Settings),
}

@Composable
fun DreerApp() {
    var tab by rememberSaveable { mutableStateOf(Tab.VMS) }

    Scaffold(
        bottomBar = {
            NavigationBar {
                Tab.entries.forEach { item ->
                    NavigationBarItem(
                        selected = tab == item,
                        onClick = { tab = item },
                        icon = { Icon(item.icon, contentDescription = null) },
                        label = { Text(stringResource(item.label)) },
                    )
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (tab) {
                Tab.VMS -> VmsScreen()
                Tab.MARKET -> MarketScreen()
                Tab.SETTINGS -> SettingsScreen()
            }
        }
    }
}
