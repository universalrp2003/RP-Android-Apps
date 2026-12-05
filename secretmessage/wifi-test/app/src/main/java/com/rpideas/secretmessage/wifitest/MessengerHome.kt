package com.rpideas.secretmessage.wifitest

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rpideas.secretmessage.preview.BuildConfig
import com.rpideas.secretmessage.preview.ui.Accent
import com.rpideas.secretmessage.preview.ui.Ink
import com.rpideas.secretmessage.preview.ui.Muted
import com.rpideas.secretmessage.preview.ui.Night
import com.rpideas.secretmessage.preview.ui.PanelRaised
import com.rpideas.secretmessage.preview.ui.Warm

/** A compact list of real remembered phones; this is not a persistent conversation history. */
@Composable
internal fun MessengerHome(
    contacts: List<Contact>,
    presence: Map<String, Doorbell.Presence>,
    ring: IncomingRing?,
    pendingInvite: String?,
    notice: String?,
    lastResult: String?,
    actions: ConnectActions,
    onOpenSettings: () -> Unit,
    /** Start a new chat; null hides the button, e.g. while an existing chat is still open. */
    onInvitation: (() -> Unit)?,
    onVoiceContact: (String) -> Unit,
    /** Return to the chat that is still open; null when no chat is running. */
    onResumeChat: (() -> Unit)? = null,
) {
    var calls by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Contact?>(null) }
    Column(Modifier.fillMaxSize().background(Night)) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(BuildConfig.APP_BRAND, modifier = Modifier.weight(1f), color = Ink, fontSize = 23.sp, fontWeight = FontWeight.Bold)
            IconButton(onClick = onOpenSettings) {
                Icon(Icons.Outlined.MoreVert, contentDescription = tr("Settings"), tint = Ink)
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 90.dp)) {
                item {
                    // The chat is still connected; this is the way back into it. Without this row,
                    // stepping out with Back would leave the conversation running and unreachable.
                    if (onResumeChat != null) {
                        TextButton(onClick = onResumeChat, modifier = Modifier
                            .padding(start = 12.dp, top = 4.dp)
                            .semantics { contentDescription = "Back to the open chat" }) {
                            Text(tr("← Back to chat"), color = Accent, fontSize = 15.sp)
                        }
                    }
                    if (notice != null) Text(tr(notice), color = Warm, fontSize = 13.sp, modifier = Modifier.padding(16.dp))
                    if (lastResult != null) Text(tr(lastResult), color = Muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp))
                    if (pendingInvite != null) {
                        TextButton(onClick = actions::joinPending, modifier = Modifier.padding(horizontal = 12.dp)) {
                            Text(tr("Join this chat"))
                        }
                    }
                    if (contacts.isEmpty()) Text(tr("No remembered phones yet. Tap + to start or join a chat."),
                        color = Muted, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp))
                    // The explanations used to be four paragraphs above the phone list, so the list
                    // started halfway down the screen. The owner asked for them to be "hidden in a
                    // drop-down menu": one line that opens when someone wants to read it. Nothing
                    // is deleted; the same sentences are one tap away, and a screen reader gets
                    // the state through the content description.
                    // The drop-down is always here, even with no remembered phones. It used to be
                    // hidden until a phone was remembered, which made the one line that explains
                    // calling invisible on a fresh install — and the walk-through caught it.
                    run {
                        var showDetails by remember { mutableStateOf(false) }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showDetails = !showDetails }
                                .padding(horizontal = 20.dp, vertical = 6.dp)
                                .semantics { contentDescription = tr("How calling and status work") },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(tr("How calling and status work"), color = Muted, fontSize = 12.sp,
                                modifier = Modifier.weight(1f))
                            Icon(
                                if (showDetails) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                contentDescription = null,
                                tint = Muted,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        if (showDetails) {
                            if (calls) {
                                Text(tr("A call first connects a verified chat; the other phone must answer both requests."),
                                    color = Muted, fontSize = 12.sp,
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
                                Text(tr("An ongoing call may use the microphone in the background. Use the call notification to end it."),
                                    color = Muted, fontSize = 11.sp,
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
                            }
                            Text(tr("Status updates about every 45 seconds and can change."), color = Muted,
                                fontSize = 11.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
                        }
                    }
                }
                items(contacts, key = { it.deviceId }) { contact ->
                    val callingYou = ring?.invite?.contact?.deviceId == contact.deviceId
                    val status = when {
                        callingYou -> tr("Calling you now")
                        contact.card == null -> tr("Tap to send an invite and start a chat")
                        presence[contact.deviceId] == Doorbell.Presence.ONLINE -> tr("Online · ready for chats")
                        presence[contact.deviceId] == Doorbell.Presence.OFFLINE -> tr("Not reachable now")
                        presence[contact.deviceId] == Doorbell.Presence.UNKNOWN -> tr("Online status unavailable")
                        else -> tr("Checking…")
                    }
                    // Tapping the row always does something. It used to be disabled when the phone
                    // had never shared its doorbell, so a person tapped a remembered phone and
                    // nothing happened at all — the owner's "not reachable device chat window not
                    // opening, can't send anything". Now the tap explains what is missing instead
                    // of silently ignoring the person.
                    Row(Modifier.fillMaxWidth().clickable {
                        when {
                            callingYou -> actions.answerRing()
                            contact.card == null -> actions.explainMissingDoorbell(contact.deviceId)
                            else -> actions.requestChat(contact.deviceId)
                        }
                    }.padding(start = 18.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(52.dp).background(PanelRaised, CircleShape), contentAlignment = Alignment.Center) {
                            Text(contact.label.trim().firstOrNull()?.uppercase() ?: "?", color = Ink, fontWeight = FontWeight.Bold, fontSize = 21.sp)
                        }
                        Column(Modifier.weight(1f).padding(start = 14.dp)) {
                            Text(contact.label, color = Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(status, color = Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        IconButton(onClick = { editing = contact }, modifier = Modifier.semantics { contentDescription = "Edit ${contact.label}" }) {
                            Icon(Icons.Outlined.Edit, contentDescription = null, tint = Muted, modifier = Modifier.size(19.dp))
                        }
                        if (calls && !callingYou) {
                            IconButton(onClick = { onVoiceContact(contact.deviceId) }, enabled = contact.card != null,
                                modifier = Modifier.semantics { contentDescription = "Voice call ${contact.label}" }) {
                                Icon(Icons.Outlined.Call, contentDescription = null, tint = if (contact.card != null) Accent else Muted)
                            }
                        } else {
                            TextButton(
                                onClick = {
                                    when {
                                        callingYou -> actions.answerRing()
                                        contact.card == null -> actions.explainMissingDoorbell(contact.deviceId)
                                        else -> actions.requestChat(contact.deviceId)
                                    }
                                },
                                modifier = Modifier.semantics { contentDescription = "Chat with ${contact.label}" },
                            ) {
                                Text(tr(if (callingYou) "Answer" else "Chat"))
                            }
                        }
                    }
                }
            }
            // One chat at a time: a second one cannot start while this one is live, so the button
            // that would do nothing is not shown.
            if (onInvitation != null) {
                FloatingActionButton(onClick = onInvitation, containerColor = Accent, contentColor = Night,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(end = 18.dp, bottom = 16.dp)
                        .semantics { contentDescription = "New chat" }) {
                    Icon(Icons.Outlined.Add, contentDescription = null)
                }
            }
        }
        Row(Modifier.fillMaxWidth().background(Color(0xFF0D1519)).padding(vertical = 5.dp),
            horizontalArrangement = Arrangement.SpaceEvenly) {
            TextButton(onClick = { calls = false }, modifier = Modifier.semantics { contentDescription = "Chats" }) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Outlined.ChatBubbleOutline, contentDescription = null, tint = if (!calls) Accent else Muted)
                    Text(tr("Chats"), color = if (!calls) Ink else Muted, fontSize = 12.sp)
                }
            }
            TextButton(onClick = { calls = true }, modifier = Modifier.semantics { contentDescription = "Calls" }) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Outlined.Call, contentDescription = null, tint = if (calls) Accent else Muted)
                    Text(tr("Calls"), color = if (calls) Ink else Muted, fontSize = 12.sp)
                }
            }
        }
    }
    editing?.let { contact -> ContactDialog(contact,
        onSave = { name -> actions.renameContact(contact.deviceId, name); editing = null },
        onForget = { actions.forgetContact(contact.deviceId); editing = null },
        onDismiss = { editing = null }) }
}
