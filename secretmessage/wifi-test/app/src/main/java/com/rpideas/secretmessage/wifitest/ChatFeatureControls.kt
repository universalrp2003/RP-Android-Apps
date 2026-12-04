package com.rpideas.secretmessage.wifitest

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rpideas.secretmessage.preview.ui.Accent
import com.rpideas.secretmessage.preview.ui.Muted

/** Local controls, not claims about the peer's settings. */
@Composable
internal fun ChatFeatureControls(files: Boolean, calls: Boolean, sound: Boolean, screenshots: Boolean,
                                 onFiles: (Boolean) -> Unit, onCalls: (Boolean) -> Unit, onSound: (Boolean) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            FeatureSwitch(Icons.Default.AttachFile, tr("File and voice message transfers"), files, onFiles)
            FeatureSwitch(Icons.Default.Call, tr("Voice calls"), calls, onCalls)
            FeatureSwitch(Icons.Default.VolumeUp, tr("Chat message sound"), sound, onSound)
        }
        if (screenshots) Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.PhotoCamera, contentDescription = null, tint = Accent)
            Text(tr("Screenshots allowed on this phone"), color = Muted, fontSize = 11.sp, modifier = Modifier.padding(start = 5.dp))
        }
    }
}

@Composable
private fun FeatureSwitch(icon: ImageVector, label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = Accent)
        Switch(checked = checked, onCheckedChange = onChange, modifier = Modifier.semantics { contentDescription = label })
    }
}
