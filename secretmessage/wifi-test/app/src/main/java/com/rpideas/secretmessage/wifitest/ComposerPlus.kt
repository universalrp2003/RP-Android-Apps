package com.rpideas.secretmessage.wifitest

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rpideas.secretmessage.preview.ui.Accent
import com.rpideas.secretmessage.preview.ui.Ink
import com.rpideas.secretmessage.preview.ui.Night
import com.rpideas.secretmessage.preview.ui.PanelRaised

/**
 * The one "+" at the bottom right of the composer: a file, or a voice message.
 *
 * The owner asked for this twice and gave the layout: *"Move the file attach + to bottom right
 * corner in chat window, also remove mic and include it in + inside record and send."* Before this,
 * the attach button sat in a row above the messages on the left and the microphone sat beside Send,
 * so two of the four things a chat can send were in different corners of the screen.
 *
 * The menu is a small panel that opens *above* the "+" (so a thumb never covers it) with two rows:
 * File, which opens Android's document picker, and Voice, which shows the hold-to-record row. The
 * recording gesture is unchanged — hold, speak, release to send — it simply starts from here.
 */
@Composable
internal fun ComposerPlus(
    session: LanChatSession,
    controller: AttachmentUiController?,
    peerPin: String?,
    onChooseFile: (String?) -> Unit,
) {
    var open by remember(peerPin) { mutableStateOf(false) }
    var recording by remember(peerPin) { mutableStateOf(false) }
    val features by session.features.choices.collectAsState()
    Box {
        // A plain Column: this is drawn inside the composer's Row, which already places it at the
        // right end, so there is nothing to align against here.
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (open) {
                // Voice is a mode, not a one-shot action: while it is on the hold-to-record row is
                // shown, and tapping it again puts the menu away with the recorder closed.
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(PanelRaised)
                        .clickable {
                            recording = !recording
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(tr(if (recording) "Close voice" else "🎤 Voice · hold to record"),
                        color = Ink, fontSize = 12.sp)
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(PanelRaised)
                        .clickable(enabled = features.files) {
                            open = false
                            recording = false
                            onChooseFile(peerPin)
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(tr("📎 File"), color = if (features.files) Ink else Ink.copy(alpha = 0.4f), fontSize = 12.sp)
                }
                if (recording) {
                    // The recorder keeps its own background so the row reads as a mode, not a list.
                    Box(Modifier.clip(RoundedCornerShape(10.dp)).background(PanelRaised).padding(6.dp)) {
                        if (controller != null) VoiceNotePanel(session, controller)
                        else Text(tr("Voice messages require a live connection for now."), color = Ink, fontSize = 12.sp)
                    }
                }
            }
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Accent)
                    .clickable {
                        open = !open
                        if (!open) recording = false
                    }
                    .semantics { contentDescription = tr(if (open) "Close the send menu" else "Send a file or a voice message") },
                contentAlignment = Alignment.Center,
            ) {
                Text("+", color = Night, fontSize = 22.sp)
            }
        }
    }
}
