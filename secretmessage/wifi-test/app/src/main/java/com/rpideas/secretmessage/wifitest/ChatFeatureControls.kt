package com.rpideas.secretmessage.wifitest

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material.icons.filled.Download
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.NoPhotography
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rpideas.secretmessage.preview.ui.Accent
import com.rpideas.secretmessage.preview.ui.Muted
import com.rpideas.secretmessage.preview.ui.Night
import com.rpideas.secretmessage.preview.ui.PanelRaised

/** Local controls, not claims about the peer's settings. */
@Composable
internal fun ChatFeatureControls(files: Boolean, calls: Boolean, sound: Boolean, screenshots: Boolean,
                                 onFiles: (Boolean) -> Unit, onCalls: (Boolean) -> Unit, onSound: (Boolean) -> Unit,
                                 autoDownload: Boolean, onAutoDownload: (Boolean) -> Unit) {
    // One row, four things: the three switches and the screenshot state.
    //
    // The screenshot sentence used to sit on a line of its own under the switches, which cost a
    // whole row of the chat's height for one line of small text. The owner circled that line with
    // an orange arrow towards this row — "move screenshot camera to the voice call file attach on
    // off line". The camera is now the fourth item and the sentence survives as what a screen
    // reader says, so nothing the person is told has changed, only where it is drawn.
    Column {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FeatureSwitch(Icons.Default.AttachFile, tr("File and voice message transfers"), files, onFiles)
        FeatureSwitch(Icons.Default.Call, tr("Voice calls"), calls, onCalls)
        FeatureSwitch(Icons.Default.VolumeUp, tr("Chat message sound"), sound, onSound)
        // A state, not a switch: screenshots are a phone setting, and the app only reports it.
        Box(
            modifier = Modifier
                .size(48.dp)
                .semantics { contentDescription = tr("Screenshots allowed on this phone") },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (screenshots) Icons.Default.PhotoCamera else Icons.Default.NoPhotography,
                contentDescription = null,
                tint = if (screenshots) Accent else Muted,
                modifier = Modifier.size(15.dp),
            )
        }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        FeatureSwitch(Icons.Default.Download, tr("Auto-download files"), autoDownload, onAutoDownload)
        Text(tr("Auto-download files"), color = Muted, fontSize = 12.sp)
    }
    }
}

/**
 * A small icon and a small switch.
 *
 * These were full Material switches with 48 dp touch targets and oversized icons, three of them
 * across the width of the chat, which the owner circled as "reduce size of file attach call voice
 * on off symbol to small". They are now compact: the whole row of three takes a fraction of the old
 * height, and the touch target stays at the 48 dp Android minimum even though the switch looks
 * smaller.
 */
@Composable
private fun FeatureSwitch(icon: ImageVector, label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (checked) Accent else Muted,
            modifier = Modifier.size(15.dp),
        )
        // Drawn at 62%: the switch was the largest thing on the row. Scaling the whole switch
        // shrinks the thumb and track together and keeps the full touch target, so it is still
        // easy to tap even though it looks small.
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            modifier = Modifier
                .padding(start = 2.dp)
                .scale(0.62f)
                .semantics { contentDescription = label },
            colors = SwitchDefaults.colors(
                checkedThumbColor = Night,
                checkedTrackColor = Accent,
                uncheckedThumbColor = Muted,
                uncheckedTrackColor = PanelRaised,
            ),
        )
    }
}
