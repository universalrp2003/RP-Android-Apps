package com.universalrp.pulseeq.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text as PlainText
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.universalrp.pulseeq.audio.SavedCurves

/**
 * Asks for the name under which the curve on screen is saved. The box already holds a free
 * "My curve N" name, so on a TV remote one press on Save is enough. [onSave] returns null when the
 * curve was saved (the caller then closes the dialog) or the reason it was not, which is shown here.
 */
@Composable
fun SaveCurveDialog(
    suggested: String,
    onSave: (String) -> String?,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(suggested) }
    var problem by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceC,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        title = { Text("Save this curve") },
        text = {
            Column {
                Text(
                    "Name for this curve",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { typed ->
                        name = typed.take(SavedCurves.MAX_NAME_LENGTH)
                        problem = null
                    },
                    isError = problem != null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { problem = onSave(name) }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedBorderColor = Cyan,
                        unfocusedBorderColor = OutlineC,
                        cursorColor = Cyan,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                problem?.let { reason ->
                    Spacer(Modifier.height(6.dp))
                    Text(reason, style = MaterialTheme.typography.bodySmall, color = Danger)
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "The 20 faders and the preamp are saved. A saved curve that already has this name is replaced.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { problem = onSave(name) }) {
                Text("Save", color = Cyan, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextSecondary)
            }
        },
    )
}

/** Deleting cannot be undone, so it asks once and shows the name that will go. */
@Composable
fun DeleteCurveDialog(
    name: String,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceC,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        title = { Text("Delete this saved curve?") },
        // The name is the user's own text; it is shown as typed, not translated.
        text = {
            PlainText(
                name,
                style = MaterialTheme.typography.bodyLarge,
                color = TextPrimary,
                fontWeight = FontWeight.SemiBold,
            )
        },
        confirmButton = {
            TextButton(onClick = onDelete) {
                Text("Delete", color = Danger, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextSecondary)
            }
        },
    )
}
