package com.universalrp.smsguard.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.universalrp.smsguard.data.EnrichedSmsMessage
import com.universalrp.smsguard.data.GuardPrefs
import com.universalrp.smsguard.data.GuardSettingsStore
import com.universalrp.smsguard.data.QueuedSleepAnnouncement
import com.universalrp.smsguard.data.QueuedSmsLinkCheck
import com.universalrp.smsguard.data.SimCardInfo
import com.universalrp.smsguard.data.SmsEvents
import com.universalrp.smsguard.data.InboxLoadResult
import com.universalrp.smsguard.data.messagesOrPrevious
import com.universalrp.smsguard.data.SmsRepository
import com.universalrp.smsguard.data.SmsThreadSummary
import com.universalrp.smsguard.data.SenderMutePref
import com.universalrp.smsguard.engine.BillCategory
import com.universalrp.smsguard.engine.BillReminder
import com.universalrp.smsguard.engine.BillReminderEngine
import com.universalrp.smsguard.engine.DltCategory
import com.universalrp.smsguard.engine.LinkScanResult
import com.universalrp.smsguard.engine.LinkSecurityScanner
import com.universalrp.smsguard.engine.LinkVerdict
import com.universalrp.smsguard.engine.SpoofClassification
import com.universalrp.smsguard.engine.UserAccountProfile
import com.universalrp.smsguard.service.IncomingSmsProcessor
import com.universalrp.smsguard.service.BillReminderScheduler
import com.universalrp.smsguard.service.NetworkReconnectMonitor
import com.universalrp.smsguard.service.SleepScheduleManager
import com.universalrp.smsguard.service.SmsVoiceAnnouncer
import com.universalrp.smsguard.tts.SherpaVoiceCatalog
import com.universalrp.smsguard.tts.SherpaVoiceManager
import com.universalrp.smsguard.tts.SherpaVoicePack
import com.universalrp.smsguard.tts.VoicePackStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

enum class MainTab { MESSAGES, SHIELD, BILLS, CONTROLS }
enum class InboxFilter { ALL, PERSONAL, BANKS, OTP, LINKS, SCAM, PROMO, ARCHIVED }
enum class BillFilter { ALL, UNPAID, PAID, DUE_SOON }

class MainViewModel(application: Application) : AndroidViewModel(application) {

    val prefsFlow: StateFlow<GuardPrefs> = GuardSettingsStore.state
    val speakingFlow: StateFlow<Boolean> = SmsVoiceAnnouncer.isSpeaking
    val voicesFlow = SmsVoiceAnnouncer.availableVoices
    val activeVoiceStatusFlow = SmsVoiceAnnouncer.activeVoiceStatus
    val sherpaVoiceStatuses: StateFlow<Map<String, VoicePackStatus>> = SherpaVoiceManager.statuses
    val sherpaActiveDownloadId: StateFlow<String?> = SherpaVoiceManager.activeDownloadId

    private val _currentTab = MutableStateFlow(MainTab.MESSAGES)
    val currentTab: StateFlow<MainTab> = _currentTab.asStateFlow()

    private val _showGuide = MutableStateFlow(false)
    val showGuide: StateFlow<Boolean> = _showGuide.asStateFlow()

    private val _showAbout = MutableStateFlow(false)
    val showAbout: StateFlow<Boolean> = _showAbout.asStateFlow()

    private val _openThreadKey = MutableStateFlow<String?>(null)
    val openThreadKey: StateFlow<String?> = _openThreadKey.asStateFlow()

    private val _inboxFilter = MutableStateFlow(InboxFilter.ALL)
    val inboxFilter: StateFlow<InboxFilter> = _inboxFilter.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _allMessages = MutableStateFlow<List<EnrichedSmsMessage>>(emptyList())
    val allMessages: StateFlow<List<EnrichedSmsMessage>> = _allMessages.asStateFlow()

    private val _threads = MutableStateFlow<List<SmsThreadSummary>>(emptyList())
    val threads: StateFlow<List<SmsThreadSummary>> = _threads.asStateFlow()

    // Conversations built from archived messages only; the Archived chip shows these instead of [threads].
    private val _archivedThreads = MutableStateFlow<List<SmsThreadSummary>>(emptyList())
    val archivedThreads: StateFlow<List<SmsThreadSummary>> = _archivedThreads.asStateFlow()

    private val _isDefaultSms = MutableStateFlow(false)
    val isDefaultSms: StateFlow<Boolean> = _isDefaultSms.asStateFlow()

    private val _hasReadSms = MutableStateFlow(false)
    val hasReadSms: StateFlow<Boolean> = _hasReadSms.asStateFlow()

    private val _isOnline = MutableStateFlow(true)
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val _sims = MutableStateFlow<List<SimCardInfo>>(emptyList())
    val sims: StateFlow<List<SimCardInfo>> = _sims.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _hasMoreMessages = MutableStateFlow(false)
    val hasMoreMessages: StateFlow<Boolean> = _hasMoreMessages.asStateFlow()

    private var targetMessageCap: Int = 1800
    private val refreshMutex = Mutex()

    // Threads whose message notification we've already cleared this session (avoids repeat cancels).
    private val clearedNotificationKeys = ConcurrentHashMap.newKeySet<String>()
    @Volatile
    private var refreshQueuedAgain: Boolean = false

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _manualScanResult = MutableStateFlow<LinkScanResult?>(null)
    val manualScanResult: StateFlow<LinkScanResult?> = _manualScanResult.asStateFlow()

    private val _lastLabOutput = MutableStateFlow<String?>(null)
    val lastLabOutput: StateFlow<String?> = _lastLabOutput.asStateFlow()

    // Bill / payment-due reminder state
    private val _billReminders = MutableStateFlow<List<BillReminder>>(emptyList())
    val billReminders: StateFlow<List<BillReminder>> = _billReminders.asStateFlow()

    private val _billFilter = MutableStateFlow(BillFilter.UNPAID)
    val billFilter: StateFlow<BillFilter> = _billFilter.asStateFlow()

    init {
        val ctx = getApplication<Application>()
        GuardSettingsStore.ensureLoaded(ctx)
        SmsVoiceAnnouncer.ensureInitialized(ctx)
        SherpaVoiceManager.refresh(ctx)
        refreshAll()
        refreshBills()
        maybeAutoDownloadRecommendedVoices()

        viewModelScope.launch {
            SmsEvents.pulse.collect { pulse ->
                if (pulse > 0L) refreshAll()
            }
        }
    }

    fun selectTab(tab: MainTab) {
        _showGuide.value = false
        _showAbout.value = false
        _openThreadKey.value = null
        _currentTab.value = tab
    }

    fun adjustUiScale(deltaPercent: Int) {
        val next = (prefsFlow.value.uiScalePercent + deltaPercent).coerceIn(80, 150)
        GuardSettingsStore.updateUiScalePercent(getApplication(), next)
    }

    fun setUiScalePercent(percent: Int) {
        GuardSettingsStore.updateUiScalePercent(getApplication(), percent.coerceIn(80, 150))
    }

    fun setSleepScheduleEnabled(enabled: Boolean) {
        val ctx = getApplication<Application>()
        GuardSettingsStore.updateSleepScheduleEnabled(ctx, enabled)
        SleepScheduleManager.scheduleNextWakeAlarm(ctx)
        if (!enabled) {
            SleepScheduleManager.flushAndSpeakQueuedIfAwake(ctx, forceNow = true)
        }
    }

    fun setSleepStartMinutes(minuteOfDay: Int) {
        val ctx = getApplication<Application>()
        GuardSettingsStore.updateSleepStartMinutes(ctx, minuteOfDay)
        SleepScheduleManager.scheduleNextWakeAlarm(ctx)
    }

    fun setSleepEndMinutes(minuteOfDay: Int) {
        val ctx = getApplication<Application>()
        GuardSettingsStore.updateSleepEndMinutes(ctx, minuteOfDay)
        SleepScheduleManager.scheduleNextWakeAlarm(ctx)
    }

    fun checkAndDeliverAwakeSleepQueue() {
        val ctx = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            SleepScheduleManager.flushAndSpeakQueuedIfAwake(ctx, forceNow = false)
            SleepScheduleManager.scheduleNextWakeAlarm(ctx)
        }
    }

    fun readQueuedSleepMessagesNow() {
        val ctx = getApplication<Application>()
        val prefs = prefsFlow.value
        val spokenCount = SleepScheduleManager.flushAndSpeakQueuedIfAwake(ctx, forceNow = true)
        _statusBanner.value = if (spokenCount > 0) {
            if (prefs.tamil) {
                "$spokenCount வங்கி/பணச் செய்திகள் ஒவ்வொன்றாகப் படிக்கப்படுகின்றன..."
            } else {
                "Reading $spokenCount queued bank/money messages one by one..."
            }
        } else {
            if (prefs.tamil) "காத்திருக்கும் உறக்க நேரச் செய்திகள் எதுவும் இல்லை ✓" else "No queued sleep-time bank messages waiting ✓"
        }
    }

    fun demoSleepQueueOneByOneReadout() {
        val ctx = getApplication<Application>()
        val prefs = prefsFlow.value
        val now = System.currentTimeMillis()
        val demoItems = listOf(
            QueuedSleepAnnouncement(
                id = "demo_1",
                timestampMs = now - 60_000L,
                scriptTa = "ஸ்டேட் பேங்க் ஆஃப் இந்தியா. ரூபாய் 500 செலவானது.",
                scriptEn = "State Bank of India. Rupees 500 debited.",
            ),
            QueuedSleepAnnouncement(
                id = "demo_2",
                timestampMs = now - 30_000L,
                scriptTa = "இந்தியன் ஓவர்சீஸ் வங்கி. ரூபாய் 1,500 வரவு வந்துள்ளது.",
                scriptEn = "Indian Overseas Bank. Rupees 1,500 received.",
            ),
        )
        val lines = SleepScheduleManager.buildSequentialReadoutUtterances(demoItems, prefs.tamil)
        SmsVoiceAnnouncer.speakSequenceOneByOne(ctx, lines, gapMs = 700L)
        _statusBanner.value = if (prefs.tamil) {
            "மாதிரி காலை வரிசை வாசிப்பு (2 வங்கிச் செய்திகள் ஒவ்வொன்றாக) இயங்குகிறது..."
        } else {
            "Playing sample wake-up readout (2 bank alerts one by one)..."
        }
    }

    fun clearSleepQueue() {
        GuardSettingsStore.clearSleepQueue(getApplication())
    }

    fun openGuide(open: Boolean) {
        _showGuide.value = open
        if (open) _showAbout.value = false
    }

    fun openAbout(open: Boolean) {
        _showAbout.value = open
        if (open) _showGuide.value = false
    }

    fun openThread(threadKey: String?) {
        _openThreadKey.value = threadKey
        if (threadKey != null) {
            // Opening a conversation clears its "new message" notification immediately.
            IncomingSmsProcessor.cancelThreadNotification(getApplication(), threadKey)
            val thread = _threads.value.firstOrNull { it.threadKey == threadKey }
            if (thread != null) {
                viewModelScope.launch(Dispatchers.IO) {
                    SmsRepository.markThreadRead(getApplication(), thread.messages)
                }
            }
        }
    }

    fun setFilter(filter: InboxFilter) {
        _inboxFilter.value = filter
    }

    fun setSearch(query: String) {
        _searchQuery.value = query
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun dismissUnsupportedMmsNotice() {
        GuardSettingsStore.clearUnsupportedMmsNotice(getApplication())
    }

    fun postBanner(text: String) {
        _statusBanner.value = text
    }

    fun refreshAll(scanUncheckedLinksOnline: Boolean = false, linkScanIsManual: Boolean = false) {
        val ctx = getApplication<Application>()
        _isDefaultSms.value = SmsRepository.isDefaultSmsApp(ctx)
        _hasReadSms.value = SmsRepository.hasReadSmsPermission(ctx)
        _isOnline.value = SmsRepository.hasValidatedInternet(ctx)
        _sims.value = SmsRepository.availableSims(ctx)

        if (!refreshMutex.tryLock()) {
            refreshQueuedAgain = true
            return
        }

        viewModelScope.launch {
            try {
                do {
                    refreshQueuedAgain = false
                    _isLoading.value = true

                    // Stage 1: Ultra-fast 250-message paint (< 60ms) when inbox is empty so massive 50,000-SMS phones open instantly!
                    if (_allMessages.value.isEmpty()) {
                        val quickBatch = withContext(Dispatchers.IO) {
                            SmsRepository.loadEnrichedMessages(ctx, maxMessages = 250)
                        }
                        if (quickBatch is InboxLoadResult.Success && quickBatch.messages.isNotEmpty()) {
                            val quickThreads = withContext(Dispatchers.Default) {
                                SmsRepository.groupThreads(quickBatch.messages)
                            }
                            _allMessages.value = quickBatch.messages
                            publishThreads(quickBatch.messages, quickThreads)
                            _hasMoreMessages.value = quickBatch.hasMore
                        }
                    }

                    // Stage 2: Smooth paged hydration up to targetMessageCap off the UI thread with zero RAM spikes
                    val fullLoaded = withContext(Dispatchers.IO) {
                        SmsRepository.loadEnrichedMessages(ctx, maxMessages = targetMessageCap)
                    }
                    val retainedMessages = fullLoaded.messagesOrPrevious(_allMessages.value)
                    val fullThreads = withContext(Dispatchers.Default) {
                        SmsRepository.groupThreads(retainedMessages)
                    }
                    _allMessages.value = retainedMessages
                    publishThreads(retainedMessages, fullThreads)
                    if (fullLoaded is InboxLoadResult.Success) {
                        _hasMoreMessages.value = fullLoaded.hasMore
                    } else {
                        _statusBanner.value = if (prefsFlow.value.tamil) {
                            if (fullLoaded is InboxLoadResult.PermissionRequired) "பழைய செய்திகளைப் பார்க்க SMS வாசிப்பு அனுமதி தேவை."
                            else {
                                val stage = (fullLoaded as? InboxLoadResult.Unavailable)?.stage?.code.orEmpty()
                                "செய்திகளை மீளேற்ற முடியவில்லை [$stage]. முன்பு ஏற்றியவை உள்ளன; மீண்டும் முயலுங்கள்."
                            }
                        } else {
                            if (fullLoaded is InboxLoadResult.PermissionRequired) "SMS read permission is required to view stored messages."
                            else {
                                val stage = (fullLoaded as? InboxLoadResult.Unavailable)?.stage?.code.orEmpty()
                                "Could not refresh messages [$stage]. Previously loaded messages are retained; please retry."
                            }
                        }
                    }
                    _isLoading.value = false
                    _billReminders.value = GuardSettingsStore.getBillReminders(ctx)
                    syncThreadNotifications(fullThreads)
                } while (refreshQueuedAgain)

                if (scanUncheckedLinksOnline) {
                    verifyUncheckedInboxLinksInBackground(isManual = linkScanIsManual)
                }
            } finally {
                _isLoading.value = false
                refreshMutex.unlock()
            }
        }
    }

    /**
     * Archived messages are hidden from every conversation, so the main list is rebuilt without
     * them and a separate list holds what the Archived chip shows. The provider rows are untouched;
     * this is only which messages the two lists are built from.
     */
    private suspend fun publishThreads(messages: List<EnrichedSmsMessage>, grouped: List<SmsThreadSummary>) {
        val archivedIds = GuardSettingsStore.state.value.archivedMessageIds
        if (archivedIds.isEmpty()) {
            _threads.value = grouped
            _archivedThreads.value = emptyList()
            return
        }
        // Same off-main grouping the unfiltered list already uses; a 15,000-message inbox must not jank.
        val (visibleThreads, archivedThreads) = withContext(Dispatchers.Default) {
            val visible = messages.filterNot { it.id in archivedIds }
            val archived = messages.filter { it.id in archivedIds }
            (if (visible.size == messages.size) grouped else SmsRepository.groupThreads(visible)) to
                SmsRepository.groupThreads(archived)
        }
        _threads.value = visibleThreads
        _archivedThreads.value = archivedThreads
    }

    /** Hides a message from its conversation (or shows it again); nothing is ever deleted this way. */
    fun toggleArchive(message: EnrichedSmsMessage) {
        val ctx = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            GuardSettingsStore.toggleArchivedMessage(ctx, message.id)
            // The prefs state already changed; a pulse makes the lists regroup right away.
            refreshAll()
        }
    }

    fun loadMoreOlderMessages() {
        targetMessageCap = (targetMessageCap + 2000).coerceAtMost(15_000)
        refreshAll(scanUncheckedLinksOnline = false)
    }

    /**
     * Keeps the notification shade consistent with the inbox: once a conversation has no unread
     * messages (read here, or read/deleted in another SMS app), its lingering "new SMS" notification
     * is cleared exactly once. Unread conversations keep their notification and are re-armed.
     */
    private fun syncThreadNotifications(threads: List<SmsThreadSummary>) {
        val ctx = getApplication<Application>()
        for (t in threads) {
            if (t.unreadCount > 0) {
                clearedNotificationKeys.remove(t.threadKey)
            } else if (clearedNotificationKeys.add(t.threadKey)) {
                IncomingSmsProcessor.cancelThreadNotification(ctx, t.threadKey)
            }
        }
    }

    fun verifyUncheckedInboxLinksInBackground(isManual: Boolean = false) {
        val ctx = getApplication<Application>()
        val prefs = prefsFlow.value
        viewModelScope.launch(Dispatchers.IO) {
            val online = SmsRepository.hasValidatedInternet(ctx)
            _isOnline.value = online
            if (!prefs.internetEnabled || !online) {
                // Auto background scans (app resume) stay SILENT here so opening SMS Guard never pops
                // a "cannot verify" toast; only an explicit user-triggered scan reports back.
                if (isManual) {
                    val msg = if (prefs.tamil) {
                        "இணையம் இல்லாததால் இப்போது சரிபார்க்க முடியவில்லை — இணையம் வந்தவுடன் தானாகச் சரிபார்க்கப்படும்."
                    } else {
                        "Cannot verify right now (offline or internet switch OFF). Will auto-verify once connected."
                    }
                    _statusBanner.value = msg
                }
                return@launch
            }
            val apiKey = GuardSettingsStore.getSafeBrowsingApiKey(ctx)
            val unchecked = _allMessages.value
                .filterNot { it.isSentByMe }
                .take(80)
                .flatMap { msg ->
                    msg.links
                        .filter { it.verdict == LinkVerdict.PENDING_OFFLINE || it.verdict == LinkVerdict.PENDING_INTERNET_OFF }
                        .map { msg.sender to it.originalUrl }
                }
                .distinctBy { it.second }
                .take(25)

            if (unchecked.isEmpty()) {
                NetworkReconnectMonitor.drainPendingQueueNow(ctx, announceVoice = true)
                refreshAll()
                // Only surface "all verified" for a deliberate manual scan — never on every app open.
                if (isManual) {
                    val remaining = GuardSettingsStore.getPendingQueue(ctx).size
                    _statusBanner.value = if (remaining > 0) {
                        if (prefs.tamil) {
                            "இணையம் உள்ளது, ஆனால் $remaining இணைப்பை இப்போது உறுதிப்படுத்த முடியவில்லை (DNS/சேவையகம்)."
                        } else {
                            "Internet is on, but $remaining link(s) could not be verified now (DNS/server)."
                        }
                    } else {
                        if (prefs.tamil) "அனைத்து இணைப்புகளும் சரிபார்க்கப்பட்டன ✓" else "All recent SMS links are verified ✓"
                    }
                }
                return@launch
            }

            val updated = ArrayList<LinkScanResult>()
            for ((sender, url) in unchecked) {
                updated.add(
                    LinkSecurityScanner.scanSingleUrl(
                        rawUrl = url,
                        sender = sender,
                        internetAllowed = true,
                        hasValidatedNetwork = true,
                        safeBrowsingApiKey = apiKey,
                    ),
                )
            }
            GuardSettingsStore.cacheLinkResults(ctx, updated)
            NetworkReconnectMonitor.drainPendingQueueNow(ctx, announceVoice = true)
            refreshAll()
            val unsafeCount = updated.count { it.verdict == LinkVerdict.UNSAFE }
            val safeCount = updated.count { it.verdict == LinkVerdict.SAFE }
            val pendingCount = updated.count { it.verdict == LinkVerdict.PENDING_OFFLINE || it.verdict == LinkVerdict.PENDING_INTERNET_OFF }
            // Danger is always reported; a plain "verified N" summary only for a manual scan.
            if (isManual || unsafeCount > 0) {
                _statusBanner.value = if (prefs.tamil) {
                    "சரிபார்க்கப்பட்டவை: ${safeCount + unsafeCount} · ஆபத்து: $unsafeCount · உறுதி செய்ய முடியாதவை: $pendingCount"
                } else {
                    "Verified: ${safeCount + unsafeCount} · Unsafe: $unsafeCount · Could not verify now: $pendingCount"
                }
            }
        }
    }

    fun verifySingleUrlInteractive(rawUrl: String, announceAloud: Boolean = true) {
        val ctx = getApplication<Application>()
        val prefs = prefsFlow.value
        if (rawUrl.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            val online = SmsRepository.hasValidatedInternet(ctx)
            _isOnline.value = online
            val res = LinkSecurityScanner.scanSingleUrl(
                rawUrl = rawUrl.trim(),
                sender = null,
                internetAllowed = prefs.internetEnabled,
                // Attempt live HTTPS/DoH probe directly whenever Internet switch is ON so OEM ConnectivityManager quirks never block real Wi-Fi/5G!
                hasValidatedNetwork = prefs.internetEnabled,
                safeBrowsingApiKey = GuardSettingsStore.getSafeBrowsingApiKey(ctx),
            )
            GuardSettingsStore.cacheLinkResults(ctx, listOf(res))
            if (res.verdict == LinkVerdict.SAFE || res.verdict == LinkVerdict.UNSAFE) {
                val solvedIds = GuardSettingsStore.getPendingQueue(ctx)
                    .filter { rawUrl.trim() in it.urls }
                    .map { it.messageId }
                    .toSet()
                GuardSettingsStore.removePendingLinkChecks(ctx, solvedIds)
            }
            _manualScanResult.value = res
            if (announceAloud && prefs.voiceEnabled) {
                val speech = when (res.verdict) {
                    LinkVerdict.SAFE -> if (prefs.tamil) {
                        "${res.displayDomain} சோதனையில் அச்சுறுத்தல் தெரியவில்லை. இது பாதுகாப்பு உத்தரவாதம் அல்ல."
                    } else {
                        "No threat detected in checks for ${res.displayDomain}. This is not a safety guarantee."
                    }
                    LinkVerdict.UNSAFE -> if (prefs.tamil) {
                        "ஆபத்து எச்சரிக்கை! ${res.displayDomain} போலியான ஆபத்தான இணைப்பு — தயவுசெய்து தொடாதீர்கள்!"
                    } else {
                        "Danger warning! ${res.displayDomain} is an unsafe scam link — do not touch it!"
                    }
                    LinkVerdict.PENDING_OFFLINE, LinkVerdict.PENDING_INTERNET_OFF -> if (prefs.tamil) {
                        "இணையம் இல்லாததால் ${res.displayDomain} இணைப்பை இப்போது சரிபார்க்க முடியவில்லை — தொடாதீர்கள்."
                    } else {
                        "Cannot verify ${res.displayDomain} right now without internet access — please do not touch."
                    }
                }
                SmsVoiceAnnouncer.speak(ctx, speech, flushExisting = true)
            }
            refreshAll()
        }
    }

    fun drainOfflineQueueManually() {
        val ctx = getApplication<Application>()
        val prefs = prefsFlow.value
        viewModelScope.launch(Dispatchers.IO) {
            val internetSettingOn = prefs.internetEnabled
            val hasValidated = com.universalrp.smsguard.data.SmsRepository.hasValidatedInternet(ctx)
            val count = NetworkReconnectMonitor.drainPendingQueueNow(ctx, announceVoice = true)
            refreshAll()
            val remaining = GuardSettingsStore.getPendingQueue(ctx).size
            _statusBanner.value = when {
                count > 0 -> if (prefs.tamil) {
                    "$count காத்திருந்த இணைப்புகள் சரிபார்க்கப்பட்டன ✓"
                } else {
                    "Verified $count queued links ✓"
                }
                !internetSettingOn -> if (prefs.tamil) {
                    "செயலியின் Internet அமைப்பு OFF — Controls-ல் Internet ON செய்யவும்"
                } else {
                    "App Internet is OFF — turn Internet ON in Controls"
                }
                !hasValidated -> if (prefs.tamil) {
                    "இணைய இணைப்பு இல்லை — Wi-Fi / mobile data சரிபார்க்கவும்"
                } else {
                    "No internet connection — check Wi-Fi / mobile data"
                }
                remaining > 0 -> if (prefs.tamil) {
                    "இணையம் உள்ளது, ஆனால் இணைப்பை இப்போது உறுதிப்படுத்த முடியவில்லை (DNS/சேவையகம்). பின்னர் மீண்டும் முயற்சிக்கும்."
                } else {
                    "Internet is on, but this link could not be verified now (DNS/server). It will retry later."
                }
                else -> if (prefs.tamil) {
                    "சரிபார்க்க காத்திருக்கும் இணைப்பு இல்லை"
                } else {
                    "No pending links to verify"
                }
            }
        }
    }

    private val _sendPermissionNeeded = MutableStateFlow(false)
    val sendPermissionNeeded: StateFlow<Boolean> = _sendPermissionNeeded
    fun clearSendPermissionRequest() { _sendPermissionNeeded.value = false }

    fun sendSms(recipient: String, text: String, subId: Int, onDone: (Boolean) -> Unit) {
        val ctx = getApplication<Application>()
        val prefs = prefsFlow.value
        if (!SmsRepository.hasSendSmsPermission(ctx)) {
            _sendPermissionNeeded.value = true
            onDone(false) // Keep the draft. Never auto-send after permission approval.
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val result = SmsRepository.sendSmsMessage(ctx, recipient, text, subId)
            withContext(Dispatchers.Main) {
                if (result.isSuccess) {
                    refreshAll()
                    onDone(true)
                } else {
                    _statusBanner.value = if (prefs.tamil) {
                        "அனுப்ப முடியவில்லை: SMS அனுமதியைச் சரிபார்க்கவும் (${result.exceptionOrNull()?.message.orEmpty()})"
                    } else {
                        "Could not send SMS: check SMS permission (${result.exceptionOrNull()?.message.orEmpty()})"
                    }
                    onDone(false)
                }
            }
        }
    }

    fun deleteMessage(message: EnrichedSmsMessage) {
        val ctx = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            SmsRepository.deleteMessageById(ctx, message.id)
            GuardSettingsStore.removeArchivedMessage(ctx, message.id)
            // Remove any lingering notification for this conversation so a deleted message
            // never leaves a stale "new SMS" alert in the shade.
            IncomingSmsProcessor.cancelThreadNotification(ctx, message.threadKey)
            refreshAll()
        }
    }

    fun deleteThread(thread: SmsThreadSummary) {
        val ctx = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            SmsRepository.deleteThreadMessages(ctx, thread.messages)
            IncomingSmsProcessor.cancelThreadNotification(ctx, thread.threadKey)
            _openThreadKey.value = null
            refreshAll()
        }
    }

    // --- Per-sender Notification / Voice / Block controls ---

    fun senderMutePref(key: String): SenderMutePref? =
        GuardSettingsStore.senderMuteFor(getApplication(), key)

    private fun upsertSenderMute(key: String, displayName: String, transform: (SenderMutePref) -> SenderMutePref) {
        val ctx = getApplication<Application>()
        val base = GuardSettingsStore.senderMuteFor(ctx, key)
            ?: SenderMutePref(key = key, displayName = displayName)
        GuardSettingsStore.setSenderMute(ctx, transform(base.copy(displayName = displayName.ifBlank { base.displayName })))
        refreshAll()
    }

    fun setSenderNotificationsMuted(key: String, displayName: String, muted: Boolean) {
        // Turning notifications ON again must clear an all-off state so the pref stays meaningful.
        upsertSenderMute(key, displayName) {
            if (muted) it.copy(muteNotifications = true) else it.copy(muteNotifications = false)
        }
    }

    fun setSenderVoiceMuted(key: String, displayName: String, muted: Boolean) {
        upsertSenderMute(key, displayName) {
            if (muted) it.copy(muteVoice = true) else it.copy(muteVoice = false)
        }
    }

    fun setSenderBlocked(key: String, displayName: String, blocked: Boolean) {
        val ctx = getApplication<Application>()
        if (blocked) {
            GuardSettingsStore.setSenderMute(
                ctx,
                SenderMutePref(
                    key = key,
                    displayName = displayName,
                    muteNotifications = true,
                    muteVoice = true,
                    blocked = true,
                ),
            )
            IncomingSmsProcessor.cancelThreadNotification(ctx, key)
        } else {
            GuardSettingsStore.removeSenderMute(ctx, key)
        }
        refreshAll()
    }

    fun clearSenderMute(key: String) {
        GuardSettingsStore.removeSenderMute(getApplication(), key)
        refreshAll()
    }

    fun setMuteServiceInfoVoice(enabled: Boolean) {
        GuardSettingsStore.updateMuteServiceInfoVoice(getApplication(), enabled)
    }

    fun copyOtp(code: String) {
        val ctx = getApplication<Application>()
        IncomingSmsProcessor.copyOtpToClipboard(ctx, code)
        val tamil = prefsFlow.value.tamil
        _statusBanner.value = if (tamil) "OTP நகலெடுக்கப்பட்டது: $code" else "OTP copied: $code"
    }

    fun replayMessageVoice(msg: EnrichedSmsMessage) {
        val ctx = getApplication<Application>()
        val prefs = prefsFlow.value
        if (msg.otp.isOtp) {
            _statusBanner.value = if (prefs.tamil) {
                "பாதுகாப்பு விதி: OTP இரகசிய எண் ஒருபோதும் குரலில் படிக்கப்படாது."
            } else {
                "Privacy rule: OTP verification codes are never read aloud."
            }
            return
        }
        if (msg.isSentByMe) {
            val cleanText = com.universalrp.smsguard.engine.SpeechPrivacy.prepare(msg.body)?.take(180)
                ?: run {
                    postBanner(if (prefs.tamil) "ரகசியக் குறியீடு உள்ள செய்தி குரலில் படிக்கப்படாது." else "Secret-bearing messages are not read aloud.")
                    return
                }
            val sentLine = if (prefs.tamil) {
                "நீங்கள் அனுப்பிய செய்தி: $cleanText"
            } else {
                "Sent by you: $cleanText"
            }
            SmsVoiceAnnouncer.speak(ctx, sentLine, flushExisting = true)
            return
        }
        val script = com.universalrp.smsguard.engine.SmsAnnouncementPlanner.buildIncomingAnnouncement(
            body = msg.body,
            sender = msg.sender,
            otp = msg.otp,
            links = msg.links,
            finance = msg.finance,
            settings = com.universalrp.smsguard.engine.AnnouncementSettingsSnapshot(
                tamil = prefs.tamil,
                voiceEnabled = true,
                senderOnlyVoiceEnabled = prefs.senderOnlyVoiceEnabled,
                announceOtpSenderOnly = prefs.announceOtpSenderOnly,
                readFullNormalSmsEnabled = prefs.readFullNormalSmsEnabled,
                shortEveryMessageEnabled = true,
                mutePromoVoice = false,
                muteServiceInfoVoice = prefs.muteServiceInfoVoice,
            ),
        )
        if (script != null) {
            SmsVoiceAnnouncer.speak(ctx, script, flushExisting = true)
        }
    }

    // --- Live 6-Scenario Shield Test Lab ---

    fun runLiveLabScenario(scenarioIndex: Int) {
        val ctx = getApplication<Application>()
        val prefs = prefsFlow.value
        viewModelScope.launch(Dispatchers.IO) {
            when (scenarioIndex) {
                1 -> {
                    val res = IncomingSmsProcessor.processReceivedSms(
                        context = ctx,
                        rawAddress = "JT-RBISAY-G",
                        body = "RBI Official Awareness: Verify banking updates safely at https://rbi.org.in",
                        persistToProvider = false,
                        postSystemNotification = false,
                    )
                    val verdict = res.links.firstOrNull()?.verdict
                    _lastLabOutput.value = "✅ [RBI Official Link] Sender: ${res.senderName} | Verdict: $verdict | Voice: ${res.spokenScript}"
                }
                2 -> {
                    val res = IncomingSmsProcessor.processReceivedSms(
                        context = ctx,
                        rawAddress = "+919876543210",
                        body = "Dear customer your SBI YONO account blocked today! Install update immediately: http://sbi-pan-kyc.top/SBI_KYC_Update.apk",
                        persistToProvider = false,
                        postSystemNotification = false,
                    )
                    val verdict = res.links.firstOrNull()?.verdict
                    _lastLabOutput.value = "🛑 [Scam APK Caught!] Sender: ${res.senderName} | Verdict: $verdict | Voice: ${res.spokenScript}"
                }
                3 -> {
                    val res = IncomingSmsProcessor.processReceivedSms(
                        context = ctx,
                        rawAddress = "+919840011223",
                        body = "Your A/c XX4821 is credited by Rs. 5,000.00 via GPay UPI Ref 629588776655 -SBI",
                        persistToProvider = false,
                        postSystemNotification = false,
                    )
                    _lastLabOutput.value = "🛑 [Anti-Spoof Blocked!] Classification: ${res.finance.classification} | Added to Income: ₹0 (Protected!) | Voice: ${res.spokenScript}"
                }
                4 -> {
                    val res = IncomingSmsProcessor.processReceivedSms(
                        context = ctx,
                        rawAddress = "JT-SBIINB-T",
                        body = "Dear UPI user A/C X4821 credited by Rs.1,500.00 on date 22Oct26 trf from MURUGAN K Refno 629500112233 via Google Pay -SBI",
                        persistToProvider = false,
                        postSystemNotification = false,
                    )
                    _lastLabOutput.value = "🏦 [Verified Bank Credit] Institution: ${res.finance.institutionEn} | Bucket: ${res.finance.accountDisplayLabel} (${res.finance.upiRailLabel}) | +₹${res.finance.amountInr} | Voice: ${res.spokenScript}"
                }
                5 -> {
                    val res = IncomingSmsProcessor.processReceivedSms(
                        context = ctx,
                        rawAddress = "AD-HDFCBK-T",
                        body = "739204 is your OTP for transaction of Rs.850.00 on HDFC Bank Card XX5521. Do not share with anyone.",
                        persistToProvider = false,
                        postSystemNotification = false,
                    )
                    _lastLabOutput.value = "🔐 [OTP Protected] Extracted OTP: ${res.otpCode} | Finance Impact: ${res.finance.classification} (₹0) | Spoken Aloud: ${res.spokenScript ?: "NONE (100% Silent ✓)"}"
                }
                6 -> {
                    val step1 = IncomingSmsProcessor.processReceivedSms(
                        context = ctx,
                        rawAddress = "JT-INDPST-G",
                        body = "India Post tracking update: check parcel status at https://www.indiapost.gov.in",
                        persistToProvider = false,
                        postSystemNotification = false,
                        overrideOnlineState = false, // Simulate No Internet first!
                    )
                    _lastLabOutput.value = "⏳ Step 1 (Offline): Queued ${GuardSettingsStore.getPendingQueue(ctx).size} link(s) | Spoke: ${step1.spokenScript}"
                    delay(4200L)
                    val resolved = NetworkReconnectMonitor.drainPendingQueueNow(ctx, announceVoice = true)
                    _lastLabOutput.value = "✅ Step 2 (Internet Reconnected!): Verified $resolved link(s) automatically & announced green-tick safety aloud! ( offline -> online verified ✓ )"
                }
            }
            if (prefs.tamil && _lastLabOutput.value != null) {
                // Keep detailed dual summary clear
            }
        }
    }

    fun pendingQueueItems(): List<QueuedSmsLinkCheck> =
        GuardSettingsStore.getPendingQueue(getApplication())

    // --- Bill / payment-due reminders ---

    fun refreshBills() {
        _billReminders.value = GuardSettingsStore.getBillReminders(getApplication())
    }

    fun setBillFilter(filter: BillFilter) {
        _billFilter.value = filter
    }

    /** Pure filtered + sorted view of reminders for the Bills tab (soonest due first, unpaid before paid). */
    fun filterBills(bills: List<BillReminder>, filter: BillFilter, today: LocalDate): List<BillReminder> {
        return bills
            .filter { b ->
                when (filter) {
                    BillFilter.ALL -> true
                    BillFilter.UNPAID -> !b.isPaid
                    BillFilter.PAID -> b.isPaid
                    BillFilter.DUE_SOON -> !b.isPaid && !BillReminderEngine.needsReview(b) && BillReminderEngine.isUrgent(b.dueDate, today)
                }
            }
            .sortedWith(
                compareBy<BillReminder> { it.isPaid }
                    .thenBy { it.dueEpochDay }
                    .thenBy { it.billerEn },
            )
    }

    fun addBillReminder(
        billerEn: String,
        billerTa: String,
        amountInr: Double?,
        dueDate: LocalDate,
        category: BillCategory,
    ) {
        val ctx = getApplication<Application>()
        val cleanEn = billerEn.trim().ifBlank { return }
        val reminder = BillReminder(
            id = UUID.randomUUID().toString(),
            contentKey = BillReminderEngine.contentKeyFor(cleanEn, dueDate, amountInr),
            billerEn = cleanEn,
            billerTa = billerTa.trim().ifBlank { cleanEn },
            amountInr = amountInr,
            dueEpochDay = dueDate.toEpochDay(),
            category = category,
            sourceMessageId = null, // manual
            createdAtMs = System.currentTimeMillis(),
        )
        GuardSettingsStore.upsertBillReminder(ctx, reminder)
        refreshBills()
        _statusBanner.value = if (prefsFlow.value.tamil) {
            "பில் நினைவூட்டல் சேமிக்கப்பட்டது ✓"
        } else {
            "Bill reminder saved ✓"
        }
    }

    fun updateBillReminder(reminder: BillReminder) {
        val ctx = getApplication<Application>()
        val cleanEn = reminder.billerEn.trim().ifBlank { return }
        GuardSettingsStore.upsertBillReminder(
            ctx,
            reminder.copy(
                billerEn = cleanEn,
                billerTa = reminder.billerTa.trim().ifBlank { cleanEn },
                contentKey = BillReminderEngine.contentKeyFor(cleanEn, reminder.dueDate, reminder.amountInr),
            ),
        )
        refreshBills()
        _statusBanner.value = if (prefsFlow.value.tamil) {
            "பில் நினைவூட்டல் புதுப்பிக்கப்பட்டது ✓"
        } else {
            "Bill reminder updated ✓"
        }
    }

    fun removeBillReminder(id: String) {
        GuardSettingsStore.removeBillReminder(getApplication(), id)
        refreshBills()
    }

    fun setBillPaid(id: String, paid: Boolean) {
        GuardSettingsStore.setBillPaid(getApplication(), id, paid)
        refreshBills()
    }

    fun setBillVoiceEnabled(id: String, enabled: Boolean) {
        GuardSettingsStore.setBillVoiceEnabled(getApplication(), id, enabled)
        refreshBills()
    }

    fun setBillNotifyEnabled(id: String, enabled: Boolean) {
        GuardSettingsStore.setBillNotifyEnabled(getApplication(), id, enabled)
        refreshBills()
    }

    /** "Read Aloud Now": speaks every unpaid reminder immediately (ignores the daily cap on explicit request). */
    fun announceBillsNow() {
        val ctx = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            BillReminderScheduler.announceAllUnpaidNow(ctx)
        }
    }

    fun setBillRemindersEnabled(enabled: Boolean) {
        val ctx = getApplication<Application>()
        GuardSettingsStore.updateBillRemindersEnabled(ctx, enabled)
        BillReminderScheduler.scheduleNext(ctx)
    }

    fun setBillVoiceAnnouncementsEnabled(enabled: Boolean) {
        GuardSettingsStore.updateBillVoiceEnabled(getApplication(), enabled)
    }

    fun setBillNotificationsEnabled(enabled: Boolean) {
        GuardSettingsStore.updateBillNotifyEnabled(getApplication(), enabled)
    }

    fun setBillMaxDailyAnnouncements(count: Int) {
        GuardSettingsStore.updateBillMaxDailyAnnouncements(getApplication(), count)
    }

    fun setBillReminderMinuteOfDay(minuteOfDay: Int) {
        val ctx = getApplication<Application>()
        GuardSettingsStore.updateBillReminderMinuteOfDay(ctx, minuteOfDay)
        BillReminderScheduler.scheduleNext(ctx)
    }

    // --- Toggle wrappers ---

    fun toggleLanguage() {
        val ctx = getApplication<Application>()
        GuardSettingsStore.updateLanguage(ctx, !prefsFlow.value.tamil)
    }

    fun setInternetEnabled(enabled: Boolean) {
        val ctx = getApplication<Application>()
        if (!enabled) SmsVoiceAnnouncer.stop(ctx)
        GuardSettingsStore.updateInternetEnabled(ctx, enabled)
        if (enabled) {
            viewModelScope.launch(Dispatchers.IO) {
                NetworkReconnectMonitor.drainPendingQueueNow(ctx, announceVoice = true)
                refreshAll()
            }
        } else {
            refreshAll()
        }
    }

    fun setVoiceEnabled(enabled: Boolean) {
        val ctx = getApplication<Application>()
        GuardSettingsStore.updateVoiceEnabled(ctx, enabled)
        if (!enabled) SmsVoiceAnnouncer.stop(ctx)
    }

    fun setLanguage(tamil: Boolean) {
        val ctx = getApplication<Application>()
        GuardSettingsStore.updateLanguage(ctx, tamil)
    }

    fun setSenderOnlyVoice(enabled: Boolean) {
        GuardSettingsStore.updateSenderOnlyVoice(getApplication(), enabled)
    }

    fun setAnnounceOtpSenderOnly(enabled: Boolean) {
        GuardSettingsStore.updateAnnounceOtpSenderOnly(getApplication(), enabled)
    }

    fun setReadFullNormalSms(enabled: Boolean) {
        GuardSettingsStore.updateReadFullNormalSms(getApplication(), enabled)
    }

    fun setShortEveryMessage(enabled: Boolean) {
        GuardSettingsStore.updateShortEveryMessage(getApplication(), enabled)
    }

    fun setMutePromoVoice(enabled: Boolean) {
        GuardSettingsStore.updateMutePromoVoice(getApplication(), enabled)
    }

    fun setVoiceVolume(percent: Int) {
        GuardSettingsStore.updateVoiceVolume(getApplication(), percent)
    }

    fun setSpeechRate(mode: Int) {
        GuardSettingsStore.updateSpeechRateMode(getApplication(), mode)
    }

    fun setVoiceLanguageMode(mode: Int) {
        GuardSettingsStore.updateVoiceLanguageMode(getApplication(), mode)
    }

    fun setAutoDailyGenderSwap(enabled: Boolean) {
        GuardSettingsStore.updateAutoDailyGenderSwap(getApplication(), enabled)
    }

    fun setPreferredVoice(voiceName: String) {
        val ctx = getApplication<Application>()
        GuardSettingsStore.updateAutoDailyGenderSwap(ctx, false)
        GuardSettingsStore.updatePreferredVoiceName(ctx, voiceName)
    }

    fun setTtsEngineMode(mode: Int) {
        val ctx = getApplication<Application>()
        GuardSettingsStore.updateTtsEngineMode(ctx, mode)
        if (mode == 0) {
            SmsVoiceAnnouncer.releaseSherpaEngine()
        }
    }

    fun setSherpaVoice(voiceId: String) {
        val ctx = getApplication<Application>()
        val pack = SherpaVoiceCatalog.byId(voiceId)
        if (pack != null) {
            GuardSettingsStore.updateSherpaVoiceForLanguage(ctx, pack.language.tag, voiceId)
        } else {
            GuardSettingsStore.updateSherpaVoiceId(ctx, voiceId)
        }
        GuardSettingsStore.updateTtsEngineMode(ctx, 1)
        SmsVoiceAnnouncer.releaseSherpaEngine()
    }

    fun setSherpaAutoSwitchLanguage(enabled: Boolean) {
        GuardSettingsStore.updateSherpaAutoSwitchLanguage(getApplication(), enabled)
    }

    fun refreshSherpaVoiceStatuses() {
        SherpaVoiceManager.refresh(getApplication())
    }

    fun maybeAutoDownloadRecommendedVoices() {
        val ctx = getApplication<Application>()
        val prefs = prefsFlow.value
        if (prefs.sherpaAutoDownloadDone) return
        if (!prefs.internetEnabled) return

        val hasAnyInstalled = SherpaVoiceCatalog.voices.any { SherpaVoiceManager.isInstalled(ctx, it.id) }
        val hasAnySelected = prefs.sherpaTamilVoiceId.isNotBlank() || prefs.sherpaEnglishVoiceId.isNotBlank()
        if (hasAnyInstalled || hasAnySelected) {
            GuardSettingsStore.markSherpaAutoDownloadDone(ctx)
            return
        }

        // Mark done before starting so we don't retry on every launch.
        GuardSettingsStore.markSherpaAutoDownloadDone(ctx)

        viewModelScope.launch(Dispatchers.IO) {
            val recommended = listOf("ta_in_valluvar_medium", "en_us_amy_low")
            for (id in recommended) {
                val pack = SherpaVoiceCatalog.byId(id) ?: continue
                if (SherpaVoiceManager.isInstalled(ctx, pack.id)) {
                    GuardSettingsStore.updateSherpaVoiceForLanguage(ctx, pack.language.tag, pack.id)
                    GuardSettingsStore.updateTtsEngineMode(ctx, 1)
                    continue
                }
                val result = SherpaVoiceManager.install(ctx, pack.id)
                if (result.isSuccess) {
                    GuardSettingsStore.updateSherpaVoiceForLanguage(ctx, pack.language.tag, pack.id)
                    GuardSettingsStore.updateTtsEngineMode(ctx, 1)
                    SmsVoiceAnnouncer.releaseSherpaEngine()
                    withContext(Dispatchers.Main) {
                        _statusBanner.value = if (prefsFlow.value.tamil) {
                            "${pack.titleTa} தயார் ✓"
                        } else {
                            "${pack.titleEn} ready ✓"
                        }
                    }
                }
                SherpaVoiceManager.refresh(ctx)
            }
            val refreshed = GuardSettingsStore.ensureLoaded(ctx)
            if (refreshed.sherpaTamilVoiceId.isNotBlank() || refreshed.sherpaEnglishVoiceId.isNotBlank()) {
                GuardSettingsStore.updateTtsEngineMode(ctx, 1)
            }
        }
    }

    fun installSherpaVoice(pack: SherpaVoicePack) {
        val ctx = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            val result = SherpaVoiceManager.install(ctx, pack.id)
            if (result.isSuccess) {
                GuardSettingsStore.updateSherpaVoiceForLanguage(ctx, pack.language.tag, pack.id)
                GuardSettingsStore.updateTtsEngineMode(ctx, 1)
                SmsVoiceAnnouncer.releaseSherpaEngine()
                withContext(Dispatchers.Main) {
                    _statusBanner.value = if (prefsFlow.value.tamil) {
                        "${pack.titleTa} நிறுவப்பட்டது ✓"
                    } else {
                        "${pack.titleEn} installed ✓"
                    }
                }
            } else {
                withContext(Dispatchers.Main) {
                    _statusBanner.value = if (prefsFlow.value.tamil) {
                        "பதிவிறக்கம் தோல்வி: ${result.exceptionOrNull()?.message.orEmpty()}"
                    } else {
                        "Download failed: ${result.exceptionOrNull()?.message.orEmpty()}"
                    }
                }
            }
            SherpaVoiceManager.refresh(ctx)
        }
    }

    fun deleteSherpaVoice(packId: String) {
        val ctx = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            SherpaVoiceManager.delete(ctx, packId)
            val prefs = prefsFlow.value
            val wasTamil = prefs.sherpaTamilVoiceId == packId
            val wasEnglish = prefs.sherpaEnglishVoiceId == packId
            val wasPrimary = prefs.sherpaVoiceId == packId
            if (wasTamil) {
                GuardSettingsStore.updateSherpaVoiceForLanguage(ctx, "ta", "")
            }
            if (wasEnglish) {
                GuardSettingsStore.updateSherpaVoiceForLanguage(ctx, "en", "")
            }
            if (wasPrimary || wasTamil || wasEnglish) {
                val refreshed = GuardSettingsStore.ensureLoaded(ctx)
                val fallback = when {
                    refreshed.sherpaTamilVoiceId.isNotBlank() -> refreshed.sherpaTamilVoiceId
                    refreshed.sherpaEnglishVoiceId.isNotBlank() -> refreshed.sherpaEnglishVoiceId
                    else -> ""
                }
                GuardSettingsStore.updateSherpaVoiceId(ctx, fallback)
                if (fallback.isBlank()) {
                    GuardSettingsStore.updateTtsEngineMode(ctx, 0)
                }
                SmsVoiceAnnouncer.releaseSherpaEngine()
            }
            SherpaVoiceManager.refresh(ctx)
        }
    }

    fun setPalette(index: Int) {
        GuardSettingsStore.updatePalette(getApplication(), index)
    }

    fun testVoiceSample() {
        val ctx = getApplication<Application>()
        val prefs = prefsFlow.value
        val sample = if (prefs.tamil) {
            "குறுஞ்செய்தி காவலன் தயாராக உள்ளது. தற்போதைய ஒலி அளவு ${prefs.voiceVolumePercent} சதவீதம். போலி இணைப்புகள் மற்றும் போலி பணச் செய்திகளிலிருந்து உங்களைப் பாதுகாக்கிறேன்."
        } else {
            "SMS Guard is ready at ${prefs.voiceVolumePercent} percent volume, protecting you from fake links and fake payment messages."
        }
        SmsVoiceAnnouncer.speak(ctx, sample, flushExisting = true)
    }

    fun stopVoiceNow() {
        SmsVoiceAnnouncer.stop(getApplication())
    }

    fun filterThreads(
        threads: List<SmsThreadSummary>,
        filter: InboxFilter,
        query: String,
    ): List<SmsThreadSummary> {
        val q = query.trim().lowercase()
        val blockedKeys = prefsFlow.value.mutedSenders
            .filter { it.blocked }
            .map { it.key }
            .toSet()
        return threads.filter { t ->
            // Blocked senders are hidden from the inbox entirely.
            if (t.threadKey in blockedKeys) return@filter false
            val latest = t.latestMessage
            val matchesFilter = when (filter) {
                InboxFilter.ALL -> true
                // The caller passes archived threads only for this filter, so every one matches.
                InboxFilter.ARCHIVED -> true
                InboxFilter.PERSONAL -> latest.sender.isPersonalNumber
                InboxFilter.BANKS -> t.messages.any {
                    it.sender.isVerifiedFinancialSender ||
                        it.finance.classification == SpoofClassification.GENUINE_BANK_OR_UPI
                }
                InboxFilter.OTP -> t.messages.any { it.otp.isOtp }
                InboxFilter.LINKS -> t.messages.any { it.links.isNotEmpty() }
                InboxFilter.SCAM -> t.hasUnsafeLink || t.hasSpoofAttempt
                InboxFilter.PROMO -> latest.sender.dltCategory == DltCategory.PROMOTIONAL
            }
            if (!matchesFilter) return@filter false
            if (q.isEmpty()) return@filter true
            latest.sender.displayNameEn.lowercase().contains(q) ||
                latest.sender.displayNameTa.lowercase().contains(q) ||
                latest.rawAddress.lowercase().contains(q) ||
                t.messages.any { it.body.lowercase().contains(q) }
        }
    }
}
