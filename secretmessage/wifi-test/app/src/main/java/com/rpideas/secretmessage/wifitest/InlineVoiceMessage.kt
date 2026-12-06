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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rpideas.secretmessage.preview.ui.Ink
import com.rpideas.secretmessage.preview.ui.Muted
import com.rpideas.secretmessage.preview.ui.Panel
import com.rpideas.secretmessage.preview.ui.PanelRaised

/**
 * One voice message, drawn as a message rather than a form.
 *
 * The old version was a small panel of instructions inside the conversation: three lines of
 * explanation and a "Done" button that had to be pressed before anything else could be sent. It also
 * deleted itself the moment the person looked at it, which is the opposite of what a message should
 * do. It is now a bubble with a play control and one optional Save, and it goes away only when the
 * message expires — like every other message.
 *
 * [isNewest] is true for the message the transfer engine is still holding. Only that one may be
 * saved, because only that one still has a file behind it; the older bubbles are reminders of what
 * was said, and saying "unavailable" about them would be noise.
 */
@Composable
internal fun InlineVoiceMessage(
    session: LanChatSession,
    controller: AttachmentUiController,
    isNewest: Boolean,
    onSave: (String) -> Unit,
) {
    // Subscribe to the engine so the bubble recomposes when the file lands or is released. It is
    // only a trigger: whether the note can be played depends on the file existing, not on the
    // transfer still being in any particular phase — a finished transfer retires itself at once.
    controller.worker.state.collectAsState()
    // Direction comes from the file itself. `canSave()` is about the encrypted spare copy, which
    // can outlive a message, so using it here made a note you sent look like a note you received.
    val received = controller.playableVoice()
    val incoming = received != null
    val playable = isNewest && received != null

    // A finished transfer keeps the engine busy until it is retired, and the owner must not have to
    // tap anything to send the next message — so it retires here, by itself. Retiring frees the
    // engine; it does not remove this bubble, which has its own countdown.
    LaunchedEffect(isNewest) {
        if (isNewest && controller.finishedOnItsOwn()) controller.retire()
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (incoming) Arrangement.Start else Arrangement.End) {
        Column(
            Modifier
                .widthIn(max = 300.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(if (incoming) Panel else PanelRaised)
                .padding(horizontal = 10.dp, vertical = 6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = tr("🎤"),
                    color = Ink,
                    fontSize = 20.sp,
                    modifier = Modifier.semantics { contentDescription = "Voice message" },
                )
                if (playable) {
                    VoiceNotePlayer(session, controller)
                } else {
                    // No words: the microphone already says what kind of message this is.
                    Text(text = tr(if (incoming) "▶" else "▸"), color = Muted, fontSize = 16.sp)
                }
            }
            // Only the message still held by the engine can be saved: the app keeps no history,
            // so an older bubble has nothing behind it. One tap copies it to Downloads, where it
            // survives the chat, exactly as the owner asked.
            if (isNewest && incoming && controller.lastDownload == null) {
                TextButton(
                    onClick = { onSave("voice-note.m4a") },
                    modifier = Modifier.semantics { contentDescription = "Save voice message" },
                ) { Text(tr("⬇"), color = Muted, fontSize = 16.sp) }
            }
        }
    }
    // Nothing else is needed from the person, so nothing else is asked of them.
}
