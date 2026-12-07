package com.rpideas.secretmessage.wifitest

import android.Manifest
import android.app.ActivityManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.rpideas.secretmessage.preview.BuildConfig
import com.rpideas.secretmessage.preview.chat.ChatViewModel
import com.rpideas.secretmessage.preview.security.AppLockAvailability
import com.rpideas.secretmessage.preview.security.AppLockController
import kotlin.concurrent.thread

/**
 * Secret Message: the WhisperPad product screens connected to another phone through the mls-rs MLS
 * session, over the Internet through the owner's relay or directly on the same Wi-Fi, after both
 * people confirm the safety code. Published from 1.0.0 at the owner's request (17 October 2026)
 * without an independent security review, which the app and its release notes say plainly.
 */
class WifiTestActivity : FragmentActivity(), ConnectActions {
    private lateinit var session: LanChatSession
    private lateinit var contactBook: ContactBook
    private lateinit var chatViewModel: ChatViewModel
    private lateinit var appLock: AppLockController
    private var pendingInvite by mutableStateOf<String?>(null)
    private var pendingShare by mutableStateOf<SharedInbox.Received?>(null)
    private var notice by mutableStateOf<String?>(null)
    private var engineInfo by mutableStateOf("")
    private var settingsMessage by mutableStateOf<String?>(null)
    private var readyEnabled by mutableStateOf(true)
    private var calculatorEnabled by mutableStateOf(false)
    private var calculatorLocked by mutableStateOf(false)
    private var screenshotsAllowed by mutableStateOf(false)
    private var screenForeground by mutableStateOf(false)
    private var deferredRing: Intent? = null
    private var resumeCount by mutableIntStateOf(0)
    private var askedForNotifications = false
    private var choosingFor: AttachmentUiController? = null
    private var choosingPin: String? = null
    private var choosingLifetime: Long = 10_080L
    private var savingFor: AttachmentUiController? = null
    private val temporaryViews = mutableListOf<Pair<AttachmentUiController, java.io.File>>()
    private val chooseAttachment = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val owner = choosingFor; choosingFor = null
        val pin = choosingPin; choosingPin = null
        val lifetime = choosingLifetime
        if (uri != null && pin != null) {
            val mailbox = session.attachmentMailbox
            if (session.attachmentPinFor(pin.substringBefore(' ')) != pin || !session.features.choices.value.files ||
                AppSwitches.blocked(AppSwitches.frozen(this), AppSwitches.Action.SEND_MESSAGE)) {
                mailbox.notice(pin, "Could not save the attachment. Check its size and available storage, then retry.")
            } else {
                mailbox.notice(pin, "Saving file on this phone…")
                val accepted = mailbox.enqueueDocument(pin, uri, lifetime) { result ->
                    mailbox.notice(pin, when (result) {
                        is OfflineAttachmentQueue.Result.Saved -> "File saved here and waiting to send. Both phones may need an update."
                        is OfflineAttachmentQueue.Result.Failed -> result.reason
                    })
                }
                if (!accepted) mailbox.notice(pin, "Could not save the attachment. Check its size and available storage, then retry.")
            }
        } else if (uri != null && owner != null && session.attachments.value === owner) {
            if (!owner.send(uri)) notice = "Could not prepare the file. Check its size and storage, then retry."
        } else if (uri != null) notice = "Could not save the attachment. Check its size and available storage, then retry."
    }
    private val saveAttachment = registerForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val owner = savingFor; savingFor = null
        if (uri != null && owner != null && session.attachments.value === owner) owner.save(uri)
    }
    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            // The chat works either way; without notifications the connection service is just not shown.
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        choosingPin = savedInstanceState?.getString("attachment-picker-pin")
        choosingLifetime = savedInstanceState?.getLong("attachment-picker-lifetime", 10_080L) ?: 10_080L
        // Start protected before any content is drawn. A debug-only emulator test may opt out;
        // the saved/default capture choice applies only when unlocked and in the foreground.
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        val syntheticScreenshot = BuildConfig.DEBUG &&
            Build.HARDWARE in setOf("ranchu", "goldfish") &&
            intent.getBooleanExtra("com.rpideas.secretmessage.TEST_SCREENSHOTS", false)
        screenshotsAllowed = ScreenshotSettings.allowed(this)
        Tr.init(this)
        // On process start, discard partial private attachment cache from a prior interrupted chat.
        AttachmentCache.ensureCleared(java.io.File(cacheDir, "secret-attachments"))
        VoiceNoteCache.ensureCleared(this)
        calculatorEnabled = BuildConfig.CALCULATOR_MODE_AVAILABLE && CalculatorMode.enabled(this)
        calculatorLocked = calculatorEnabled
        runCatching { CalculatorMode.syncLauncher(this) }
        updateTaskAppearance()
        NotificationAppearance.refresh(this)
        // 1.3.1 made the message channel silent. Android cannot remove a channel's sound, so the
        // channel id changed; the old one is deleted here so the phone's notification settings show
        // one message channel, not two.
        LegacyChannels.drop(this)
        session = WifiChat.session(this)
        contactBook = Contacts.book(this)
        readyEnabled = ReadyMode.enabled(this)
        val factory = object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                @Suppress("UNCHECKED_CAST")
                return ChatViewModel(application, session) as T
            }
        }
        chatViewModel = ViewModelProvider(this, factory)[ChatViewModel::class.java]
        // The encrypted store is installed only here, in the app that keeps a history. The preview
        // build leaves it null and keeps its "nothing is ever written down" behaviour.
        val conversationStore = EncryptedConversationStore(this)
        chatViewModel.conversationStore = conversationStore
        // Deletions that could not be delivered wait here, encrypted, until the other phone is back.
        chatViewModel.deletionJournal = EncryptedDeletionJournal(this)
        // The chat knows a conversation by its hashed key; the journal needs the device ID itself.
        chatViewModel.peerLookup = { key -> conversationStore.deviceFor(key) }
        chatViewModel.peerPinLookup = session::attachmentPinFor
        // A deletion must erase the stored voice note or file too, not just the message text.
        chatViewModel.attachmentEraser = { assetKey -> EncryptedMessageStore(this).deleteAsset(assetKey) }
        session.onPeerOpened = { device -> runOnUiThread { chatViewModel.openConversation(device) } }
        // Messages typed while the other phone was away go out the moment the session is verified.
        session.onVerified = { device -> runOnUiThread { chatViewModel.flushQueuedForPeer(device) } }
        appLock = AppLockController(this)
        appLock.lockForStart(chatViewModel.settings.value.appLockEnabled)
        engineInfo = NativeBridge.load()
            ?: runCatching { NativeBridge.nativeEngineInfo() }
                .getOrElse { "The MLS engine did not answer (${it.javaClass.simpleName})." }
        acceptInvite(intent)
        // A configuration change re-creates the activity with the same intent: answer only once.
        if (savedInstanceState == null) handleRingIntent(intent)
        // Something shared into Phone to Phone from another app. Read here, and acted on once the
        // chat has opened (if a chat is open at all) — a shared photo has nowhere to go without one.
        if (savedInstanceState == null) handleShare(intent)
        // The app is on screen, so Android allows starting ready mode now.
        ChatConnectionService.ensureReady(this)
        setContent {
            val locked = (calculatorEnabled && calculatorLocked) || appLock.locked
            val secure = ScreenshotPolicy.secure(screenshotsAllowed, screenForeground, locked, syntheticScreenshot)
            SideEffect { applyScreenshotProtection(secure) }
            if (calculatorEnabled && calculatorLocked) {
                CalculatorScreen(onUnlock = {
                    calculatorLocked = false
                    if (!appLock.onResume(chatViewModel.settings.value.appLockEnabled)) turnOffUnavailableLock()
                    deferredRing?.let { acceptRing(it) }
                    deferredRing = null
                })
            } else {
                // Owner request, 1.1.0: an incoming chat request is answered on a full-screen
                // surface with Answer and Decline, like a phone call, instead of making the person
                // find the chat menu first. It only appears when this activity was opened for that
                // ring, so it can never cover an existing chat or call.
                val incomingRing = if (intent?.action == RingNotifier.ACTION_ANSWER) {
                    Rings.pending.value?.takeIf { !it.expired() }
                } else null
                if (incomingRing != null) {
                    IncomingCallScreen(
                        ring = incomingRing,
                        savedLabel = contactBook.find(incomingRing.invite.contact.deviceId)?.name,
                        discreet = NotificationAppearance.discreet(this),
                        onAnswer = { Rings.countAnswer(); acceptRing(Intent(this, WifiTestActivity::class.java)
                            .setAction(RingNotifier.ACTION_ANSWER)
                            .putExtra(RingNotifier.EXTRA_RING_ID, incomingRing.id)) },
                        onDecline = { Rings.dismiss(this) },
                    )
                } else WifiTestApp(
                    viewModel = chatViewModel,
                    session = session,
                    contactBook = contactBook,
                    appLock = appLock,
                    versionLabel = BuildConfig.VERSION_NAME,
                    engineInfo = engineInfo,
                    pendingInvite = pendingInvite,
                    pendingShare = pendingShare,
                    onCancelShare = { pendingShare = null; notice = null },
                    onConfirmSharedFile = ::confirmSharedFile,
                    onAddSharedText = ::addSharedText,
                    notice = notice,
                    settingsMessage = settingsMessage,
                    readyEnabled = readyEnabled,
                    calculatorEnabled = calculatorEnabled,
                    screenshotsAllowed = screenshotsAllowed,
                    onScreenshotsAllowed = { allowed -> setScreenshotSetting(allowed) },
                    onCalculatorEnabled = {
                        calculatorEnabled = it
                        updateTaskAppearance()
                        NotificationAppearance.refresh(this)
                    },
                    resumeCount = resumeCount,
                    actions = this,
                    onUnlockRequest = ::requestUnlock,
                    onAppLockToggle = ::toggleAppLock,
                    onChooseAttachment = { pin ->
                        choosingPin = pin
                        choosingLifetime = chatViewModel.settings.value.lifetimeSeconds
                        choosingFor = if (pin == null) session.attachments.value else null
                        if (pin != null || choosingFor != null) chooseAttachment.launch(arrayOf("*/*"))
                    },
                    onSaveAttachment = { name ->
                        savingFor = session.attachments.value
                        if (savingFor != null) saveAttachment.launch(AttachmentUiController.safeName(name))
                    },
                    onOpenAttachment = ::openReceivedAttachment,
                    onShareAttachment = ::shareReceivedAttachment,
                    onSettingsClosed = { settingsMessage = null },
                )
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("attachment-picker-pin", choosingPin)
        outState.putLong("attachment-picker-lifetime", choosingLifetime)
        super.onSaveInstanceState(outState)
    }

    /** Called only after the local user confirms enabling capture. */
    internal fun setScreenshotSetting(allowed: Boolean): Boolean {
        if (!allowed) {
            applyScreenshotProtection(true)
            screenshotsAllowed = false
        }
        val saved = runCatching { ScreenshotSettings.setAllowed(this, allowed) }.getOrDefault(false)
        if (saved) {
            screenshotsAllowed = allowed
        } else {
            // SharedPreferences may update its in-memory value even when the disk write fails.
            screenshotsAllowed = false
            applyScreenshotProtection(true)
            runCatching { ScreenshotSettings.setAllowed(this, false) }
            settingsMessage = "Could not save the screen capture setting. Capture is blocked for now; check the setting again after restarting."
        }
        return saved
    }

    private fun applyScreenshotProtection(secure: Boolean) {
        // Recheck lifecycle and locks: a queued Compose side effect must never undo onPause's guard.
        if (secure || !screenForeground || (calculatorEnabled && calculatorLocked) || appLock.locked) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    /** Recents may be controlled by the launcher/OEM; FLAG_SECURE remains best effort. */
    @Suppress("DEPRECATION")
    private fun updateTaskAppearance() {
        val icon = when {
            calculatorEnabled -> com.rpideas.secretmessage.preview.R.drawable.ic_calculator
            BuildConfig.APP_BRAND == "Secret Message" -> com.rpideas.secretmessage.preview.R.mipmap.ic_launcher
            else -> com.rpideas.secretmessage.preview.R.mipmap.ic_phone_to_phone
        }
        val label = if (calculatorEnabled) "Calculator" else BuildConfig.APP_BRAND
        runCatching {
            val drawable = requireNotNull(ContextCompat.getDrawable(this, icon)).mutate()
            val bitmap = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
            drawable.setBounds(0, 0, bitmap.width, bitmap.height)
            drawable.draw(Canvas(bitmap))
            setTaskDescription(ActivityManager.TaskDescription(label, bitmap))
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        acceptInvite(intent)
        handleRingIntent(intent)
        handleShare(intent)
    }

    /** Keep the granted URI only in memory; selecting this app never sends anything. */
    private fun handleShare(intent: Intent?) {
        val received = SharedInbox.read(intent) ?: return
        intent?.setAction(null)
        when (received) {
            is SharedInbox.Received.Unusable -> { pendingShare = null; notice = received.why }
            is SharedInbox.Received.Text -> {
                val invite = if (received.invite) SharedInbox.inviteIn(received.value) else null
                if (invite != null) { pendingShare = null; pendingInvite = invite; notice = "Invite received. Tap Join this chat." }
                else { pendingShare = received; notice = "Choose a chat to review the shared item. Nothing is sent automatically." }
            }
            is SharedInbox.Received.Files -> {
                pendingShare = received
                notice = "Choose a chat to review the shared item. Nothing is sent automatically."
            }
        }
    }

    /** Capture a full remembered pin and selected lifetime; never downgrade to a legacy transfer. */
    private fun confirmSharedFile(peer: String, pin: String, uri: Uri): String? {
        val pending = pendingShare as? SharedInbox.Received.Files
        if (pending?.uris?.singleOrNull() != uri || !screenForeground || appLock.locked ||
            (calculatorEnabled && calculatorLocked) || !session.isSelectedAttachmentPin(pin) ||
            pin.substringBefore(' ') != peer || session.attachmentPinFor(peer) != pin ||
            !session.features.choices.value.files ||
            AppSwitches.blocked(AppSwitches.frozen(this), AppSwitches.Action.SEND_MESSAGE)) {
            return "The chat or file permissions changed. Open a remembered chat and try again."
        }
        // An exported share activity must not be tricked into reading our own private providers.
        val authority = uri.authority ?: return "The shared file is unavailable or access has expired."
        val provider = runCatching { packageManager.resolveContentProvider(authority, 0) }.getOrNull()
        if (provider?.applicationInfo?.uid == applicationInfo.uid ||
            checkUriPermission(uri, android.os.Process.myPid(), android.os.Process.myUid(), Intent.FLAG_GRANT_READ_URI_PERMISSION) != PackageManager.PERMISSION_GRANTED)
            return "The shared file is unavailable or access has expired."
        val mailbox = session.attachmentMailbox
        val lifetime = chatViewModel.settings.value.lifetimeSeconds
        mailbox.notice(pin, "Saving file on this phone…")
        val accepted = mailbox.enqueueDocument(pin, uri, lifetime) { result ->
            mailbox.notice(pin, when (result) {
                is OfflineAttachmentQueue.Result.Saved -> "File saved on this phone. Delivery requires a compatible phone with file transfers enabled."
                is OfflineAttachmentQueue.Result.Failed -> result.reason
            })
        }
        if (!accepted) return "Could not save the attachment. Check its size and available storage, then retry."
        pendingShare = null; notice = null
        return null
    }

    /** Add text as a draft, never send it; refuse rather than silently truncate the share. */
    private fun addSharedText(peer: String, text: String): String? {
        val pending = pendingShare as? SharedInbox.Received.Text
        val selected = session.waitingPeer() ?: (session.connection.value as? ConnectionState.Connected)?.prompt?.peerDevice
        if (pending?.value != text || !screenForeground || appLock.locked ||
            (calculatorEnabled && calculatorLocked) || selected != peer ||
            AppSwitches.blocked(AppSwitches.frozen(this), AppSwitches.Action.SEND_MESSAGE))
            return "The chat changed. Open the intended chat and try again."
        val old = chatViewModel.composer.value
        val next = com.rpideas.secretmessage.preview.chat.ComposerPolicy.type(old, text)
        if (com.rpideas.secretmessage.preview.chat.ComposerPolicy.textLength(next) -
            com.rpideas.secretmessage.preview.chat.ComposerPolicy.textLength(old) != text.length)
            return "The shared text does not fit in this message or contains unsupported characters."
        chatViewModel.typeText(text)
        pendingShare = null; notice = null
        return null
    }

    override fun onStart() {
        super.onStart()
        session.setAppVisible(true)
        appLock.onStart()
        // Lets RingPresentation know the app is in use, so an incoming ring is allowed to raise it.
        RingPresentation.markVisible()
        // Coming back to the app is the moment a deletion chosen while the other phone was offline
        // can finally be delivered. It is a no-op when nothing is queued.
        chatViewModel.syncPendingDeletions()
    }

    override fun onResume() {
        super.onResume()
        // Do not delete the FileProvider source immediately after startActivity: the viewer opens
        // it asynchronously. Clean it when we return, or on the next process cache cleanup.
        temporaryViews.forEach { (owner, file) -> owner.discardTemporary(file) }
        temporaryViews.clear()
        resumeCount++
        contactBook.refresh()
        chatViewModel.setForeground(true)
        if ((!calculatorEnabled || !calculatorLocked) && !appLock.onResume(chatViewModel.settings.value.appLockEnabled)) {
            turnOffUnavailableLock()
        }
        screenForeground = true
        // Foreground checks are automatic and rate-limited, including after a long pause.
        SelfUpdate.checkInBackground(this)
    }

    override fun onPause() {
        screenForeground = false
        applyScreenshotProtection(true)
        chatViewModel.setForeground(false)
        super.onPause()
    }

    override fun onStop() {
        session.setAppVisible(false)
        if (calculatorEnabled) calculatorLocked = true
        appLock.onStop(chatViewModel.settings.value.appLockEnabled)
        super.onStop()
    }

    override fun startHost() {
        askForNotificationsOnce()
        notice = session.startInternetHost()
    }

    override fun startWifiHost() {
        askForNotificationsOnce()
        notice = session.startWifiHost()
    }

    override fun shareInvite(invite: String) {
        val scope = if (invite.contains("relay=")) "one chat" else "same Wi-Fi only, one chat"
        val send = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, "${BuildConfig.APP_BRAND} invite ($scope):\n$invite")
        startActivity(Intent.createChooser(send, "Send the invite"))
    }

    override fun stopWaiting() {
        session.stopWaiting()
    }

    override fun pasteAndJoin() {
        val text = clipboardText()
        if (text.isNullOrBlank()) {
            notice = "The clipboard is empty. Copy the whole invite link from the message first."
            return
        }
        join(text)
    }

    override fun joinInvite(invite: String) { join(invite) }

    override fun joinPending() {
        val invite = pendingInvite ?: return
        pendingInvite = null
        join(invite)
    }

    override fun answer(codesMatch: Boolean) {
        session.answer(codesMatch)
    }

    override fun copyReport() {
        val clipboard = getSystemService(ClipboardManager::class.java) ?: return
        clipboard.setPrimaryClip(ClipData.newPlainText("${BuildConfig.APP_BRAND} connection report", buildReport()))
        settingsMessage = "Connection report copied. It holds counts only, no messages."
    }

    override fun resetKey() {
        settingsMessage = "Creating a new key…"
        thread(name = "secretmessage-wifi-reset-key") {
            val message = session.resetKey()
            runOnUiThread { settingsMessage = message }
        }
    }

    override fun forgetPhones() {
        settingsMessage = session.forgetPhones()
    }

    override fun callContact(deviceId: String) {
        if (refusedWhenFrozen(AppSwitches.Action.START_CALL)) return
        // Chat on a phone that is calling this phone answers that call instead of calling back.
        val ringing = Rings.pending.value?.takeIf { !it.expired() && it.invite.contact.deviceId == deviceId }
        if (ringing != null) {
            answerRing()
            return
        }
        val contact = contactBook.find(deviceId) ?: return
        askForNotificationsOnce()
        notice = session.callContact(contact)
    }

    /**
     * "Chat" asks for a chat. It used to call [callContact], so the other phone rang continuously
     * and showed an answer screen for a text conversation — the owner's bug 3.
     */
    override fun requestChat(deviceId: String) {
        if (refusedWhenFrozen(AppSwitches.Action.START_CHAT)) return
        val ringing = Rings.pending.value?.takeIf { !it.expired() && it.invite.contact.deviceId == deviceId }
        if (ringing != null) {
            answerRing()
            return
        }
        val contact = contactBook.find(deviceId) ?: return
        askForNotificationsOnce()
        // Open the saved conversation immediately, without a network query on the UI thread.
        // The session checks presence in the background and connects after peer verification.
        notice = session.openAwayChat(contact)
    }

    /**
     * A remembered phone with no doorbell gets an honest sentence and one way forward.
     *
     * Saying "not reachable" and stopping was the bug: the phone *is* reachable, with an invite, and
     * the app already knows how to send one. So this points at the button that works rather than
     * leaving the person with a dead row.
     */
    override fun explainMissingDoorbell(deviceId: String) {
        // One sentence, in one place, so the list and the session cannot tell different stories.
        notice = LanChatSession.DOORBELL_MISSING_NOTE
    }

    override fun renameContact(deviceId: String, name: String) {
        contactBook.rename(deviceId, name)
    }

    override fun forgetContact(deviceId: String) {
        if (session.busy()) {
            notice = "Wait until the chat has ended."
            return
        }
        contactBook.forget(deviceId)
        ChatConnectionService.ensureReady(this)
        notice = "Phone forgotten."
    }

    override fun answerRing() {
        if (refusedWhenFrozen(AppSwitches.Action.ANSWER_CHAT)) return
        // Answering from inside the app must silence the phone too, not only the notification path.
        ChatNotification.stopRinging(this)
        val ring = Rings.take(this, null)
        notice = if (ring == null) RING_EXPIRED else session.answerRing(ring)
    }

    override fun dismissRing() {
        Rings.dismiss(this)
    }

    override fun setReady(enabled: Boolean) {
        readyEnabled = enabled
        if (enabled) askForNotificationsOnce()
        ReadyMode.setEnabled(this, enabled)
    }

    /**
     * Refuses an action while the app is frozen, and says why.
     *
     * One helper rather than a check in each place: the point of Freeze is that nothing gets out,
     * and a rule repeated in five places is a rule with four chances to be forgotten. Ending a chat
     * is deliberately not routed through here, so Freeze can never trap someone inside the app.
     */
    private fun refusedWhenFrozen(action: AppSwitches.Action): Boolean {
        if (!AppSwitches.blocked(Freeze.isFrozen(this), action)) return false
        notice = FROZEN_NOTE
        return true
    }

    override fun openBatterySettings() {
        val power = getSystemService(PowerManager::class.java)
        val request = if (power?.isIgnoringBatteryOptimizations(packageName) == true) {
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        } else {
            // Asked only when the person taps the button in Settings.
            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))
        }
        val opened = runCatching { startActivity(request) }.isSuccess ||
            runCatching { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) }.isSuccess
        if (!opened) settingsMessage = "Android did not open its battery settings. Open Settings > Apps > Secret Message > Battery."
    }

    private fun join(inviteText: String) {
        askForNotificationsOnce()
        notice = session.join(inviteText)
    }

    /**
     * Opens the file that just arrived with the phone's own viewer, the way WhatsApp does.
     *
     * The file is handed over through a FileProvider, so the viewer gets one file, read-only, for as
     * long as it needs it — no storage permission, and no other file of this app's is reachable.
     */
    private fun openReceivedAttachment() {
        val controller = session.attachments.value ?: return
        materialiseIfNeeded(controller) { file ->
            val result = MediaOpener.open(this, file, "$packageName.files")
            notice = when (result) {
                MediaOpener.Result.Opened -> null
                MediaOpener.Result.NoViewer ->
                    "This phone has no app that opens ${file?.name?.substringAfterLast('.')?.uppercase() ?: "this file"}."
                is MediaOpener.Result.Unavailable -> result.why
            }
            result == MediaOpener.Result.Opened
        }
    }

    /** Shares the file that just arrived with another app the owner picks, as WhatsApp does. */
    private fun shareReceivedAttachment() {
        val controller = session.attachments.value ?: return
        materialiseIfNeeded(controller) { file ->
            val result = MediaOpener.share(this, file, "$packageName.files", "Send this file on")
            if (result is MediaOpener.Result.Unavailable) notice = result.why
            result == MediaOpener.Result.Opened
        }
    }

    /**
     * Gives [action] a readable file: the live receive when it is still in the cache, or a
     * decrypted temporary of the stored copy when the cache is gone. Keep it until the app resumes
     * after the viewer, because launching an activity does not mean it has read the file yet.
     */
    private fun materialiseIfNeeded(controller: AttachmentUiController, use: (java.io.File?) -> Boolean) {
        controller.openableFile()?.let { file -> use(file); return }
        val temporary = controller.materialiseStored()
        val launched = use(temporary)
        if (temporary != null) {
            if (launched) temporaryViews.add(controller to temporary)
            else controller.discardTemporary(temporary)
        }
    }

    private fun acceptInvite(intent: Intent?) {
        val data = intent?.data ?: return
        if (InviteLink.acceptsScheme(data.scheme) && data.host == InviteLink.HOST) {
            pendingInvite = data.toString()
            notice = "Invite received. Tap Join this chat."
        }
    }

    private fun handleRingIntent(intent: Intent?) {
        // Declining from the notification must stop the continuous ring immediately, and must not
        // leave the person dropped into an app they did not ask to open.
        if (intent?.action == ChatNotification.ACTION_DECLINE_CALL) {
            Rings.dismiss(this)
            if (!calculatorLocked) finish()
            return
        }
        // Opening "new message" clears the message alert; the chat itself is opened normally.
        if (intent?.action == ChatNotification.ACTION_OPEN_INBOX) {
            ChatNotification.cancelMessages(this)
            return
        }
        if (intent?.action != RingNotifier.ACTION_ANSWER) return
        if (calculatorEnabled && calculatorLocked) deferredRing = intent else acceptRing(intent)
    }

    /** Answers the chat request that the person tapped in the notification. */
    private fun acceptRing(intent: Intent?) {
        if (intent?.action != RingNotifier.ACTION_ANSWER) return
        // Answering ends the ringing sound before the chat begins.
        ChatNotification.stopRinging(this)
        val id = intent.getStringExtra(RingNotifier.EXTRA_RING_ID)
        // While connected, opening the notification shows the dialog instead of silently ending
        // an existing chat or call. The user must explicitly confirm replacement there.
        if (session.connection.value is ConnectionState.Connected &&
            Rings.pending.value?.let { it.id == id && !it.expired() } == true) return
        val ring = Rings.take(this, id)
        notice = if (ring == null) RING_EXPIRED else session.answerRing(ring)
    }

    private fun clipboardText(): String? {
        val clipboard = getSystemService(ClipboardManager::class.java) ?: return null
        val clip = clipboard.primaryClip ?: return null
        if (clip.itemCount == 0) return null
        return clip.getItemAt(0).coerceToText(this)?.toString()
    }

    private fun notificationsAllowed(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    private fun askForNotificationsOnce() {
        if (askedForNotifications || notificationsAllowed()) return
        askedForNotifications = true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun buildReport(): String {
        val abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown"
        val open = session.connection.value is ConnectionState.Connected
        val notifications = if (notificationsAllowed()) {
            "allowed"
        } else {
            "not allowed (the connection service runs without a visible notification)"
        }
        val contacts = contactBook.contacts.value
        val battery = if (getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(packageName) == true) {
            "not restricted"
        } else {
            "optimized (Android may delay chat requests)"
        }
        val ready = when {
            !ReadyMode.enabled(this) -> "off"
            !ReadyMode.wanted(this) -> "on, waiting for a remembered phone with a doorbell"
            else -> "on, doorbell ${Doorbell.link.value.name.lowercase()}"
        }
        val lines = listOf(
            "${BuildConfig.APP_BRAND} report: ${BuildConfig.VERSION_NAME}",
            "Device: ${Build.MANUFACTURER} ${Build.MODEL}",
            "Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            "ABI: $abi",
            "Engine: $engineInfo",
        ) + session.report.lines(open) + listOf(
            "This phone: ${session.identity.summary()}",
            "Remembered phones: ${contacts.size} (with a doorbell: ${contacts.count { it.card != null }})",
            "Ready for chats: $ready; connects ${Doorbell.connects}, chat requests received ${Doorbell.ringsReceived}, " +
                "refused ${Doorbell.ringsDropped}" + Doorbell.lastProblem.takeIf { it.isNotEmpty() }?.let { "; last problem: $it" }.orEmpty(),
            "Chat requests: shown ${Rings.shownCount}, answered ${Rings.answeredCount}, both phones calling " +
                "${Rings.bothCallingCount}, while busy ${Rings.busyCount}",
            "Battery: $battery",
            "Notifications: $notifications",
            "Not independently security-reviewed. Message text and drawings are not included.",
        )
        return lines.joinToString("\n")
    }

    private fun requestUnlock() {
        if (!appLock.authenticate()) turnOffUnavailableLock()
    }

    /** Returns a message to show when the lock cannot be enabled on this phone. */
    private fun toggleAppLock(enabled: Boolean): String? {
        if (!enabled) {
            chatViewModel.setAppLockEnabled(false)
            appLock.unlock()
            return null
        }
        if (appLock.availability() != AppLockAvailability.AVAILABLE) {
            return "Set a screen lock (PIN, pattern, password or biometric) in Android Settings to use the app lock."
        }
        chatViewModel.setAppLockEnabled(true)
        return null
    }

    private companion object {
        const val RING_EXPIRED = "That chat request has expired. Ask the other phone to call again."
        const val FROZEN_NOTE = "Freeze is on. Turn it off in Settings to send, call or receive."
    }

    private fun turnOffUnavailableLock() {
        chatViewModel.setAppLockEnabled(false)
        appLock.unlock(message = "App lock was turned off because this phone has no usable screen lock.")
    }
}
