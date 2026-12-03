package com.rpideas.secretmessage.wifitest

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rpideas.secretmessage.preview.ui.Ink
import com.rpideas.secretmessage.preview.ui.Muted
import com.rpideas.secretmessage.preview.ui.Panel
import com.rpideas.secretmessage.preview.ui.PanelRaised

/** The one current transfer is temporary, not persistent conversation history. */
@Composable
internal fun InlineVoiceMessage(session: LanChatSession, controller: AttachmentUiController, onSave: (String) -> Unit) {
    val incoming = controller.canSave()
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (incoming) Arrangement.Start else Arrangement.End) {
        Column(Modifier.widthIn(max = 300.dp).clip(RoundedCornerShape(16.dp))
            .background(if (incoming) Panel else PanelRaised).padding(horizontal = 12.dp, vertical = 9.dp)) {
            Text(tr(if (incoming) "Voice message received." else "Voice message sent."), color = Ink, fontSize = 14.sp)
            if (incoming) {
                if (controller.playableVoice() != null) VoiceNotePlayer(session, controller)
                else Text(tr("Voice message is unavailable."), color = Muted, fontSize = 11.sp)
                Text(tr("Saving creates a copy outside this app; it will remain after the chat ends."), color = Muted, fontSize = 11.sp)
                TextButton(onClick = { onSave("voice-note.m4a") }) { Text(tr("Save file")) }
            }
            Text(tr("One voice message at a time. Tap Done to remove it and receive another."), color = Muted, fontSize = 11.sp)
            TextButton(onClick = { controller.done() }) { Text(tr("Done")) }
        }
    }
}
