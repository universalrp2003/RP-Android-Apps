package com.universalrp.sitekanakku.desktop

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import androidx.compose.ui.unit.dp
import kotlin.system.exitProcess

fun main() {
    val controller = DesktopController()
    application {
        Window(
            onCloseRequest = { exitProcess(0) },
            title = "Site Ledger — Desktop 1.0",
            state = rememberWindowState(width = 1400.dp, height = 1000.dp),
        ) {
            DesktopApp(controller)
        }
    }
}
