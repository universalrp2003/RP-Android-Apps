package com.universalrp.sitekanakku

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repository = LedgerRepository(File(filesDir, "sitekanakku-ledger.json"))
        setContent {
            SiteKanakkuApp(repository)
        }
    }
}

enum class Tab {
    TODAY,
    SETTLEMENT,
    SITES,
    SETUP,
    SETTINGS,
}

@Composable
fun SiteKanakkuApp(repository: LedgerRepository) {
    var data by remember { mutableStateOf(repository.read()) }
    var tab by remember { mutableStateOf(Tab.TODAY) }
    val onDataChange: (LedgerData) -> Unit = { next ->
        repository.write(next)
        data = next
    }
    MaterialTheme(
        colorScheme = if (data.settings.darkTheme) darkColorScheme() else lightColorScheme(),
    ) {
        Scaffold(
            bottomBar = {
                NavigationBar {
                    Tab.values().forEach { item ->
                        NavigationBarItem(
                            selected = tab == item,
                            onClick = { tab = item },
                            icon = { Text("•") },
                            label = { Text(L10n.get(data.settings.language, item.labelKey())) },
                        )
                    }
                }
            },
        ) { innerPadding ->
            Box(Modifier.fillMaxSize().padding(innerPadding)) {
                when (tab) {
                    Tab.TODAY -> DailyEntryScreen(data, onDataChange)
                    Tab.SETTLEMENT -> SettlementScreen(data, onDataChange)
                    Tab.SITES -> SitesScreen(data, onDataChange)
                    Tab.SETUP -> SetupScreen(data, onDataChange)
                    Tab.SETTINGS -> SettingsScreen(data, onDataChange)
                }
            }
        }
    }
}

private fun Tab.labelKey(): String = when (this) {
    Tab.TODAY -> "dailyEntry"
    Tab.SETTLEMENT -> "settlementTab"
    Tab.SITES -> "sites"
    Tab.SETUP -> "setup"
    Tab.SETTINGS -> "settings"
}
