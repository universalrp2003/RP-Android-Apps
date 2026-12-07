package com.rpideas.secretmessage.wifitest

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.os.SystemClock
import com.rpideas.secretmessage.preview.model.DecryptedChatPayload
import com.rpideas.secretmessage.preview.model.PayloadValidator
import com.rpideas.secretmessage.preview.BuildConfig
import com.rpideas.secretmessage.preview.transport.MlsSessionStatus
import com.rpideas.secretmessage.preview.transport.SecretMessageMlsTransport
import java.net.Inet4Address
import java.net.NetworkInterface
import java.security.SecureRandom
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Where this phone is in setting up or holding a chat. */
internal sealed class ConnectionState {
    /** No chat; [lastResult] says how the previous one ended. */
    data class Idle(val lastResult: String?) : ConnectionState()

    /**
     * Waiting up to three minutes for the other phone to open [invite], over the Internet relay or
     * on the same Wi-Fi; [link] says how the connection is doing.
     */
    data class Hosting(
        val invite: String,
        val internet: Boolean,
        val link: String = "",
        val stopping: Boolean = false,
        /** The remembered phone this phone is calling (1.1.0), instead of sharing [invite]. */
        val calling: String? = null,
    ) : ConnectionState()

    /** Connecting to the phone that sent the invite; [link] says how the connection is doing. */
    data class Joining(val internet: Boolean, val link: String = "") : ConnectionState()

    /** Both people compare [prompt]'s code; [answer] is this person's answer once given. */
    data class Comparing(val prompt: SafetyPrompt, val answer: Boolean? = null) : ConnectionState()

    /** Both people confirmed the code; messages flow inside the MLS session. */
    data class Connected(val prompt: SafetyPrompt) : ConnectionState()

    data class Ending(val note: String) : ConnectionState()
}

/**
 * One chat at a time between two phones, run by the native mls-rs session (Wi-Fi chat profile) and
 * offered to the WhisperPad chat as its [SecretMessageMlsTransport]. The session runs the same way
 * over a direct connection on the same Wi-Fi or through the owner's test relay ([RelayLink]).
 *
 * The native call that hosts or joins blocks a worker thread until the chat ends; a coroutine polls
 * the native session for the safety-code prompt and chat events. Payloads pass only after both
 * people confirmed the code; nothing is queued for later, stored, or logged.
 */
internal class LanChatSession(context: Context) : SecretMessageMlsTransport {
    private val app = context.applicationContext
    val identity = IdentityStore(app)
    val report = SessionReport()
    /** One encrypted store for this process: conversations and received files share its key. */
    private val store = EncryptedMessageStore(app)

    private val mutableConnection = MutableStateFlow<ConnectionState>(ConnectionState.Idle(null))
    val connection: StateFlow<ConnectionState> = mutableConnection.asStateFlow()

    private val status = MutableStateFlow(MlsSessionStatus.DISCONNECTED)
    private val description = MutableStateFlow(IDLE_DESCRIPTION)
    override val sessionStatus: StateFlow<MlsSessionStatus> = status.asStateFlow()
    override val statusDescription: StateFlow<String> = description.asStateFlow()

    @Volatile
    private var listener: ((String, DecryptedChatPayload) -> Unit)? = null
    @Volatile
    private var replayListener: ((String, DecryptedChatPayload.ChatMessagePayload, Long, (Boolean) -> Unit) -> Unit)? = null
    private val replayInFlight = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<AwayInbox.Entry, Boolean>())
    private var replayRetry: Job? = null
    private val running = AtomicBoolean(false)
    @Volatile private var sessionGeneration = 0L

    @Volatile
    private var stopRequested = false

    /** How the open chat travels, for its status line. */
    @Volatile
    private var via = VIA_WIFI

    /**
     * True when this chat is going over the internet relay rather than direct on the same Wi-Fi.
     * Exposed because the connection check needs to say which path was used, and the connection
     * state itself deliberately carries only the safety prompt.
     */
    val usingInternetRelay: Boolean
        get() = via == VIA_INTERNET

    /**
     * True when a chat is open on this phone right now.
     *
     * Used by Freeze to decide whether there is anything to release, and by the restart rule to
     * decide whether coming back is worth it. Reads the same state the screen draws, so the two
     * cannot disagree.
     */
    fun isOpen(): Boolean = mutableConnection.value is ConnectionState.Connected

    /** The other phone's device ID once the chat opened, for its doorbell card. */
    @Volatile
    private var peerDevice: String? = null

    /** A doorbell card that arrived before this phone saw the chat open. */
    @Volatile
    private var pendingCard: ContactCard? = null

    /** Shown instead of the native result when this phone stopped a call itself. */
    @Volatile
    private var stopNote: String? = null

    /** The remembered phone this phone is calling, while it waits for the answer. */
    @Volatile
    private var callingDevice: String? = null

    /** True while this phone answers another phone's call. */
    @Volatile
    private var answering = false

    /** A call to answer as soon as this phone's own waiting (its call or invite) has stopped. */
    @Volatile
    private var queuedAnswer: IncomingRing? = null
    private val contacts = Contacts.book(app)
    val features = ChatFeatureSettings(app)
    private val clearingAttachments = AtomicBoolean(false)
    fun setFilesEnabled(enabled: Boolean) = synchronized(lock) {
        // A clear keeps transfers off until its workers have crossed their deletion barriers.
        if (enabled && clearingAttachments.get()) return@synchronized
        features.setFiles(enabled)
        if (!enabled) mutableAttachments.value?.worker?.cancel()
    }
    fun setAutoDownload(enabled: Boolean) {
        features.setAutoDownload(enabled)
        mutableAttachments.value?.worker?.wakeManual()
    }
    fun setCallsEnabled(enabled: Boolean) {
        features.setCalls(enabled)
        if (!enabled) {
            VoiceCallHolders.disableCalls(this)
            VideoCallHolders.disableCalls(this)
        }
    }
    private val lock = Any()

    /**
     * A reachability fact learned from an actual call attempt, as (deviceId, online). The phone list
     * applies it immediately instead of waiting for its next presence poll.
     */
    private val mutablePeerReachability = MutableStateFlow<Pair<String, Boolean>?>(null)
    val peerReachability: StateFlow<Pair<String, Boolean>?> = mutablePeerReachability.asStateFlow()
    private var appVisible = false
    private var chatVisible = false

    /** Called once when a chat acquires its peer, so the history for that contact can be loaded. */
    var onPeerOpened: ((deviceId: String) -> Unit)? = null

    /**
     * Called every time a chat becomes verified, to flush messages that were waiting for the peer.
     * Kept separate from [onPeerOpened] because that one fires when the chat opens, before any
     * payload may legally be sent.
     */
    var onVerified: ((deviceId: String) -> Unit)? = null
    private var awaySince: Long? = null
    private var endedForInactivity = false

    /** When the other phone was first positively reported gone, while "Start on restart" is on. */
    private var peerSilentSince: Long? = null

    /** Set whenever anything arrives from the other phone: the strongest proof it is alive. */
    @Volatile
    private var lastPeerActivity = 0L

    /** Called by the Activity and chat composable; no Activity is retained by the session. */
    fun setAppVisible(visible: Boolean) = synchronized(lock) {
        // Apply an overdue deadline before treating a late resume as an uninterrupted visit.
        if (visible && !appVisible) checkChatAwayLocked(SystemClock.elapsedRealtime())
        appVisible = visible
        if (visible && chatVisible) replayAwayForCurrentPeer()
        checkChatAwayLocked(SystemClock.elapsedRealtime())
    }
    fun setChatVisible(visible: Boolean) = synchronized(lock) {
        if (visible && !chatVisible) checkChatAwayLocked(SystemClock.elapsedRealtime())
        chatVisible = visible
        // Opening the chat delivers anything that arrived while it was closed, through the same
        // replay path. The notification stops only after the message is safely saved.
        if (visible) replayAwayForCurrentPeer()
        checkChatAwayLocked(SystemClock.elapsedRealtime())
    }

    /** A replay is removed only after the matching conversation has durably accepted it. */
    private fun replayAwayForCurrentPeer() = synchronized(lock) {
        val handle = voiceSignals.handle()
        val receiver = replayListener
        if (appVisible && chatVisible && status.value == MlsSessionStatus.CONNECTED_MLS_VERIFIED &&
            handle != null && peerDevice == handle.peerId && receiver != null) {
            for (entry in AwayInbox.pendingForPeer("${handle.peerId} ${handle.peerKey}")) {
                if (!replayInFlight.add(entry)) continue
                try {
                    receiver(entry.fromPeerPin, entry.payload, entry.expiresAtElapsed()) { saved ->
                        synchronized(lock) {
                            replayInFlight.remove(entry)
                            if (saved) AwayInbox.acknowledge(entry)
                            if (!saved) scheduleAwayReplayRetryLocked()
                            scope.launch(Dispatchers.Main) { refreshAwayNotification() }
                        }
                    }
                } catch (_: Exception) {
                    replayInFlight.remove(entry)
                    scheduleAwayReplayRetryLocked()
                }
            }
        }
        refreshAwayNotification()
    }

    private fun scheduleAwayReplayRetryLocked() {
        if (replayRetry?.isActive == true) return
        replayRetry = scope.launch {
            delay(5_000L)
            synchronized(lock) { replayRetry = null }
            withContext(Dispatchers.Main) { replayAwayForCurrentPeer() }
        }
    }

    /** Notification helpers are main-thread-only; a failed save must keep the reminder alive. */
    private fun refreshAwayNotification() {
        if (AwayInbox.count() == 0) {
            AwayInboxSweeper.stop()
            ChatNotification.cancelMessages(app)
        } else AwayInboxSweeper.start(app)
    }
    fun checkChatAway(now: Long = SystemClock.elapsedRealtime()) = synchronized(lock) { checkChatAwayLocked(now) }

    /**
     * Ends a chat whose other phone has stopped answering, when the person asked for that.
     *
     * One chat at a time is the rule, so a chat that is silently dead blocks every later one — which
     * is what "not reachable, the chat window will not open" looked like on the owner's phones. The
     * check is deliberately slow (three minutes of nothing at all) and only runs while the switch is
     * on, so a phone in a pocket cannot lose a chat it is still in.
     */
    fun checkPeerLiveness(now: Long = SystemClock.elapsedRealtime()) = synchronized(lock) {
        if (mutableConnection.value !is ConnectionState.Connected) {
            peerSilentSince = null
            return@synchronized
        }
        val device = peerDevice
        // Only a positive "not ready" counts as evidence. No card, no relay answer, or a failed
        // question all mean "I do not know", and "I do not know" must never end someone's chat.
        val signal = device
            ?.let { contacts.find(it)?.card?.inboxId }
            // A short timeout, because this answer can end a chat: a slow network must read as
            // "I do not know", never as "the other phone is gone".
            ?.let { runCatching { Doorbell.presence(it, Doorbell.PRESENCE_TIMEOUT_MILLIS) }.getOrNull() }
            ?.let {
                when (it) {
                    Doorbell.Presence.ONLINE -> PeerLivenessPolicy.Signal.ALIVE
                    Doorbell.Presence.OFFLINE -> PeerLivenessPolicy.Signal.GONE
                    Doorbell.Presence.UNKNOWN -> PeerLivenessPolicy.Signal.UNKNOWN
                }
            }
            ?: PeerLivenessPolicy.Signal.UNKNOWN
        val answeredRecently = now - lastPeerActivity < PeerLivenessPolicy.ACTIVITY_GRACE_MILLIS
        val busy = VoiceCallHolders.hasOngoingCall(this) || VideoCallHolders.hasOngoingCall(this)
        val decision = PeerLivenessPolicy.update(
            silentSince = peerSilentSince,
            signal = signal,
            answeredRecently = answeredRecently,
            enabled = AppSwitches.stopOnRestart(app),
            busy = busy,
            now = now,
        )
        peerSilentSince = decision.silentSince
        if (decision.end) {
            peerSilentSince = null
            stopNote = PEER_SILENT_NOTE
            endChat()
        }
    }

    /**
     * Called when the Start-on-restart switch changes: applies the new rule at once.
     *
     * Without this, turning the switch off left the already-scheduled away alarm in place, so the
     * chat would still end minutes later and the switch would look broken.
     */
    fun reapplyAwayPolicy() = synchronized(lock) {
        awaySince = null
        ChatAwayAlarm.cancel(app)
        checkChatAwayLocked(SystemClock.elapsedRealtime())
    }
    private fun checkChatAwayLocked(now: Long) {
        val worker = mutableAttachments.value?.worker
        // A transfer in flight keeps the session alive even while the person browses another screen
        // (settings, the guide, the connection check). Ending a chat mid-transfer used to lose the
        // file and leave the other phone wondering what happened.
        val transferActive = worker?.preparing?.value == true || worker?.state?.value?.phase in
            setOf(
                AttachmentTransferEngine.Phase.OFFER_SENT,
                AttachmentTransferEngine.Phase.OFFER_RECEIVED,
                AttachmentTransferEngine.Phase.SENDING,
                AttachmentTransferEngine.Phase.RECEIVING,
            )
        val busy = VoiceCallHolders.hasOngoingCall(this) || VideoCallHolders.hasOngoingCall(this) || transferActive
        // Ending a chat because the screen went away is now a choice, not a hidden rule.
        //
        // The owner pressed Home with a chat open and the app "went silent: no call, no message,
        // nothing notified until I opened the chat again" — because this three-minute timer was
        // ending the chat in the background. The default is now to keep the chat open; a person who
        // wants the old behaviour turns on "Start on restart" in Settings, which is also the switch
        // that ends a chat whose other phone has stopped answering.
        val endsWhenAway = AppSwitches.stopOnRestart(app)
        val decision = if (!endsWhenAway) ChatAwayPolicy.Decision(null, false)
        else ChatAwayPolicy.update(awaySince, mutableConnection.value is ConnectionState.Connected,
            appVisible && chatVisible, busy, now)
        if (decision.end) {
            awaySince = null
            ChatAwayAlarm.cancel(app)
            endedForInactivity = true
            endChat() // Same lock and exact current session; existing end path cleans up both peers.
        } else if (decision.since != awaySince) {
            awaySince = decision.since
            if (decision.since == null) ChatAwayAlarm.cancel(app) else ChatAwayAlarm.schedule(app, decision.since)
        }
    }
    // Shared across UI recreation; separate leases prevent call and note audio overlapping.
    val audioUseGate = AudioUseGate()
    // Internal voice signaling only; never transports media or bypasses native MLS verification.
    val voiceSignals = VerifiedVoiceChannel { encoded ->
        if (status.value != MlsSessionStatus.CONNECTED_MLS_VERIFIED) false
        else runCatching { NativeBridge.nativeChatSend(encoded).startsWith("OK|") }.getOrDefault(false)
    }
    // Video control frames use the same verified MLS boundary, never the chat payload display.
    // Dispatch video callbacks off the session lock; sends recheck the exact handle atomically.
    val videoSignals = VerifiedVideoChannel.withBoundSend(::sendVideoBound) { action ->
        android.os.Handler(android.os.Looper.getMainLooper()).post { action() }
    }
    private fun sendVideoBound(handle: VerifiedVideoChannel.Handle, encoded: String): Boolean = synchronized(lock) {
        if (status.value != MlsSessionStatus.CONNECTED_MLS_VERIFIED || videoSignals.handle() != handle ||
            attachmentPinFor(handle.peerId) != "${handle.peerId} ${handle.peerKey}" ||
            !features.choices.value.calls || AppSwitches.blocked(AppSwitches.frozen(app), AppSwitches.Action.START_CALL)) false
        else runCatching { NativeBridge.nativeChatSend(encoded).startsWith("OK|") }.getOrDefault(false)
    }
    // Attachment frames are bound to the same authenticated MLS peer and session. No file data
    // is stored or logged by the session. The transfer controller is bound to this verified handle.
    val attachmentSignals = VerifiedAttachmentChannel.withBoundSend(::sendAttachmentBound)
    private fun sendAttachmentBound(handle: VerifiedAttachmentChannel.Handle, encoded: String): Boolean = synchronized(lock) {
        // The channel monitor is not held here. The same session lock is used by OPEN/close, so an
        // old worker cannot send into a replacement session even when it raced channel teardown.
        if (status.value != MlsSessionStatus.CONNECTED_MLS_VERIFIED || attachmentSignals.handle() != handle ||
            attachmentPinFor(handle.peerId) != "${handle.peerId} ${handle.peerKey}" ||
            !features.choices.value.files || AppSwitches.blocked(AppSwitches.frozen(app), AppSwitches.Action.SEND_MESSAGE)) false
        else runCatching { NativeBridge.nativeChatSend(encoded).startsWith("OK|") }.getOrDefault(false)
    }
    private val mutableAttachments = MutableStateFlow<AttachmentUiController?>(null)
    val attachments: StateFlow<AttachmentUiController?> = mutableAttachments.asStateFlow()
    // Shared across screen/activity recreation. A queued snapshot wakes only the matching full pin.
    val attachmentMailbox = AttachmentMailbox(app, wake = { pin ->
        val handle = attachmentSignals.handle()
        if (handle != null && pin == "${handle.peerId} ${handle.peerKey}")
            mutableAttachments.value?.worker?.wakeOutbox()
    })
    /** Ask the active worker to retry only the queue belonging to this exact verified key. */
    fun retrySavedFiles(peerPin: String): Boolean = synchronized(lock) {
        val handle = attachmentSignals.handle()
        if (status.value != MlsSessionStatus.CONNECTED_MLS_VERIFIED || handle == null ||
            peerPin != "${handle.peerId} ${handle.peerKey}" || attachmentPinFor(handle.peerId) != peerPin ||
            !features.choices.value.files || AppSwitches.blocked(AppSwitches.frozen(app), AppSwitches.Action.SEND_MESSAGE)) false
        else mutableAttachments.value?.worker?.retryOutbox() == true
    }

    /** Cancellation is local; a peer may already have received a copy. */
    fun cancelSavedFile(peerPin: String, id: String, finished: (Boolean) -> Unit): Boolean = synchronized(lock) {
        val handle = attachmentSignals.handle()
        if (handle != null && peerPin == "${handle.peerId} ${handle.peerKey}") {
            mutableAttachments.value?.worker?.cancelQueued(id, finished) ?: false
        } else attachmentMailbox.cancelWaiting(peerPin, id, finished)
    }

    /** Clear only the captured full key; callbacks report partial failure rather than claiming success.
     * File transfers remain off afterward: the other phone may re-offer its copies if re-enabled. */
    fun clearAttachmentsForPeer(peerPin: String, finished: (Boolean) -> Unit): Boolean {
        val controller = synchronized(lock) {
            if (!isSelectedAttachmentPin(peerPin) || !clearingAttachments.compareAndSet(false, true)) return false
            val handle = attachmentSignals.handle()
            val current = if (handle != null && peerPin == "${handle.peerId} ${handle.peerKey}") mutableAttachments.value else null
            // Disable before fencing either worker; queued frames may not start another transfer.
            setFilesEnabled(false)
            current
        }
        val completed = AtomicBoolean(false)
        fun finish(ok: Boolean) {
            if (!completed.compareAndSet(false, true)) return
            attachmentMailbox.resumeCaptures(peerPin)
            clearingAttachments.set(false)
            runCatching { finished(ok) }
        }
        val accepted = runCatching { attachmentMailbox.pauseCaptures(peerPin) {
            try {
                if (!offlineVoiceDrafts.forPeer(peerPin).cancel()) { finish(false); return@pauseCaptures }
                fun removeStored() {
                    if (!runCatching { attachmentMailbox.clearPeer(peerPin, ::finish) }.getOrDefault(false)) finish(false)
                }
                if (controller == null) removeStored()
                else if (!controller.quiesceForClear { stopped -> if (stopped) removeStored() else finish(false) }) finish(false)
            } catch (_: Exception) { finish(false) }
        } }.getOrDefault(false)
        if (!accepted) {
            attachmentMailbox.resumeCaptures(peerPin)
            clearingAttachments.set(false)
            return false
        }
        return true
    }

    fun attachmentPinFor(deviceId: String): String? = PeerPins.fullPinFor(identity.pins(), deviceId)
    val offlineVoiceDrafts = OfflineVoiceDrafts(app, audioUseGate, attachmentMailbox)
    /** Recheck the selected remembered pin immediately before recording or snapshot submission. */
    fun isSelectedAttachmentPin(pin: String): Boolean {
        val device = awayPeer ?: (mutableConnection.value as? ConnectionState.Connected)?.prompt?.peerDevice
        return device != null && attachmentPinFor(device) == pin
    }
    private val mutableUnicodePeer = MutableStateFlow(false)
    val unicodePeer: StateFlow<Boolean> = mutableUnicodePeer.asStateFlow()
    private fun closeAttachments() {
        mutableUnicodePeer.value = false
        attachmentSignals.close()
        mutableAttachments.value?.close()
        mutableAttachments.value = null
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    // The session is process-owned. Doorbell has its own network watcher; this one invalidates
    // the native chat and its old media/attachment handles without killing the app or its data.
    init { watchDefaultNetworkForChat() }

    private fun watchDefaultNetworkForChat() {
        val manager = app.getSystemService(ConnectivityManager::class.java) ?: return
        val tracker = NetworkHandover<Network>()
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                if (synchronized(tracker) { tracker.available(network) }) networkChanged()
            }
            override fun onLost(network: Network) {
                if (synchronized(tracker) { tracker.lost(network) }) networkChanged()
            }
            override fun onLinkPropertiesChanged(network: Network, properties: LinkProperties) {
                if (synchronized(tracker) { tracker.addresses(network, networkAddressSignature(properties)) }) networkChanged()
            }
        }
        runCatching { manager.registerDefaultNetworkCallback(callback) }
    }

    private fun networkChanged() {
        // Do not hold the Android connectivity callback thread while native teardown runs. A
        // delayed event from an old session must never end a newly verified session.
        val generation = sessionGeneration
        scope.launch {
            synchronized(lock) {
                val device = peerDevice
                if (sessionGeneration != generation || !running.get() || stopRequested || endedForInactivity ||
                    status.value != MlsSessionStatus.CONNECTED_MLS_VERIFIED ||
                    mutableConnection.value !is ConnectionState.Connected || device == null ||
                    contacts.find(device) == null || queuedAnswer != null ||
                    AppSwitches.blocked(AppSwitches.frozen(app), AppSwitches.Action.START_CHAT)) return@synchronized
                awayPeer = device
                connectionWanted = true
                voiceSignals.close()
                videoSignals.close()
                closeAttachments() // preserves durable receive checkpoints on channel loss
                status.value = MlsSessionStatus.DISCONNECTED
                mutableConnection.value = ConnectionState.Ending("Network changed. Reconnecting the chat…")
                description.value = IDLE_DESCRIPTION
                runCatching { NativeBridge.nativeChatEnd() }
                // finish() starts the peer-bound waiting/reconnect path only after native teardown.
                // Voice/video require a new explicit call; capture is never restarted silently.
            }
        }
    }

    /** Starts hosting a chat through the Internet relay; returns a message for the screen if it could not start. */
    fun startInternetHost(): String? {
        val room = IdentityStore.randomHex(16)
        val token = IdentityStore.randomHex(16)
        val invite = InviteLink.Internet(room, token).toUri()
        val link = RelayLink(RelayLink.RELAY_URL, room, RelayLink.Role.HOST, ::showLink)
        return begin(
            ConnectionState.Hosting(invite, internet = true, link = RelayText.CONNECTING),
            "host, Internet relay",
            "Waiting for the other phone",
        ) { identityText, pins ->
            link.run(HOST_WAIT_MILLIS, { stopRequested }) {
                NativeBridge.nativeRunRelayHost(token, identityText, pins)
            }.also {
                report.connection(link.summary)
                report.relaySummary(link.connectedAfterMillis, link.pairedAfterMillis, link.endedNote)
                report.relayHandshake(link.handshake)
            }
        }
    }

    /** Starts hosting a chat on the same Wi-Fi; returns a message for the screen if it could not start. */
    fun startWifiHost(): String? {
        val hostIp = try {
            LocalNetwork.privateIpv4()
        } catch (noWifi: IllegalStateException) {
            return noWifi.message
        }
        val port = 40_000 + SecureRandom().nextInt(20_000)
        val token = IdentityStore.randomHex(16)
        val invite = InviteLink.Wifi(hostIp, port, token).toUri()
        return begin(
            ConnectionState.Hosting(invite, internet = false, link = WIFI_LINK),
            "host, same Wi-Fi",
            "Waiting for the other phone",
        ) { identityText, pins ->
            report.connection(WIFI_CONNECTION)
            NativeBridge.nativeRunHost(hostIp, port, token, identityText, pins)
        }
    }

    /** Joins the chat in [inviteText]; returns a message for the screen if it could not start. */
    fun join(inviteText: String): String? {
        val invite = try {
            InviteLink.parse(inviteText)
        } catch (bad: IllegalArgumentException) {
            return bad.message
        }
        return when (invite) {
            is InviteLink.Internet -> joinRelay(invite.room, invite.token, "guest, Internet relay")
            is InviteLink.Wifi -> begin(
                ConnectionState.Joining(internet = false),
                "guest, same Wi-Fi",
                "Connecting to the other phone",
            ) { identityText, pins ->
                report.connection(WIFI_CONNECTION)
                NativeBridge.nativeRunJoin(invite.host, invite.port, invite.token, identityText, pins)
            }
        }
    }

    /** True while a chat is starting or open. */
    fun busy(): Boolean = running.get()

    /**
     * True when this chat is a saved conversation opened without the other phone.
     *
     * The session is live (so the screen draws the chat, history and composer) but no MLS session
     * exists, so nothing can be sent or received yet. Everything typed is kept encrypted on this
     * phone and leaves by itself when the other phone comes back.
     */
    @Volatile
    private var awayPeer: String? = null

    /** Something to send the moment a real session opens for the phone this chat is waiting on. */
    @Volatile
    private var connectionWanted = false
    private var awayPoll: Job? = null
    private var awayPollGeneration = 0L // guarded by lock

    fun isWaitingForPeer(): Boolean = awayPeer != null
    fun waitingPeer(): String? = awayPeer

    /**
     * Opens the saved conversation with [contact] even though that phone is not reachable.
     *
     * The owner's report was exact: *"offline user can't open chat and send message"*. Before this,
     * the only way into a chat was a live MLS session, so a phone that was away did not exist as a
     * conversation at all — the history was on disk but unreachable, and there was nowhere to type.
     *
     * This opens the chat in a waiting state. It never claims to be encrypted-now, never shows a
     * safety code it has not verified, and hands everything typed to the encrypted store until a
     * real session exists. Returns a message only when the chat cannot open at all.
     */
    fun openAwayChat(contact: Contact): String? {
        synchronized(lock) {
            if (awayPeer != null) return if (awayPeer == contact.deviceId) null else CHAT_OPEN_NOTE
            if (isOpen()) return CHAT_OPEN_NOTE
            if (running.get()) return "Wait until the chat that is starting has finished."
            // History is still readable without a doorbell; no session has been verified yet.
            awayPeer = contact.deviceId
            connectionWanted = true
            mutableConnection.value = ConnectionState.Connected(
                SafetyPrompt(code = "", peerStatus = PeerStatus.KNOWN, peerDevice = contact.deviceId),
            )
        }
        onPeerOpened?.invoke(contact.deviceId)
        startAwayPolling(contact.deviceId)
        return null
    }

    /** One polling job per waiting conversation. A canceled old poll cannot reconnect it later. */
    private fun startAwayPolling(device: String) = synchronized(lock) {
        if (!connectionWanted || awayPeer != device) return@synchronized
        awayPoll?.cancel()
        val generation = ++awayPollGeneration
        awayPoll = scope.launch {
            while (isActive && connectionWanted && awayPeer == device) {
                val inbox = contacts.find(device)?.card?.inboxId
                if (inbox != null && !running.get() &&
                    !AppSwitches.blocked(AppSwitches.frozen(app), AppSwitches.Action.START_CHAT)) {
                    val presence = runCatching { Doorbell.presence(inbox) }.getOrDefault(Doorbell.Presence.UNKNOWN)
                    if (isActive && presence == Doorbell.Presence.ONLINE) synchronized(lock) {
                        if (isActive && generation == awayPollGeneration && connectionWanted && awayPeer == device &&
                            !AppSwitches.blocked(AppSwitches.frozen(app), AppSwitches.Action.START_CHAT)) connectAwayChat()
                    }
                }
                delay(10_000L)
            }
        }
    }

    /**
     * The other phone is reachable: turn the waiting chat into a real session.
     *
     * Called when presence says the phone is online, and by the waiting chat's own "Connect now".
     * It is deliberately the ordinary chat request, so nothing about the security model changes:
     * the same doorbell, the same answer, the same twenty-digit code the first time.
     */
    fun connectAwayChat(): String? = synchronized(lock) {
        val device = awayPeer ?: return@synchronized null
        if (!connectionWanted || running.get()) return@synchronized null
        val contact = contacts.find(device) ?: return@synchronized "That phone is no longer in the list."
        requestChat(contact)
    }

    /**
     * Calls a remembered phone (1.1.0): waits in a new relay room and rings the phone's doorbell
     * with the room and token, encrypted for that phone. Returns a message if it could not start.
     */
    fun callContact(contact: Contact): String? = startOutgoing(contact, RingKind.CALL)

    /** A chat request: same doorbell, same waiting, but it must not ring like a telephone. */
    fun requestChat(contact: Contact): String? = startOutgoing(contact, RingKind.CHAT)

    private fun startOutgoing(contact: Contact, kind: RingKind): String? {
        if (contact.card == null) {
            // Actions call explainMissingDoorbell before reaching here, so this is the backstop for
            // any other caller: it must still say what is missing and must not start a doomed ring.
            return DOORBELL_MISSING_NOTE
        }
        // A chat already open is why the *other* remembered phone appeared unreachable: one chat at
        // a time. Saying so, with the way out, is better than a ring that cannot be answered.
        if (isOpen() && !(kind == RingKind.CHAT && connectionWanted && awayPeer == contact.deviceId)) return CHAT_OPEN_NOTE
        val room = IdentityStore.randomHex(16)
        val token = IdentityStore.randomHex(16)
        val invite = InviteLink.Internet(room, token).toUri()
        val rang = AtomicBoolean(false)
        // Set once the ring actually reached the other phone, so a withdrawal is only sent when
        // there is something on that phone to withdraw.
        val delivered = AtomicBoolean(false)
        val link = RelayLink(RelayLink.RELAY_URL, room, RelayLink.Role.HOST) { text ->
            showLink(text)
            // Ring once this phone waits in the room, so the other phone can join at once.
            if (text == RelayText.WAITING && rang.compareAndSet(false, true)) {
                thread(name = "secretmessage-ring") {
                    if (ring(contact, room, token, kind)) delivered.set(true)
                }
            }
        }
        return begin(
            ConnectionState.Hosting(invite, internet = true, link = RelayText.CONNECTING, calling = contact.label),
            "host, calling a remembered phone",
            "Calling a remembered phone",
            calling = contact.deviceId,
        ) { identityText, pins ->
            link.run(HOST_WAIT_MILLIS, { stopRequested }) {
                NativeBridge.nativeRunRelayHost(token, identityText, pins)
            }.also {
                report.connection(link.summary)
                report.relaySummary(link.connectedAfterMillis, link.pairedAfterMillis, link.endedNote)
                report.relayHandshake(link.handshake)
            }
        }
            // The wait is over and we never paired: the other phone must stop ringing.
            .also { problem -> withdrawIfStillRinging(contact, kind, delivered.get(), problem) }
    }

    /**
     * Withdraw a ring that reached a phone we then failed to pair with.
     *
     * Only for an outgoing request that actually landed, only when the journey ended without a
     * session, and never for a withdrawal itself.
     */
    private fun withdrawIfStillRinging(contact: Contact, kind: RingKind, delivered: Boolean, problem: String?) {
        if (!delivered || problem != null || running.get() || kind == RingKind.CANCEL) return
        thread(name = "secretmessage-ring-cancel") { cancelRing(contact) }
    }

    /**
     * Answers a chat request from a remembered phone; returns a message if it could not start. If
     * this phone is itself waiting (for its own call or invite), that waiting stops first and the
     * answer follows at once (1.1.0 phone test: both phones had tapped Chat and waited for each other).
     */
    fun answerRing(ring: IncomingRing): String? {
        synchronized(lock) {
            val current = mutableConnection.value
            if (current is ConnectionState.Hosting) {
                if (current.link == RelayText.PAIRED) return BUSY_NOTE
                queuedAnswer = ring
                stopRequested = true
                runCatching { NativeBridge.nativeCancelHostWait() }
                mutableConnection.value = current.copy(stopping = true)
                Rings.countAnswer()
                return null
            }
            if (current is ConnectionState.Connected && awayPeer == ring.invite.contact.deviceId &&
                ring.invite.kind == RingKind.CHAT && !running.get()) {
                mutableConnection.value = ConnectionState.Idle(null)
            } else if (current is ConnectionState.Connected) {
                // Explicitly answering replaces the current chat, including any call/transfer.
                queuedAnswer = ring
                Rings.countAnswer()
                endChat()
                return null
            }
            if (mutableConnection.value !is ConnectionState.Idle) return BUSY_NOTE
        }
        return joinRelay(ring.invite.room, ring.invite.token, ANSWER_ROLE, answeringRing = true)
            .also { if (it == null) Rings.countAnswer() }
    }

    /** What to do with a call from [callerDevice] that just arrived (see [RingPolicy]). */
    fun ringDecision(callerDevice: String, kind: RingKind = RingKind.CALL): RingPolicy.Decision = synchronized(lock) {
        if (!running.get() && awayPeer == callerDevice && kind == RingKind.CHAT) RingPolicy.Decision.ANSWER_NOW
        else RingPolicy.decide(mutableConnection.value, running.get(), callingDevice, callerDevice,
            identity.deviceId(), kind)
    }

    private fun joinRelay(room: String, token: String, role: String, answeringRing: Boolean = false): String? {
        val link = RelayLink(RelayLink.RELAY_URL, room, RelayLink.Role.GUEST, ::showLink)
        return begin(
            ConnectionState.Joining(internet = true, link = RelayText.CONNECTING),
            role,
            "Connecting to the other phone",
            answeringRing = answeringRing,
        ) { identityText, pins ->
            link.run(GUEST_WAIT_MILLIS, { false }) {
                NativeBridge.nativeRunRelayJoin(token, identityText, pins)
            }.also {
                report.connection(link.summary)
                report.relaySummary(link.connectedAfterMillis, link.pairedAfterMillis, link.endedNote)
                report.relayHandshake(link.handshake)
            }
        }
    }

    private fun ring(contact: Contact, room: String, token: String, kind: RingKind): Boolean {
        val inboxId = contact.card?.inboxId
        val sealed = runCatching { contacts.sealRing(contact, room, token, System.currentTimeMillis(), kind) }.getOrNull()
        val result = if (inboxId == null || sealed == null) Doorbell.RingResult.FAILED else Doorbell.ring(inboxId, sealed)
        report.rang(result.name.lowercase(Locale.ROOT))
        val reached = result == Doorbell.RingResult.DELIVERED
        when (result) {
            Doorbell.RingResult.DELIVERED -> showLink(RING_DELIVERED)
            Doorbell.RingResult.OFFLINE -> {
                // The relay has just told us this phone is not there. Saying so at once stops the
                // list showing "Online" for up to a minute after the fact — which is what made an
                // Android TV that had been switched off still look ready for chats.
                reportPeerReachability(contact.deviceId, online = false)
                stopCalling(RING_OFFLINE)
            }
            Doorbell.RingResult.BUSY -> stopCalling(RING_BUSY)
            Doorbell.RingResult.FAILED -> {
                // A failed delivery says nothing either way, so the next presence poll decides.
                stopCalling(RING_FAILED)
            }
        }
        return reached
    }

    /**
     * Tell a phone that is still ringing to stop, because this one gave up.
     *
     * Leaving the screen, pressing Stop calling, or the three-minute wait running out all end the
     * attempt on this side only. Without a withdrawal the other phone rings until its own window
     * expires — the owner ended a call and the other phone kept ringing. This is a sealed ring of
     * kind CANCEL on the same doorbell: authenticated, and meaningless to anyone else.
     */
    private fun cancelRing(contact: Contact) {
        val inboxId = contact.card?.inboxId ?: return
        val sealed = runCatching {
            contacts.sealRing(contact, "", "", System.currentTimeMillis(), RingKind.CANCEL)
        }.getOrNull() ?: return
        runCatching { Doorbell.ring(inboxId, sealed) }
    }

    /**
     * Tell the UI what a real delivery attempt just proved about the other phone.
     *
     * The list keeps its own copy of presence; without this it would keep showing the answer to a
     * question asked before the attempt, for a whole refresh interval.
     */
    private fun reportPeerReachability(deviceId: String, online: Boolean) {
        mutablePeerReachability.value = deviceId to online
    }

    private fun stopCalling(note: String) {
        stopNote = note
        showLink(note)
        stopWaiting()
    }

    /** Stops waiting for the other phone (hosting only). */
    fun stopWaiting() {
        synchronized(lock) {
            val hosting = mutableConnection.value as? ConnectionState.Hosting ?: return
            stopRequested = true
            runCatching { NativeBridge.nativeCancelHostWait() }
            mutableConnection.value = hosting.copy(stopping = true)
        }
    }

    /** Passes this person's comparison answer; ignored if the comparison already ended. */
    fun answer(codesMatch: Boolean) {
        synchronized(lock) {
            val comparing = mutableConnection.value as? ConnectionState.Comparing ?: return
            if (comparing.answer != null) return
            val reply = runCatching { NativeBridge.nativeSubmitSafetyAnswer(if (codesMatch) 1 else 0) }.getOrDefault("")
            if (reply != NativeBridge.ANSWER_ACCEPTED) return
            mutableConnection.value = comparing.copy(answer = codesMatch)
            report.answered(codesMatch, comparing.prompt.code)
            description.value = if (codesMatch) {
                "You confirmed the code; waiting for the other phone's answer."
            } else {
                "You reported different codes; stopping on both phones."
            }
        }
    }

    /** Ends the open chat on both phones. */
    fun endChat() {
        // A waiting chat has no session to end. Leaving it drops the waiting state; everything
        // already typed stays saved in the conversation and goes out the next time this chat is
        // opened with that phone.
        if (awayPeer != null) {
            synchronized(lock) {
                awayPeer = null
                connectionWanted = false
                awayPoll?.cancel(); awayPoll = null; awayPollGeneration++
                if (running.get()) {
                    stopRequested = true
                    runCatching { NativeBridge.nativeCancelHostWait() }
                    runCatching { NativeBridge.nativeChatEnd() }
                }
                mutableConnection.value = ConnectionState.Idle("Chat closed. Saved messages stay on this phone.")
                status.value = MlsSessionStatus.DISCONNECTED
                description.value = IDLE_DESCRIPTION
            }
            return
        }
        synchronized(lock) {
            if (mutableConnection.value !is ConnectionState.Connected) return
            voiceSignals.close()
            videoSignals.close()
            closeAttachments()
            runCatching { NativeBridge.nativeChatEnd() }
            mutableConnection.value = ConnectionState.Ending("Ending the chat on both phones…")
            status.value = MlsSessionStatus.DISCONNECTED
            description.value = IDLE_DESCRIPTION
        }
    }

    /** Gives this install a new MLS signing key (the device ID stays); only between chats. */
    fun resetKey(): String {
        if (running.get()) return "Wait until the chat has ended."
        NativeBridge.load()?.let { return it }
        return try {
            identity.loadOrCreate(newKey = true)
            // A new key also gets a new doorbell; remembered phones learn it in the next chat.
            contacts.renewOwnCard()
            Doorbell.restart(app)
            "New key created. Phones that remembered this phone will show a key-change warning."
        } catch (failure: Exception) {
            "Could not reset the key: ${failure.javaClass.simpleName} ${failure.message.orEmpty()}"
        }
    }

    fun forgetPhones(): String {
        if (running.get()) return "Wait until the chat has ended."
        identity.forgetPhones()
        contacts.forgetAll()
        ChatConnectionService.ensureReady(app)
        return "Remembered phones cleared."
    }

    override suspend fun sendMlsApplicationMessage(payload: DecryptedChatPayload): Boolean {
        if (status.value != MlsSessionStatus.CONNECTED_MLS_VERIFIED) return false
        if (payload is DecryptedChatPayload.ChatMessagePayload && TextCapability.requiresUnicode(payload.content) &&
            !mutableUnicodePeer.value) return false
        val text = runCatching { PayloadCodec.encode(payload) }.getOrNull() ?: return false
        if (text.length > PayloadCodec.MAX_ENCODED_CHARS) {
            report.sendFailed("the message is too large for the Wi-Fi session")
            return false
        }
        val reply = withContext(Dispatchers.Default) {
            runCatching { NativeBridge.nativeChatSend(text) }.getOrDefault("FAIL: the MLS engine did not answer")
        }
        val queued = reply.startsWith("OK|")
        if (queued) report.sent(payload) else report.sendFailed(reply.removePrefix("FAIL: "))
        return queued
    }

    override suspend fun sendMlsApplicationMessageToPeer(payload: DecryptedChatPayload, deviceId: String): Boolean {
        val text = runCatching { PayloadCodec.encode(payload) }.getOrNull() ?: return false
        if (text.length > PayloadCodec.MAX_ENCODED_CHARS) return false
        return withContext(Dispatchers.Default) {
            synchronized(lock) {
                // Closing and opening a session also takes this lock. Checking and sending under
                // it prevents a queued message from crossing into a different verified session.
                if (status.value != MlsSessionStatus.CONNECTED_MLS_VERIFIED || peerDevice != deviceId ||
                    voiceSignals.handle()?.peerId != deviceId ||
                    (payload is DecryptedChatPayload.ChatMessagePayload &&
                        TextCapability.requiresUnicode(payload.content) && !mutableUnicodePeer.value)) {
                    false
                } else {
                    val reply = runCatching { NativeBridge.nativeChatSend(text) }.getOrDefault("FAIL: the MLS engine did not answer")
                    if (reply.startsWith("OK|")) { report.sent(payload); true }
                    else { report.sendFailed(reply.removePrefix("FAIL: ")); false }
                }
            }
        }
    }

    override fun isCurrentPeer(peerPin: String): Boolean = synchronized(lock) {
        val handle = voiceSignals.handle()
        status.value == MlsSessionStatus.CONNECTED_MLS_VERIFIED && handle != null &&
            peerDevice == handle.peerId && peerPin == "${handle.peerId} ${handle.peerKey}"
    }

    override suspend fun sendMlsApplicationMessageToPinnedPeer(payload: DecryptedChatPayload, peerPin: String): Boolean {
        val text = runCatching { PayloadCodec.encode(payload) }.getOrNull() ?: return false
        if (text.length > PayloadCodec.MAX_ENCODED_CHARS) return false
        return withContext(Dispatchers.Default) {
            synchronized(lock) {
                val handle = voiceSignals.handle()
                if (status.value != MlsSessionStatus.CONNECTED_MLS_VERIFIED || handle == null ||
                    peerDevice != handle.peerId || peerPin != "${handle.peerId} ${handle.peerKey}" ||
                    (payload is DecryptedChatPayload.ChatMessagePayload &&
                        TextCapability.requiresUnicode(payload.content) && !mutableUnicodePeer.value)) false
                else {
                    val reply = runCatching { NativeBridge.nativeChatSend(text) }.getOrDefault("FAIL: the MLS engine did not answer")
                    if (reply.startsWith("OK|")) { report.sent(payload); true }
                    else { report.sendFailed(reply.removePrefix("FAIL: ")); false }
                }
            }
        }
    }

    override fun setIncomingPayloadListener(listener: (String, DecryptedChatPayload) -> Unit) {
        this.listener = listener
    }

    override fun setIncomingReplayListener(listener: (String, DecryptedChatPayload.ChatMessagePayload, Long, (Boolean) -> Unit) -> Unit) {
        replayListener = listener
    }

    /** Called when the chat screen goes away for good (the app was closed). */
    override fun closeSession() {
        listener = null
        replayListener = null
        synchronized(lock) { replayRetry?.cancel(); replayRetry = null; replayInFlight.clear() }
        when (mutableConnection.value) {
            is ConnectionState.Connected -> endChat()
            is ConnectionState.Hosting -> stopWaiting()
            // A comparison left open ends by itself after two minutes, telling the other phone.
            else -> Unit
        }
    }

    private fun begin(
        first: ConnectionState,
        role: String,
        notice: String,
        calling: String? = null,
        answeringRing: Boolean = false,
        run: (identityText: String, pins: String) -> String,
    ): String? = synchronized(lock) {
        NativeBridge.load()?.let { return@synchronized it }
        if (!running.compareAndSet(false, true)) return@synchronized "A chat is already starting or open on this phone."
        val generation = ++sessionGeneration
        // Keep the waiting conversation selected during connection setup. Its messages may only
        // leave after the verified peer is checked in OPEN.
        mutableUnicodePeer.value = false
        stopRequested = false
        via = if ((first as? ConnectionState.Hosting)?.internet == true || (first as? ConnectionState.Joining)?.internet == true) {
            VIA_INTERNET
        } else {
            VIA_WIFI
        }
        report.start(role)
        peerDevice = null
        pendingCard = null
        stopNote = null
        endedForInactivity = false
        callingDevice = calling
        answering = answeringRing
        mutableConnection.value = first
        status.value = MlsSessionStatus.AWAITING_MLS_WELCOME_OR_KEYPACKAGE
        description.value = "$notice."
        ChatConnectionService.show(app, notice)
        thread(name = "secretmessage-wifi-chat") {
            val result = try {
                val identityText = identity.loadOrCreate()
                run(identityText, identity.pins())
            } catch (failure: Throwable) {
                "FAIL: ${failure.javaClass.simpleName} while starting the chat: ${failure.message.orEmpty()}"
            }
            finish(result)
        }
        scope.launch {
            while (running.get() && sessionGeneration == generation) {
                poll(generation)
                delay(POLL_MILLIS)
            }
        }
        null
    }

    private fun poll(generation: Long) {
        synchronized(lock) {
            if (!running.get() || sessionGeneration != generation) return
            if (stopRequested && mutableConnection.value is ConnectionState.Hosting) {
                runCatching { NativeBridge.nativeCancelHostWait() }
            }
            val promptText = runCatching { NativeBridge.nativeSafetyPrompt() }.getOrDefault("")
            SafetyPrompt.parse(promptText)?.let { showPrompt(it) }
            drainEvents()
            checkChatAwayLocked(SystemClock.elapsedRealtime())
        }
    }

    /** Shows how the relay connection is doing while this phone hosts or joins. */
    private fun showLink(text: String) {
        synchronized(lock) {
            val current = mutableConnection.value
            if (current is ConnectionState.Hosting && !current.stopping) {
                mutableConnection.value = current.copy(link = text)
            } else if (current is ConnectionState.Joining) {
                mutableConnection.value = current.copy(link = text)
            }
        }
    }

    private fun showPrompt(prompt: SafetyPrompt) {
        val current = mutableConnection.value
        if (current is ConnectionState.Comparing && current.prompt.code == prompt.code) return
        if (current is ConnectionState.Connected || current is ConnectionState.Ending) return
        mutableConnection.value = ConnectionState.Comparing(prompt)
        status.value = MlsSessionStatus.VERIFYING_MLS_EPOCH_AUTHENTICATION
        description.value = "Compare the safety code with the other phone."
        report.prompted(prompt)
        ChatConnectionService.update(app, "Compare the safety code")
        // Owner choice for 1.1.0: a remembered phone with an unchanged key connects without the
        // comparison. A new phone or a changed key still needs both people to compare the code.
        if (prompt.peerStatus == PeerStatus.KNOWN) answer(true)
    }

    private fun drainEvents() {
        repeat(MAX_EVENTS_PER_POLL) {
            val event = runCatching { NativeBridge.nativeChatPoll() }.getOrDefault("")
            if (event.isEmpty()) return
            handleEvent(event)
        }
    }

    private fun handleEvent(event: String) {
        val kind = event.substringBefore('|')
        val rest = event.substringAfter('|', "")
        when (kind) {
            "OPEN" -> {
                // A chat opened, so any request still showing has been answered by events. Leaving
                // it pending kept the other phone's ring going after this one had already connected
                // — the owner ended a call and the other phone kept ringing.
                Rings.dismiss(app)
                val verifiedPeer = runCatching { NativeBridge.nativeTakeVerifiedPeer() }.getOrDefault("")
                val expected = awayPeer
                if (expected != null && verifiedPeer.substringBefore(' ') != expected) {
                    // Never flush the selected conversation into a different authenticated peer.
                    stopRequested = true
                    runCatching { NativeBridge.nativeChatEnd() }
                    return
                }
                if (verifiedPeer.isNotEmpty()) identity.remember(verifiedPeer)
                val prompt = (mutableConnection.value as? ConnectionState.Comparing)?.prompt
                    ?: SafetyPrompt("", PeerStatus.NEW, verifiedPeer.substringBefore(' '))
                openDoorbell(verifiedPeer.substringBefore(' ').ifEmpty { prompt.peerDevice })
                // Publish the verified handle before notifying the UI that chat is open.
                voiceSignals.openVerified(verifiedPeer)
                if (BuildConfig.VIDEO_CALL_AVAILABLE) videoSignals.openVerified(verifiedPeer)
                val attachmentHandle = attachmentSignals.openVerified(verifiedPeer)
                status.value = MlsSessionStatus.CONNECTED_MLS_VERIFIED
                // Listen for invitations even when the chat panel is not displayed. This creates
                // no media and accepts nothing; the matching verified handle is checked again.
                videoSignals.handle()?.let { videoHandle ->
                    scope.launch(Dispatchers.Main) {
                        if (status.value == MlsSessionStatus.CONNECTED_MLS_VERIFIED && videoSignals.handle() == videoHandle)
                            VideoCallHolders.obtain(app, this@LanChatSession, videoHandle)
                    }
                }
                // openDoorbell posted the conversation selection first. Replay on main after it.
                scope.launch(Dispatchers.Main) { replayAwayForCurrentPeer() }
                // Anything typed while this phone was away now has a verified session to travel
                // in, so it is sent here rather than waiting for the next message to carry it.
                voiceSignals.handle()?.peerId?.let { onVerified?.invoke(it) }
                // Only this verified session may advertise. A short retry handles the other phone
                // opening a little later; silence remains unsupported, never assumed compatible.
                voiceSignals.handle()?.let { handle ->
                    scope.launch {
                        repeat(5) {
                            synchronized(lock) {
                                if (status.value != MlsSessionStatus.CONNECTED_MLS_VERIFIED || voiceSignals.handle() != handle) return@launch
                                runCatching { NativeBridge.nativeChatSend(TextCapability.announcement) }
                            }
                            delay(2_000)
                        }
                    }
                }
                mutableAttachments.value = attachmentHandle?.let { handle ->
                    runCatching {
                        AttachmentUiController(app, attachmentSignals, handle, enabled = { features.choices.value.files &&
                                !AppSwitches.blocked(AppSwitches.frozen(app), AppSwitches.Action.SEND_MESSAGE) &&
                                attachmentPinFor(handle.peerId) == "${handle.peerId} ${handle.peerKey}" },
                            durableReceiverFactory = { AndroidAttachmentQueueStorage.open(app).receiver(handle) },
                            onDurableArrived = { snapshot, alreadyCompleted ->
                                val pin = "${handle.peerId} ${handle.peerKey}"
                                attachmentMailbox.retryDownloads(pin)
                                attachmentMailbox.refresh(pin)
                                if (!alreadyCompleted && !chatVisible) ArrivedAttachment.announce(app, snapshot.voice, snapshot.name)
                            }, onQueueDelivered = {
                                attachmentMailbox.refresh("${handle.peerId} ${handle.peerKey}")
                            }, automaticDownload = { features.choices.value.autoDownload },
                            onOffersChanged = { attachmentMailbox.refresh("${handle.peerId} ${handle.peerKey}") })
                    }.getOrNull()
                        ?.also { controller ->
                            controller.encryptedStore = store
                            controller.worker.onPendingDurableOffer = { pending ->
                                if (!pending) ArrivedAttachment.cancelRequest(app)
                                else {
                                    val away = synchronized(lock) { !appVisible || !chatVisible }
                                    if (away) ArrivedAttachment.request(app)
                                }
                            }
                            // Owner request: a voice note or file must not need the chat to be open
                            // to make itself known. Only announce when the chat is actually away.
                            controller.onArrivedWhileAway = { voice, name ->
                                if (!chatVisible) ArrivedAttachment.announce(app, voice, name)
                            }
                        }
                }
                // Capability is announced only when the peer-bound durable controller exists.
                // Retry while this exact session remains current: either side may open slightly later.
                val durableController = mutableAttachments.value
                if (durableController != null && attachmentHandle != null) scope.launch {
                    while (true) {
                        val current = synchronized(lock) {
                            if (status.value != MlsSessionStatus.CONNECTED_MLS_VERIFIED ||
                                attachmentSignals.handle() != attachmentHandle || mutableAttachments.value !== durableController) false
                            else {
                                if (features.choices.value.files && !AppSwitches.blocked(AppSwitches.frozen(app), AppSwitches.Action.SEND_MESSAGE))
                                    {
                                        attachmentSignals.announceManual(attachmentHandle)
                                        attachmentSignals.announceResume(attachmentHandle)
                                    }
                                true
                            }
                        }
                        if (!current) break
                        delay(20_000)
                    }
                }
                awayPeer = null
                connectionWanted = false
                awayPoll?.cancel(); awayPoll = null; awayPollGeneration++
                mutableConnection.value = ConnectionState.Connected(prompt)
                // A chat is open: start asking whether the other phone is still there, when the
                // person asked for that. Without it, a chat whose far end went silent would sit
                // here blocking every later chat until somebody opened the screen.
                if (AppSwitches.stopOnRestart(app) && AppSwitches.stopOnRestartAvailable(AppSwitches.frozen(app))) {
                    ChatAwayAlarm.scheduleLiveness(app)
                }
                description.value = connectedDescription(prompt)
                report.connected()
                ChatConnectionService.update(app, "Chat open")
            }
            "RECEIVED" -> {
                val text = rest.substringAfter('|', "")
                // Anything at all from the other phone means it is alive. The liveness watchdog
                // reads this, so a chat cannot be ended as "silent" while the other phone is
                // plainly still sending.
                lastPeerActivity = SystemClock.elapsedRealtime()
                // A doorbell card is for this app, never for the chat.
                PayloadCodec.decodeCard(text)?.let { card ->
                    report.cardReceived()
                    val device = peerDevice
                    if (device == null) pendingCard = card else contacts.saveCard(device, card)
                    return
                }
                if (TextCapability.isAnnouncement(text)) {
                    if (status.value == MlsSessionStatus.CONNECTED_MLS_VERIFIED && voiceSignals.handle() != null && !mutableUnicodePeer.value) {
                        mutableUnicodePeer.value = true
                        // Messages queued offline could require Unicode. The first flush may have
                        // run before this capability announcement arrived, so try them again now.
                        voiceSignals.handle()?.peerId?.let { onVerified?.invoke(it) }
                    }
                    return
                }
                if (attachmentSignals.receiveCapability(attachmentSignals.handle(), text)) {
                    // Only an announcement inside this verified handle can wake the sender's
                    // peer-pinned outbox after the receiver advertises its durable capability.
                    mutableAttachments.value?.worker?.wakeOutbox()
                    return
                }
                if (voiceSignals.receive(text) ||
                    (BuildConfig.VIDEO_CALL_AVAILABLE && videoSignals.receive(text)) ||
                    attachmentSignals.receive(text)
                ) return
                val payload = PayloadCodec.decode(text)
                if (payload != null && PayloadValidator.isValidPayload(payload)) {
                    report.received(payload)
                    // Capture the full verified pin before dispatch to the UI thread.
                    val sender = voiceSignals.handle()?.takeIf {
                        status.value == MlsSessionStatus.CONNECTED_MLS_VERIFIED && it.peerId == peerDevice
                    }
                    if (sender != null) {
                        val pin = "${sender.peerId} ${sender.peerKey}"
                        val handled = listener != null && appVisible && chatVisible
                        if (payload is DecryptedChatPayload.ChatMessagePayload) {
                            // Stage first: a visible screen can still point at the wrong conversation,
                            // and its asynchronous save may fail. Never consume before commit.
                            val entry = AwayInbox.add(payload, pin, contacts.find(sender.peerId)?.name)
                            if (entry != null) {
                                if (!handled) runCatching {
                                    replayListener?.invoke(pin, payload, entry.expiresAtElapsed()) { saved ->
                                        if (saved) AwayInbox.markPersisted(entry)
                                    }
                                }
                                scope.launch(Dispatchers.Main) {
                                    if (handled) replayAwayForCurrentPeer() else AwayInboxSweeper.start(app)
                                }
                            }
                        } else listener?.invoke(pin, payload)
                    }
                } else {
                    report.refused()
                }
            }
            "DELIVERED" -> report.engineAcknowledged()
            "ENDED" -> {
                // ENDED precedes return from the blocking native call. Do not release running or
                // start another native session until the old session and relay cleanup return.
                report.chatEnded(rest)
                val device = peerDevice
                val reconnect = SessionText.shouldReconnect(
                    summary = rest,
                    remembered = device != null && contacts.find(device) != null,
                    verified = status.value == MlsSessionStatus.CONNECTED_MLS_VERIFIED,
                    open = mutableConnection.value is ConnectionState.Connected,
                    stopRequested = stopRequested, inactive = endedForInactivity,
                    replacing = queuedAnswer != null,
                    frozen = AppSwitches.blocked(AppSwitches.frozen(app), AppSwitches.Action.START_CHAT),
                )
                if (reconnect) {
                    awayPeer = device
                    connectionWanted = true
                }
                voiceSignals.close()
                videoSignals.close()
                closeAttachments()
                status.value = MlsSessionStatus.DISCONNECTED
                mutableConnection.value = ConnectionState.Ending(SessionText.chatEnd(rest))
            }
            else -> Unit
        }
    }

    // Only the blocking native worker calls this, after its run (including relay cleanup) returns.
    private fun finish(result: String) {
        val resumeWaiting = synchronized(lock) {
            drainEvents()
            voiceSignals.close()
            videoSignals.close()
            closeAttachments()
            awaySince = null
            ChatAwayAlarm.cancel(app)
            // Stop the old service before allowing a new session to start, or the old teardown
            // can stop the service started by the replacement session.
            ChatConnectionService.stop(app)
            stopRequested = false
            if (result.startsWith("PASS")) {
                runCatching { NativeBridge.nativeTakeVerifiedPeer() }.getOrNull()
                    ?.takeIf { it.isNotEmpty() }
                    ?.let { identity.remember(it) }
            }
            report.finished(SessionText.forReport(result, internet = via == VIA_INTERNET))
            val next = queuedAnswer?.takeIf { !it.expired() }
            queuedAnswer = null
            val waiting = awayPeer
            mutableConnection.value = if (waiting != null && connectionWanted && next == null) {
                ConnectionState.Connected(SafetyPrompt("", PeerStatus.KNOWN, waiting))
            } else ConnectionState.Idle(if (next != null) null else shownResult(result))
            contacts.refresh()
            status.value = if (result.startsWith("FAIL")) MlsSessionStatus.ERROR else MlsSessionStatus.DISCONNECTED
            description.value = IDLE_DESCRIPTION
            running.set(false)
            // Reserve a queued answer under the same lock as begin(), so a competing start cannot
            // slip in between releasing the old session and answering its already accepted ring.
            if (next != null) {
                val problem = joinRelay(next.invite.room, next.invite.token, ANSWER_ROLE, answeringRing = true)
                if (problem != null) mutableConnection.value = ConnectionState.Idle(problem)
                null
            } else waiting?.takeIf { connectionWanted }
        }
        // The previous native session and relay cleanup have returned before this retry starts.
        if (resumeWaiting != null) startAwayPolling(resumeWaiting)
    }

    /** The line the start screen shows after a session, with wording for calls. */
    private fun shownResult(result: String): String {
        val note = stopNote
        return when {
            endedForInactivity -> "The chat ended after 3 minutes away. Start a chat to continue."
            note != null && !result.startsWith("PASS") -> note
            callingDevice != null && result.contains("Nobody joined") -> CALL_NO_ANSWER
            answering && result.contains("no longer waiting") -> ANSWER_TOO_LATE
            else -> SessionText.lastResult(result, report.chatSummary())
        }
    }

    /**
     * The chat opened with [device]: remember it in the contact list and send this phone's
     * doorbell card inside the MLS session, so the two phones can call each other later.
     */
    private fun openDoorbell(device: String) {
        if (device.isEmpty()) return
        peerDevice = device
        // A chat now belongs to a saved contact, so load whatever history that contact already has.
        // Set by the activity; a session with no callback simply keeps the in-memory behaviour.
        onPeerOpened?.invoke(device)
        contacts.refresh()
        pendingCard?.let { contacts.saveCard(device, it) }
        pendingCard = null
        val card = runCatching { PayloadCodec.encodeCard(contacts.ownCard()) }.getOrNull() ?: return
        val reply = runCatching { NativeBridge.nativeChatSend(card) }.getOrDefault("")
        if (reply.startsWith("OK|")) report.cardSent()
    }

    private fun connectedDescription(prompt: SafetyPrompt): String {
        val which = when (prompt.peerStatus) {
            PeerStatus.KNOWN -> "the remembered phone"
            PeerStatus.CHANGED -> "the phone whose key changed"
            PeerStatus.NEW -> "the new phone"
        }
        val device = if (prompt.peerDevice.isEmpty()) "" else " (device ${PeerPins.formatDeviceId(prompt.peerDevice)})"
        return "Connected $via to $which$device."
    }

    companion object {
        private const val POLL_MILLIS = 120L
        private const val MAX_EVENTS_PER_POLL = 200
        const val IDLE_DESCRIPTION = "Not connected."

        /** A host waits as long as on the same Wi-Fi; a guest only until the relay pairs the phones. */
        private const val HOST_WAIT_MILLIS = 3 * 60_000L
        private const val GUEST_WAIT_MILLIS = 30_000L
        private const val VIA_INTERNET = "over the Internet relay"
        private const val VIA_WIFI = "over Wi-Fi"
        const val WIFI_LINK = "Same Wi-Fi only: the other phone connects straight to this phone."
        const val WIFI_CONNECTION = "Same Wi-Fi (direct connection)"
        const val RING_DELIVERED = "Request sent to the other phone's relay. Waiting for an answer…"
        const val RING_OFFLINE =
            "Not reachable now: the other phone is offline or not ready for chats. Try again later or send an invite."
        const val RING_BUSY = "Too many calls to this phone. Wait a minute and try again."
        const val RING_FAILED = "Could not reach the relay to call the other phone. Check that this phone is online."
        const val CALL_NO_ANSWER = "No answer. Try again later or send an invite."
        /** Said when a remembered phone has never shared its doorbell, so no ring can reach it. */
        const val DOORBELL_MISSING_NOTE =
            "This phone has not shared its doorbell yet. Start a chat with an invite, and it will " +
                "be able to be reached next time."
        /** Said when one chat is already open: the one-chat rule, with the way out. */
        const val CHAT_OPEN_NOTE = "A chat is already open on this phone. End it first, then start this one."
        const val PEER_SILENT_NOTE =
            "The other phone stopped answering, so this chat was ended. Start it again when it is back."
        const val ANSWER_TOO_LATE = "The other phone stopped calling. Tap Chat to call it back."
        private const val BUSY_NOTE = "A chat is already starting or open on this phone."
        private const val ANSWER_ROLE = "guest, answering a remembered phone"
    }
}

/** The single chat session of this app process. */
internal object WifiChat {
    @Volatile
    private var session: LanChatSession? = null

    /** Alarm receivers must never create a new session or restart a chat after process death. */
    fun existing(): LanChatSession? = session

    fun session(context: Context): LanChatSession =
        session ?: synchronized(this) {
            session ?: LanChatSession(context.applicationContext).also { session = it }
        }
}

/** Finds this phone's private Wi-Fi (or Ethernet) IPv4 address for the invite. */
internal object LocalNetwork {
    fun privateIpv4(): String {
        val interfaces = NetworkInterface.getNetworkInterfaces()
            ?: throw IllegalStateException("No active network was found. Connect to Wi-Fi first.")
        for (network in interfaces.toList()) {
            if (!network.isUp || network.isLoopback) continue
            val name = network.name.lowercase(Locale.ROOT)
            val local = listOf("wlan", "wifi", "eth", "en", "ap", "swlan").any { name.startsWith(it) }
            if (!local) continue
            for (address in network.inetAddresses.toList()) {
                val text = address.hostAddress ?: continue
                if (address is Inet4Address && InviteLink.isPrivateIpv4(text)) return text
            }
        }
        throw IllegalStateException(
            "No private Wi-Fi address was found. Connect both phones to the same Wi-Fi and turn off any VPN.",
        )
    }
}
