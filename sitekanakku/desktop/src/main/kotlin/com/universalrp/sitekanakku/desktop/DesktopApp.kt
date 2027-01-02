package com.universalrp.sitekanakku.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun DesktopApp(controller: DesktopController) {
    DesktopTheme(controller.dark) {
        Surface(modifier = Modifier.fillMaxSize()) {
            Row(modifier = Modifier.fillMaxSize()) {
                DesktopRail(controller)
                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    when (controller.destination) {
                        DesktopDestination.DASHBOARD -> DesktopDashboardScreen(controller)
                        DesktopDestination.ATTENDANCE -> DesktopAttendanceScreen(controller)
                        DesktopDestination.CASH -> DesktopCashScreen(controller)
                        DesktopDestination.SITES -> DesktopSitesScreen(controller)
                        DesktopDestination.SETUP -> DesktopSetupScreen(controller)
                        DesktopDestination.SETTINGS -> DesktopSettingsScreen(controller)
                    }
                }
            }
        }
    }
}

@Composable
private fun DesktopRail(controller: DesktopController) {
    val items = listOf(
        DesktopDestination.DASHBOARD to ("Dashboard" to "டாஷ்போர்டு"),
        DesktopDestination.ATTENDANCE to ("Attendance" to "வருகை"),
        DesktopDestination.CASH to ("Advances & settlements" to "முன்பணம் & கணக்கு"),
        DesktopDestination.SITES to ("Sites & reports" to "சைட்கள் & அறிக்கைகள்"),
        DesktopDestination.SETUP to ("Setup" to "அமைப்பு"),
        DesktopDestination.SETTINGS to ("Settings & Backup" to "அமைப்புகள் & காப்பு"),
    )
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(
            modifier = Modifier.width(218.dp).padding(14.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("Site Ledger", style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Text(if (controller.tamil) "சைட் கணக்கு · டெஸ்க்டாப் 1.0" else "Desktop · 1.0 · offline",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            HorizontalDivider(modifier = Modifier.padding(vertical = 7.dp))
            items.forEach { (destination, labels) ->
                Button(
                    onClick = { controller.destination = destination },
                    modifier = Modifier.width(190.dp),
                    enabled = controller.destination != destination,
                ) {
                    Text(if (controller.tamil) labels.second else labels.first,
                        style = MaterialTheme.typography.labelLarge)
                }
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 7.dp))
            Text(desktopText(controller, "Local data", "உள்ளூர் தரவு"),
                style = MaterialTheme.typography.titleSmall)
            Text(controller.store.path,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            DesktopMessage(controller.error, error = true)
            DesktopMessage(controller.notice)
        }
    }
}
