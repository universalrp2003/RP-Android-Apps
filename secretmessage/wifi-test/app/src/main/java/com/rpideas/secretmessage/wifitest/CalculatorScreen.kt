package com.rpideas.secretmessage.wifitest

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** No secret prompt: PIN followed by equals unlocks; other input remains a working calculator. */
@Composable
internal fun CalculatorScreen(onUnlock: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val math = remember { CalculatorMath() }
    var display by remember { mutableStateOf("0") }
    var checking by remember { mutableStateOf(false) }
    val rows = listOf(listOf("AC", "⌫", "÷", "×"), listOf("7", "8", "9", "−"),
        listOf("4", "5", "6", "+"), listOf("1", "2", "3", "="), listOf("0", "."))
    BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF20242A)).safeDrawingPadding()) {
        // Fit five key rows above Android's navigation bar; on very short screens allow scrolling.
        val keyHeight = ((maxHeight - 122.dp) / 5).coerceIn(48.dp, 66.dp)
        val topSpace = (maxHeight - 122.dp - keyHeight * 5).coerceAtLeast(0.dp)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.Bottom) {
            Spacer(Modifier.height(topSpace))
            Text(display, modifier = Modifier.fillMaxWidth().padding(12.dp).semantics { contentDescription = "Result $display" }, color = Color.White,
                fontSize = 38.sp, textAlign = TextAlign.End, maxLines = 2)
            rows.forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    row.forEach { key ->
                        Button(enabled = !checking, onClick = {
                            val pin = math.plainDigits
                            if (key == "=" && pin != null && CalculatorMode.validPin(pin)) {
                                checking = true
                                scope.launch {
                                    val matches = withContext(Dispatchers.Default) { CalculatorMode.verify(context, pin) }
                                    // Throttle attempts without announcing whether an entered number was a PIN.
                                    if (!matches) delay(500)
                                    if (matches) onUnlock() else { math.key("="); display = math.display }
                                    checking = false
                                }
                            } else { math.key(key); display = math.display }
                        }, modifier = Modifier.weight(1f).height(keyHeight).padding(vertical = 3.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = if (key in listOf("+", "−", "×", "÷", "=")) Color(0xFFFF9B36) else Color(0xFF454D57))) {
                            Text(key, fontSize = 22.sp, color = Color.White)
                        }
                    }
                }
            }
        }
    }
}
