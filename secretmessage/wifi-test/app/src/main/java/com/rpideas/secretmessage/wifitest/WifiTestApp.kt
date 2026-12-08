package com.rpideas.secretmessage.wifitest

import android.os.SystemClock
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rpideas.secretmessage.preview.BuildConfig
import com.rpideas.secretmessage.preview.transport.MlsSessionStatus
import com.rpideas.secretmessage.preview.chat.ChatViewModel
import com.rpideas.secretmessage.preview.chat.ComposerPolicy
import com.rpideas.secretmessage.preview.security.AppLockController
import com.rpideas.secretmessage.preview.ui.ChatInlineTimelineItem
import com.rpideas.secretmessage.preview.ui.ChatScreen
import com.rpideas.secretmessage.preview.ui.LockScreen
import com.rpideas.secretmessage.preview.ui.Night
import com.rpideas.secretmessage.preview.ui.SecretMessageTheme
import com.rpideas.secretmessage.preview.ui.SettingsScreen
import com.rpideas.secretmessage.wifitest.updates.AppUpdates
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * Root of the app: lock screen, settings and guide, the connect screen with the remembered phones,
 * or the WhisperPad chat once the chat is open.
 */
@Composable
internal fun WifiTestApp(
    viewModel: ChatViewModel,
    session: LanChatSession,
    contactBook: ContactBook,
    appLock: AppLockController,
    versionLabel: String,
    engineInfo: String,
    pendingInvite: String?,
    pendingShare: SharedInbox.Received?,
    onCancelShare: () -> Unit,
    onConfirmSharedFile: (String, String, android.net.Uri) -> String?,
    onAddSharedText: (String, String) -> String?,
    notice: String?,
    settingsMessage: String?,
    readyEnabled: Boolean,
    calculatorEnabled: Boolean,
    screenshotsAllowed: Boolean,
    onScreenshotsAllowed: (Boolean) -> Unit,
    onCalculatorEnabled: (Boolean) -> Unit,
    resumeCount: Int,
    actions: ConnectActions,
    onUnlockRequest: () -> Unit,
    onAppLockToggle: (Boolean) -> String?,
    onChooseAttachment: (String?) -> Unit,
    onSaveAttachment: (String) -> Unit,
    onOpenAttachment: () -> Unit,
    onShareAttachment: () -> Unit,
    onSettingsClosed: () -> Unit,
) {
    val connection by session.connection.collectAsStateWithLifecycle()
    // Keep the selected chat visible during background hosting/joining. A safety comparison must
    // still take over the screen when required; it is never replaced by a fake verified state.
    val waitingPeer = session.waitingPeer()
    val chatConnection = if (waitingPeer != null &&
        (connection is ConnectionState.Hosting || connection is ConnectionState.Joining)) {
        ConnectionState.Connected(SafetyPrompt("", PeerStatus.KNOWN, waitingPeer))
    } else connection
    val attachments by session.attachments.collectAsStateWithLifecycle()
    val attachmentPeer = (chatConnection as? ConnectionState.Connected)?.prompt?.peerDevice
    val attachmentPin = remember(attachmentPeer, attachments) { attachmentPeer?.let(session::attachmentPinFor) }
    LaunchedEffect(attachmentPin) { session.attachmentMailbox.select(attachmentPin) }
    val mailboxSnapshot by session.attachmentMailbox.state.collectAsStateWithLifecycle()
    val inlineAttachments = if (mailboxSnapshot.peerPin == attachmentPin && attachmentPin != null)
        mailboxSnapshot.timeline.map { (key, time) -> ChatInlineTimelineItem(key, time) } else emptyList()
    val attachmentState = attachments?.worker?.state?.collectAsStateWithLifecycle()?.value
    val unicodePeer by session.unicodePeer.collectAsStateWithLifecycle()
    AppUpdates.Control("Secret-Message", automatic = true)
    val contacts by contactBook.contacts.collectAsStateWithLifecycle()
    val ring by Rings.pending.collectAsStateWithLifecycle()
    val doorbell by Doorbell.link.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val composer by viewModel.composer.collectAsStateWithLifecycle()
    val nowElapsedMillis by viewModel.nowElapsedMillis.collectAsStateWithLifecycle()
    val sessionStatus by viewModel.sessionStatus.collectAsStateWithLifecycle()
    val statusDescription by viewModel.statusDescription.collectAsStateWithLifecycle()
    var showSettings by remember { mutableStateOf(false) }
    var showGuide by remember { mutableStateOf(false) }
    var showConnectionCheck by remember { mutableStateOf(false) }
    var clearRequest by remember { mutableStateOf<Pair<String, String>?>(null) }
    var clearingChat by remember { mutableStateOf(false) }
    var clearResult by remember { mutableStateOf<String?>(null) }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    // True while the person has stepped out of an open chat to look at the phone list. The chat
    // stays connected underneath, so going back in costs nothing and nothing is lost.
    var chatHidden by remember { mutableStateOf(false) }
    // A new session always shows its chat: the flag is about this chat, not the next one.
    LaunchedEffect(chatConnection) { if (chatConnection !is ConnectionState.Connected) chatHidden = false }
    // Relay timings may only be finalized after teardown; a verified relay chat itself proves
    // that both phones joined. Re-read outcomes when the call or relay report changes.
    val reportRevision by session.report.revision.collectAsStateWithLifecycle()
    val lastConnectionFacts = remember(connection, sessionStatus, reportRevision) {
        val verified = connection is ConnectionState.Connected &&
            sessionStatus == MlsSessionStatus.CONNECTED_MLS_VERIFIED
        ConnectionFacts(
            sameWifi = verified && !session.usingInternetRelay,
            verifiedRelayChat = verified && session.usingInternetRelay,
            relayConnectedMillis = session.report.relayConnectedMillis(),
            relayPairedMillis = session.report.relayPairedMillis(),
            relayEnded = session.report.relayEndedNote(),
            voiceMedia = session.report.voiceOutcome(),
            videoMedia = session.report.videoOutcome(),
            voiceDiagnostics = session.report.voiceDiagnostics(),
            videoDiagnostics = session.report.videoDiagnostics(),
            tls = session.report.relayHandshake(),
        )
    }
    var lockMessage by remember { mutableStateOf<String?>(null) }
    var chatNotice by remember { mutableStateOf<String?>(null) }
    // "Your unread message was removed after 5 minutes" etc. Comes from the state machine so the
    // wording is identical on both phones and never contains the removed text.
    val removalNotice by viewModel.removalNotice.collectAsStateWithLifecycle()
    val pendingDeletions by viewModel.pendingDeletions.collectAsStateWithLifecycle()
    /**
     * The voice message currently on screen, kept apart from the transfer that delivered it.
     *
     * A voice note used to be drawn straight from the transfer engine: it appeared only while the
     * engine still held the file, so anything that retired the transfer — playing it, tapping Done,
     * starting the next message — made the bubble vanish. The owner saw exactly that: "voice message
     * not staying after played, it's disappearing."
     *
     * The bubble is now its own state. It is created when a voice transfer completes, keeps its own
     * expiry clock, and only goes when that clock runs out.
     */
    var voiceBubble by remember { mutableStateOf(VoiceBubble()) }
    // A bubble belongs to one chat. Leaving the chat takes it with it, so the next conversation
    // does not open on the previous one's voice note.
    LaunchedEffect(connection) { if (connection !is ConnectionState.Connected) voiceBubble = VoiceBubble() }
    LaunchedEffect(attachmentState?.phase, attachmentState?.voice) {
        val state = attachmentState ?: return@LaunchedEffect
        // Only a note that actually arrived earns a bubble. A cancelled or declined transfer is
        // still flagged as a voice transfer, and it has nothing to show.
        if (!state.voice) return@LaunchedEffect
        if (state.phase == AttachmentTransferEngine.Phase.COMPLETE) {
            // A new note replaced whatever was showing, and the countdown starts now.
            voiceBubble = VoiceBubble(visible = true, since = SystemClock.elapsedRealtime(), observedAt = System.currentTimeMillis().coerceAtLeast(0L), controller = attachments,
                lifetimeSeconds = settings.lifetimeSeconds, incoming = !state.outgoing,
                file = if (state.outgoing) null else attachments?.playableVoice())
        }
    }
    // Capture the selected lifetime at arrival. The legacy viewSeconds setting is always zero;
    // using it here removed a newly received note immediately.
    LaunchedEffect(voiceBubble) {
        val bubble = voiceBubble
        if (!bubble.visible) return@LaunchedEffect
        while (true) {
            delay(500)
            if (SystemClock.elapsedRealtime() - bubble.since >= bubble.lifetimeSeconds * 1_000L) {
                // Expiry is local and silent: the other phone runs the same clock on the same moment.
                // Now the file can go; it is no longer on screen.
                bubble.controller?.releaseVoice(bubble.file)
                voiceBubble = VoiceBubble()
                break
            }
        }
    }
    val presence = remember { mutableStateMapOf<String, Doorbell.Presence>() }
    // A call attempt proves reachability better than a poll does, so its answer wins immediately.
    val learnedReachability by session.peerReachability.collectAsStateWithLifecycle()
    LaunchedEffect(learnedReachability) {
        val (deviceId, online) = learnedReachability ?: return@LaunchedEffect
        presence[deviceId] = if (online) Doorbell.Presence.ONLINE else Doorbell.Presence.OFFLINE
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var shareError by remember(pendingShare, attachmentPeer) { mutableStateOf<String?>(null) }
    val videoHolder by VideoCallHolders.active.collectAsStateWithLifecycle()
    val emptyVideoState = remember { kotlinx.coroutines.flow.MutableStateFlow(VideoCallCoordinator.State()) }
    val incomingVideo by (videoHolder?.state ?: emptyVideoState).collectAsStateWithLifecycle()
    LaunchedEffect(incomingVideo.invitation.phase, videoHolder, appLock.locked, resumeCount) {
        // Opening the matching chat presents Accept/Decline; it never accepts or starts capture.
        if (incomingVideo.invitation.phase == VideoInvitation.Phase.RINGING_IN && !appLock.locked &&
            videoHolder?.owns(session) == true && videoHolder?.isCurrent() == true &&
            lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            showSettings = false; showGuide = false; showConnectionCheck = false; chatHidden = false
        }
    }
    var pendingVoice by remember { mutableStateOf<PendingVoiceStart?>(null) }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_PAUSE) pendingVoice = null }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); pendingVoice = null }
    }
    LaunchedEffect(pendingVoice, connection, appLock.locked) {
        val pending = pendingVoice ?: return@LaunchedEffect
        val current = session.connection.value
        if (appLock.locked || current is ConnectionState.Idle || current is ConnectionState.Ending ||
            (current is ConnectionState.Connected && current.prompt.peerDevice != pending.deviceId)) {
            pendingVoice = null
        } else {
            val left = PendingVoiceStart.MAX_WAIT_MS - (SystemClock.elapsedRealtime() - pending.startedAt)
            if (left > 0) delay(left)
            if (pendingVoice == pending) pendingVoice = null
        }
    }

    // A chat request is shown until it expires; this tick removes it from the screen on time.
    var ringClock by remember { mutableIntStateOf(0) }
    LaunchedEffect(ring?.id) {
        val waiting = ring ?: return@LaunchedEffect
        val left = Rings.ANSWER_WINDOW_MILLIS - (SystemClock.elapsedRealtime() - waiting.receivedAtElapsed)
        if (left > 0) delay(left + 500)
        ringClock++
    }
    val currentRing = ring?.takeIf { ringClock >= 0 && !it.expired() }
    var laterRingId by remember { mutableStateOf<String?>(null) }

    // Owner report on Android TV, 1.2.0: a call had no way to reach the screen at all. A
    // television has no notification shade, so the full-screen notification could never appear,
    // and the in-app ring was only a small dialog. Now a ring in the window that is already open
    // takes the whole screen, and the same happens while the app is merely on screen, so a person
    // watching something else sees the app come to the front only when they open it themselves.
    val ringTakeover = currentRing?.takeIf {
        !appLock.locked && it.id != laterRingId &&
            (connection is ConnectionState.Idle || connection is ConnectionState.Hosting ||
                connection is ConnectionState.Connected)
    }
    if (ringTakeover != null) {
        // Keep the screen awake for the whole ring: a TV that sleeps would ring to nobody.
        val takeView = LocalView.current
        DisposableEffect(ringTakeover.id) {
            takeView.keepScreenOn = true
            onDispose { takeView.keepScreenOn = false }
        }
        IncomingCallScreen(
            ring = ringTakeover,
            savedLabel = contactBook.find(ringTakeover.invite.contact.deviceId)?.name,
            discreet = NotificationAppearance.discreet(LocalContext.current),
            onAnswer = { actions.answerRing() },
            onDecline = { actions.dismissRing() },
        )
        return
    }

    // Keep the screen on while a chat starts or is open, as the LAN smoke test does.
    val view = LocalView.current
    // Let the device lock normally when a chat is left open; lifecycle starts the away timer.
    val features by session.features.choices.collectAsStateWithLifecycle()
    val keepScreenOn = connection is ConnectionState.Hosting || connection is ConnectionState.Joining ||
        connection is ConnectionState.Comparing
    DisposableEffect(keepScreenOn) {
        view.keepScreenOn = keepScreenOn
        onDispose { view.keepScreenOn = false }
    }

    /**
     * While a phone list is on screen, ask the relay which remembered phones are really ready.
     *
     * This is a live question, not a status line to be remembered. Before, it only ran on the start
     * screen: once a chat was open and the person stepped back to the list, the answers froze at
     * whatever they had been. That is why an Android TV that had been switched off still showed
     * "Online · ready for chats" — the phone was displaying a fact it had stopped checking.
     */
    val showingPhoneList = !appLock.locked && !showSettings && !showGuide &&
        (connection is ConnectionState.Idle || (chatConnection is ConnectionState.Connected && chatHidden))
    LaunchedEffect(showingPhoneList, contacts, resumeCount, doorbell) {
        if (!showingPhoneList) return@LaunchedEffect
        while (true) {
            // Do not retain a previous positive answer while a new poll is pending. Bounded
            // parallel requests prevent one slow device delaying all the other rows.
            contacts.forEach { presence.remove(it.deviceId) }
            coroutineScope {
                val slots = Semaphore(4)
                contacts.forEach { contact ->
                    val inbox = contact.card?.inboxId ?: return@forEach
                    launch {
                        val result = slots.withPermit { withContext(Dispatchers.IO) { Doorbell.presence(inbox) } }
                        presence[contact.deviceId] = result
                    }
                }
            }
            delay(PRESENCE_REFRESH_MILLIS)
        }
    }

    SecretMessageTheme {
        Scaffold(containerColor = Night) { insets ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(insets),
            ) {
                when {
                    appLock.locked -> LockScreen(message = appLock.lastMessage, onUnlock = onUnlockRequest)
                    showGuide -> GuideScreen(onBack = { showGuide = false })
                    showSettings -> SettingsScreen(
                        settings = settings,
                        appLockMessage = lockMessage ?: appLock.lastMessage,
                        versionLabel = versionLabel,
                        onBack = {
                            showSettings = false
                            lockMessage = null
                            onSettingsClosed()
                        },
                        onLifetimeChange = viewModel::setLifetimeSeconds,
                        onSelectTone = viewModel::selectTone,
                        onPreviewTone = viewModel::previewTone,
                        onAppLockChange = { enabled -> lockMessage = onAppLockToggle(enabled) },
                        wording = WifiWording.settings,
                        extraContent = {
                            AppSettingsSections(
                                info = AppSettingsInfo(
                                    versionLabel = versionLabel,
                                    identitySummary = session.identity.summary(),
                                    engineInfo = engineInfo,
                                    readyEnabled = readyEnabled,
                                    doorbell = doorbell,
                                    hasDoorbellContacts = contacts.any { it.card != null },
                                    idle = connection is ConnectionState.Idle,
                                    message = settingsMessage,
                                    resumeCount = resumeCount,
                                ),
                                actions = actions,
                                onOpenGuide = { showGuide = true },
                                calculatorEnabled = calculatorEnabled,
                                onCalculatorEnabled = onCalculatorEnabled,
                                screenshotsAllowed = screenshotsAllowed,
                                onScreenshotsAllowed = onScreenshotsAllowed,
                            )
                        },
                    )
                    // Connected but stepped out: the phone list, with the chat still live behind it.
                    // Back from here returns to the chat, and tapping the row does too — the list
                    // is a place you can see the phones from without losing the conversation.
                    chatConnection is ConnectionState.Connected && chatHidden -> {
                        BackHandler(onBack = { chatHidden = false })
                        MessengerHome(
                            contacts = contacts,
                            presence = presence,
                            ring = currentRing,
                            pendingInvite = pendingInvite,
                            notice = notice,
                            lastResult = chatNotice,
                            actions = actions,
                            onOpenSettings = { showSettings = true },
                            onInvitation = null,
                            onVoiceContact = { deviceId ->
                                val callingYou = currentRing?.invite?.contact?.deviceId == deviceId
                                if (features.calls && !callingYou && session.connection.value is ConnectionState.Idle &&
                                    contacts.any { it.deviceId == deviceId && it.card != null }) {
                                    pendingVoice = PendingVoiceStart(deviceId, SystemClock.elapsedRealtime())
                                    actions.callContact(deviceId)
                                    if (session.connection.value !is ConnectionState.Hosting) pendingVoice = null
                                } else if (features.calls && callingYou) actions.callContact(deviceId)
                            },
                            onResumeChat = { chatHidden = false },
                        )
                    }
                    chatConnection is ConnectionState.Connected -> {
                        // Back closes the chat and returns to the phone list — one step back, like
                        // every other screen. It used to call moveTaskToBack, which sent the entire
                        // app to the home screen: the owner pressed back once inside a chat and the
                        // app vanished, and coming back landed on the chat with nothing explaining
                        // where the phone list had gone.
                        //
                        // The session is deliberately untouched. Leaving the chat does not hang up
                        // (the seven-minute away policy does that, and it is suspended while a
                        // transfer is running); this only changes what is on screen.
                        BackHandler(onBack = { chatHidden = true })
                        Column(Modifier.fillMaxSize()) {
                            ChatScreen(
                                modifier = Modifier.weight(1f),
                                messages = messages,
                                composer = composer,
                                canSend = ComposerPolicy.isSendable(composer),
                                nowElapsedMillis = nowElapsedMillis,
                                sessionStatus = sessionStatus,
                                // A chat opened for a phone that is away says exactly that, in the
                                // status card, instead of borrowing "end-to-end encrypted" from a
                                // session that does not exist yet: nothing has been encrypted on
                                // this phone's behalf until the other phone answers.
                                statusDescription = tr(
                                    if (session.isWaitingForPeer()) {
                                        if (contacts.firstOrNull { it.deviceId == session.waitingPeer() }?.card == null)
                                            "No connection details. Use an invitation to connect this phone."
                                        else "Waiting for a verified connection. Files can be saved here while waiting."
                                    } else statusDescription,
                                ),
                                notice = (removalNotice ?: chatNotice ?: if (attachmentPeer != null &&
                                    pendingDeletions.any { it.peerDeviceId == attachmentPeer && it.peerPin == null })
                                    "Some older deletions cannot be synced safely because their peer key was not saved."
                                else if (attachmentPeer != null && pendingDeletions.any { it.peerDeviceId == attachmentPeer })
                                    "🗑 deleted here · waiting for the other phone"
                                else if (messages.any { it.isFromLocalUser &&
                                        it.deliveryState == com.rpideas.secretmessage.preview.model.MessageDeliveryState.QUEUED_FOR_PEER &&
                                        (it.peerPin == null || it.peerPin != attachmentPin) })
                                    "Some waiting messages cannot be sent safely because the saved phone key changed or is missing."
                                else null)?.let { tr(it) },
                                onDeleteMessage = viewModel::deleteMessage,
                                onReplaceTrailingText = { text -> chatNotice = null; viewModel.replaceTrailingText(text) },
                                onBackspace = viewModel::backspace,
                                onInsertInlineGlyph = { strokes, heightDp -> viewModel.insertGlyph(strokes, heightDp) },
                                onSendInlineMessage = {
                                    chatNotice = if (sessionStatus == MlsSessionStatus.CONNECTED_MLS_VERIFIED && !unicodePeer && TextCapability.requiresUnicode(
                                            com.rpideas.secretmessage.preview.model.MessageContent(inlineSegments = composer))) {
                                        tr("⚠︎ other phone cannot read this text · update it")
                                    } else if (viewModel.sendComposedMessage()) {
                                        null
                                    } else {
                                        tr("Could not save or send the message. Check storage and message size.")
                                    }
                                },
                                onSendFullPicture = { strokes ->
                                    chatNotice = if (viewModel.sendPicture(strokes)) {
                                        null
                                    } else {
                                        tr("Could not save or send the message. Check storage and message size.")
                                    }
                                },
                                onOpenSettings = { showSettings = true },
                                onChatVisibilityChanged = { visible ->
                                    viewModel.setChatOnScreen(visible)
                                    session.setChatVisible(visible)
                                },
                                wording = WifiWording.chat,
                                onEndChat = session::endChat,
                                headerActions = {
                                    val peer = (chatConnection as ConnectionState.Connected).prompt.peerDevice
                                    val autoStart = pendingVoice?.permits(peer, SystemClock.elapsedRealtime(),
                                        sessionStatus == MlsSessionStatus.CONNECTED_MLS_VERIFIED && session.voiceSignals.handle()?.peerId == peer,
                                        lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) == true
                                    VoiceCallPanel(session, autoStart = autoStart, onAutoStartConsumed = { pendingVoice = null })
                                    if (BuildConfig.VIDEO_CALL_AVAILABLE) VideoCallPanel(session)
                                    IconButton(enabled = attachmentPin != null && !clearingChat, onClick = {
                                        val pin = attachmentPin
                                        val key = viewModel.conversationKey.value
                                        if (pin != null && key != null) clearRequest = pin to key
                                    }) { Icon(Icons.Default.DeleteSweep, contentDescription = tr("Clear chat")) }
                                    IconButton(onClick = { showConnectionCheck = true }) {
                                        Icon(Icons.Default.NetworkCheck,
                                            contentDescription = tr("Check the connection"))
                                    }
                                },
                                headerTitle = (chatConnection as ConnectionState.Connected).prompt.peerDevice.let { device ->
                                    contacts.firstOrNull { it.deviceId == device }?.label
                                        ?: tr("Phone {0}", PeerPins.formatDeviceId(device))
                                },
                                chatControls = {
                                    ChatFeatureControls(features.files, features.calls, settings.chatSoundEnabled, screenshotsAllowed,
                                        session::setFilesEnabled, session::setCallsEnabled, viewModel::setChatSoundEnabled,
                                        features.autoDownload, session::setAutoDownload)
                                    // Status only now: the "+" that starts a transfer lives in the
                                    // composer's bottom-right corner, not above the messages.
                                    attachments?.let {
                                        AttachmentPanel(session, it, onSaveAttachment,
                                            onOpenAttachment, onShareAttachment)
                                    }
                                    attachmentPin?.let { pin ->
                                        AttachmentMailboxPanel(session, session.attachmentMailbox, pin)
                                    }
                                },
                                inlineItems = inlineAttachments + if (voiceBubble.visible)
                                    listOf(ChatInlineTimelineItem("legacy-voice", voiceBubble.observedAt)) else emptyList(),
                                inlineItemContent = { item ->
                                    if (item.key == "legacy-voice") voiceBubble.playableController?.let { controller ->
                                        InlineVoiceMessage(session, controller, incoming = voiceBubble.incoming, expectedFile = voiceBubble.file,
                                            isNewest = true, onSave = onSaveAttachment)
                                    } else if (attachmentPin != null)
                                        AttachmentChatItems(session, session.attachmentMailbox, attachmentPin, item.key)
                                },
                                // One "+" in the corner: a file, or hold-to-record voice. Hidden
                                // when transfers are switched off, because a button that cannot
                                // send anything is worse than no button.
                                plusMenu = {
                                    if (features.files && (attachments != null || attachmentPin != null)) {
                                        ComposerPlus(session, attachments, attachmentPin, onChooseAttachment)
                                    }
                                },
                            )
                        }
                    }
                    else -> {
                        ConnectScreen(
                            state = connection,
                            contacts = contacts,
                            presence = presence,
                            ring = currentRing,
                            pendingInvite = pendingInvite,
                            notice = notice,
                            actions = actions,
                            onOpenSettings = { showSettings = true },
                            onOpenGuide = { showGuide = true },
                            onVoiceContact = { deviceId ->
                                val callingYou = currentRing?.invite?.contact?.deviceId == deviceId
                                if (features.calls && !callingYou && session.connection.value is ConnectionState.Idle &&
                                    contacts.any { it.deviceId == deviceId && it.card != null }) {
                                    pendingVoice = PendingVoiceStart(deviceId, SystemClock.elapsedRealtime())
                                    actions.callContact(deviceId)
                                    if (session.connection.value !is ConnectionState.Hosting) pendingVoice = null
                                } else if (features.calls && callingYou) actions.callContact(deviceId)
                            },
                        )
                    }
                }
                clearRequest?.let { (pin, key) ->
                    AlertDialog(
                        onDismissRequest = { clearRequest = null },
                        title = { Text(tr("Clear this chat?")) },
                        text = { Text(tr("Remove this chat's messages and this phone's saved files for the current verified key? Transfers will stop and stay off. Message deletions are sent to the other phone when possible; in-flight items can still arrive. Files on the other phone and exported copies are not deleted and may be offered again. Older unlinked files or files saved under an old key may remain. Deletion is not secure erasure.")) },
                        confirmButton = { TextButton(onClick = {
                            clearRequest = null
                            if (viewModel.conversationKey.value != key || !session.isSelectedAttachmentPin(pin)) {
                                clearResult = "The chat changed. Nothing was cleared."
                            } else if (!viewModel.deleteAllMessages(key)) {
                                clearResult = "Could not clear messages. Check storage or retry pending deletions."
                            } else {
                                voiceBubble = VoiceBubble()
                                clearingChat = true
                                val accepted = session.clearAttachmentsForPeer(pin) { filesCleared ->
                                    mainHandler.post {
                                        clearingChat = false
                                        val result = if (filesCleared)
                                            "Messages and current-key files cleared here. Message deletions may still be waiting for the other phone."
                                        else "Messages were cleared here, but some files could not be cleared. Check storage and retry."
                                        if (viewModel.conversationKey.value == key) clearResult = result
                                        else session.attachmentMailbox.notice(pin, result)
                                    }
                                }
                                if (!accepted) {
                                    clearingChat = false
                                    clearResult = "Messages were cleared here, but some files could not be cleared. Check storage and retry."
                                }
                            }
                        }) { Text(tr("Clear chat")) } },
                        dismissButton = { TextButton(onClick = { clearRequest = null }) { Text(tr("Cancel")) } },
                    )
                }
                clearResult?.let { result -> AlertDialog(
                    onDismissRequest = { clearResult = null }, text = { Text(tr(result)) },
                    confirmButton = { TextButton(onClick = { clearResult = null }) { Text(tr("OK")) } },
                ) }
                // A share is only a pending, in-memory item. Show the chosen chat and require an
                // explicit confirmation after unlock. Nothing is sent merely by opening the app.
                val sharePeer = attachmentPeer
                if (pendingShare != null && sharePeer != null && !chatHidden && !appLock.locked &&
                    !showSettings && !showGuide && !showConnectionCheck &&
                    lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                    val label = contacts.firstOrNull { it.deviceId == sharePeer }?.label
                        ?: tr("Phone {0}", PeerPins.formatDeviceId(sharePeer))
                    val file = pendingShare as? SharedInbox.Received.Files
                    val text = pendingShare as? SharedInbox.Received.Text
                    val ready = file == null || (attachmentPin != null && features.files)
                    AlertDialog(
                        onDismissRequest = onCancelShare,
                        title = { Text(tr("Review shared item")) },
                        text = { Column {
                            Text(tr("Selected chat: {0}", label))
                            Text(if (file != null) tr("File: {0}", file.names.single()) else tr("Add shared text to the message draft?"))
                            if (file != null) Text(tr("The file is saved on this phone. Delivery requires a compatible phone with file transfers enabled."))
                            if (!ready) Text(tr("A remembered phone and enabled file transfers are required."))
                            shareError?.let { Text(tr(it)) }
                        } },
                        confirmButton = { TextButton(enabled = ready, onClick = {
                            shareError = when {
                                file != null && attachmentPin != null -> onConfirmSharedFile(sharePeer, attachmentPin, file.uris.single())
                                text != null -> onAddSharedText(sharePeer, text.value)
                                else -> "The shared item is unavailable."
                            }
                        }) { Text(tr(if (file != null) "Save to send" else "Add to draft")) } },
                        dismissButton = { TextButton(onClick = onCancelShare) { Text(tr("Cancel")) } },
                    )
                }
                // The connection check floats above whatever is showing, including an open chat.
                //
                // It used to be a branch of the `when` above, so opening it removed the chat from
                // composition. That cleared the chat's ViewModel, which hung up on the other phone
                // and killed a running file transfer — the owner lost a 14 MB transfer by tapping
                // this icon. A diagnostic that can end the thing it is diagnosing is not a
                // diagnostic, so it no longer replaces anything.
                if (showConnectionCheck) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Night)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { },
                    ) {
                        ConnectionDiagnosticsScreen(
                            inboxId = (connection as? ConnectionState.Connected)
                                ?.let { Contacts.book(LocalContext.current).find(it.prompt.peerDevice)?.card?.inboxId },
                            facts = lastConnectionFacts,
                            onBack = { showConnectionCheck = false },
                        )
                    }
                }
                // A remembered phone is calling: ask on top of the start screen or Settings, also
                // while this phone waits for its own call or invite (answering stops that waiting).
                // Not while locked, so the name appears only after unlocking.
                val canAnswer = connection is ConnectionState.Idle || connection is ConnectionState.Hosting ||
                    connection is ConnectionState.Connected
                if (currentRing != null && canAnswer && !appLock.locked && currentRing.id != laterRingId) {
                    IncomingRingDialog(
                        ring = currentRing,
                        replacingChat = connection is ConnectionState.Connected,
                        onAnswer = actions::answerRing,
                        onIgnore = actions::dismissRing,
                        onLater = { laterRingId = currentRing.id },
                    )
                }
            }
        }
    }
}

private const val PRESENCE_REFRESH_MILLIS = 20_000L

/**
 * The voice message on screen, with its own countdown.
 *
 * Deliberately not derived from the transfer engine. The engine holds one file and is reused for
 * every message; a bubble drawn from it disappears the moment that engine is reset, which is what
 * made a played voice note vanish. This holds the moment it arrived and the controller that can
 * still play it, and nothing else.
 */
private data class VoiceBubble(
    val visible: Boolean = false,
    val since: Long = 0L,
    val observedAt: Long = 0L,
    val controller: AttachmentUiController? = null,
    val lifetimeSeconds: Long = 0L,
    val incoming: Boolean = false,
    val file: java.io.File? = null,
) {
    /**
     * The controller to draw the bubble with, or null when there is no bubble.
     *
     * Not gated on a received file: a voice note you sent has no received file at all, and the old
     * gating hid exactly those. Whether this particular bubble can be played or saved is decided
     * inside the bubble, from live state.
     */
    val playableController: AttachmentUiController?
        get() = controller?.takeIf { visible }
}
