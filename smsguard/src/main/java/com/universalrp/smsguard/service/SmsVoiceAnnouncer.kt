package com.universalrp.smsguard.service

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Bundle
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.universalrp.smsguard.data.GuardPrefs
import com.universalrp.smsguard.data.GuardSettingsStore
import com.universalrp.smsguard.engine.AnnouncementOutcome
import com.universalrp.smsguard.engine.AnnouncementRecord
import com.universalrp.smsguard.engine.AnnouncementStopPolicy
import com.universalrp.updates.CallGuard
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

data class VoiceOptionItem(
    val name: String,
    val label: String,
    val localeTag: String,
    val requiresNetwork: Boolean,
)

/** Local male/female choice for on-device system voices (cloud HD voices no longer exist). */
enum class VoiceGender { MALE, FEMALE }

object SmsVoiceAnnouncer {

    private var tts: TextToSpeech? = null

    @Volatile
    private var ready = false

    @Volatile private var initLatch = CountDownLatch(1)
    private var engineGeneration = 0L
    private val utteranceCompletionLatches = ConcurrentHashMap<String, CountDownLatch>()
    private val failedUtterances = ConcurrentHashMap.newKeySet<String>()
    private val playbackEpoch = AtomicLong(1L)

    @Volatile
    private var screenReceiverRegistered = false

    private var activeFocusRequest: AudioFocusRequest? = null


    /** Why the current playback generation was ended; read by the job that notices it. */
    private enum class StopReason { OWNER, SCREEN, REPLACED }

    @Volatile
    private var lastStopReason = StopReason.OWNER

    /** Monotonic time of the latest announcement request; 0 until the first one. */
    private val lastRequestElapsedMs = AtomicLong(0L)

    private val screenOnReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val action = intent?.action
            if (action != Intent.ACTION_SCREEN_ON && action != Intent.ACTION_USER_PRESENT) return
            // The SMS notification wakes the lock screen by itself on many phones. That wake is
            // not the owner starting to read, and must not cancel the announcement it belongs to.
            val lastRequest = lastRequestElapsedMs.get().takeIf { it > 0L }
            if (!AnnouncementStopPolicy.shouldStopForScreenWake(SystemClock.elapsedRealtime(), lastRequest)) return
            context?.let { stop(it.applicationContext, StopReason.SCREEN) }
        }
    }

    @Synchronized
    private fun ensureScreenReceiverRegistered(appCtx: Context) {
        if (screenReceiverRegistered) return
        runCatching {
            val filter = android.content.IntentFilter(Intent.ACTION_SCREEN_ON).apply {
                addAction(Intent.ACTION_USER_PRESENT)
            }
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                appCtx.registerReceiver(screenOnReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                appCtx.registerReceiver(screenOnReceiver, filter)
            }
            screenReceiverRegistered = true
        }
    }

    private val speechWorker = Executors.newSingleThreadExecutor { r ->
        Thread(r, "SmsGuardVoiceWorker").apply { isDaemon = true }
    }

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _availableVoices = MutableStateFlow<List<VoiceOptionItem>>(emptyList())
    val availableVoices: StateFlow<List<VoiceOptionItem>> = _availableVoices.asStateFlow()

    private val _activeVoiceStatus = MutableStateFlow("")
    val activeVoiceStatus: StateFlow<String> = _activeVoiceStatus.asStateFlow()

    @Synchronized
    fun ensureInitialized(context: Context) {
        val appCtx = context.applicationContext
        ensureScreenReceiverRegistered(appCtx)
        if (tts != null) return
        val generation = engineGeneration
        val latch = initLatch
        runCatching {
            tts = TextToSpeech(appCtx) { status ->
                synchronized(this@SmsVoiceAnnouncer) {
                    if (generation != engineGeneration) {
                        latch.countDown()
                        return@synchronized
                    }
                    ready = status == TextToSpeech.SUCCESS
                    if (ready) {
                        runCatching {
                            tts?.setAudioAttributes(speechAudioAttributes())
                            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                                override fun onStart(utteranceId: String?) {
                                    _isSpeaking.value = true
                                }

                                override fun onDone(utteranceId: String?) {
                                    utteranceId?.let { utteranceCompletionLatches.remove(it)?.countDown() }
                                }

                                @Deprecated("Deprecated in Java")
                                override fun onError(utteranceId: String?) {
                                    utteranceId?.let {
                                        failedUtterances.add(it)
                                        utteranceCompletionLatches.remove(it)?.countDown()
                                    }
                                }
                            })
                        }
                        refreshVoicesList()
                    }
                    latch.countDown()
                }
            }
        }.onFailure {
            latch.countDown()
        }
    }

    /** Rebind after Android speech settings; serialize with announcements so none is cut off. */
    fun refreshSystemEngine(context: Context) {
        val appCtx = context.applicationContext
        speechWorker.execute {
            synchronized(this) {
                engineGeneration++
                ready = false
                runCatching { tts?.shutdown() }
                tts = null
                _availableVoices.value = emptyList()
                initLatch = CountDownLatch(1)
                ensureInitialized(appCtx)
            }
        }
    }

    private fun speechAudioAttributes(): AudioAttributes =
        AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()

    fun refreshVoicesList() {
        val engine = tts ?: return
        val items = runCatching {
            val voices = engine.voices?.toList().orEmpty()
            voices
                .filter { v ->
                    val lang = v?.locale?.language?.lowercase(Locale.US).orEmpty()
                    (lang == "ta" || lang == "en") && !v?.name.isNullOrBlank()
                }
                .sortedWith(
                    compareBy<Voice> { it.isNetworkConnectionRequired }
                        .thenByDescending { it.quality }
                        .thenBy { it.name.orEmpty() },
                )
                .mapNotNull { v ->
                    runCatching {
                        val loc = v.locale ?: return@runCatching null
                        val vName = v.name ?: return@runCatching null
                        val langLabel = if (loc.language.equals("ta", true)) {
                            "தமிழ் (TA)"
                        } else {
                            "English (${loc.country.orEmpty().ifBlank { "IN" }})"
                        }
                        val offlineTag = if (v.isNetworkConnectionRequired) "Online" else "System"
                        VoiceOptionItem(
                            name = vName,
                            label = "$langLabel · $offlineTag · ${vName.takeLast(14)}",
                            localeTag = loc.toLanguageTag(),
                            requiresNetwork = v.isNetworkConnectionRequired,
                        )
                    }.getOrNull()
                }
        }.getOrDefault(emptyList())
        _availableVoices.value = items
    }

    fun speak(
        context: Context,
        text: String,
        flushExisting: Boolean = false,
        sampleTamil: Boolean? = null,
    ) {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return
        enqueue(context.applicationContext, listOf(cleaned), gapMs = 0L, flushExisting = flushExisting, sampleTamil = sampleTamil)
    }

    /**
     * Reads a list of queued Bank / Money SMS messages cleanly ONE BY ONE in strict order
     * with a crisp silence pause between each message (always the phone's own installed voice).
     */
    fun speakSequenceOneByOne(context: Context, utterances: List<String>, gapMs: Long = 700L) {
        val cleaned = utterances.map { it.trim() }.filter { it.isNotEmpty() }
        if (cleaned.isEmpty()) return
        enqueue(context.applicationContext, cleaned, gapMs = gapMs, flushExisting = true)
    }

    private fun enqueue(appCtx: Context, lines: List<String>, gapMs: Long, flushExisting: Boolean, sampleTamil: Boolean? = null) {
        val requestedAtElapsed = SystemClock.elapsedRealtime()
        val requestedAtWall = System.currentTimeMillis()
        if (CallGuard.inCall(appCtx)) {
            recordOutcome(appCtx, requestedAtWall, AnnouncementOutcome.SKIPPED_CALL, "", 0L, 0L, keptAwake = false)
            return
        }
        val prefs = GuardSettingsStore.ensureLoaded(appCtx)
        if (prefs.voiceVolumePercent <= 0) {
            recordOutcome(appCtx, requestedAtWall, AnnouncementOutcome.SKIPPED_APP_VOLUME_ZERO, "", 0L, 0L, keptAwake = false)
            return
        }

        ensureInitialized(appCtx)
        val epoch = if (flushExisting) interruptActivePlayback(appCtx, StopReason.REPLACED) else playbackEpoch.get()
        lastRequestElapsedMs.set(requestedAtElapsed)
        AnnouncementDiagnostics.noteRequested()

        // Hold the processor and the process for the whole announcement. The caller (an SMS
        // broadcast) returns as soon as this method does; nothing else keeps the app running.
        val keptAwake = AnnouncementKeepAlive.begin(appCtx)
        val submitted = runCatching {
            speechWorker.execute {
                runAnnouncement(appCtx, lines, gapMs, epoch, requestedAtElapsed, requestedAtWall, keptAwake, sampleTamil)
            }
        }.isSuccess
        if (!submitted) AnnouncementKeepAlive.end(appCtx)
    }

    private fun runAnnouncement(
        appCtx: Context,
        lines: List<String>,
        gapMs: Long,
        epoch: Long,
        requestedAtElapsed: Long,
        requestedAtWall: Long,
        keptAwake: Boolean,
        sampleTamil: Boolean?,
    ) {
        val startedAt = SystemClock.elapsedRealtime()
        var outcome = AnnouncementOutcome.FAILED
        var engineUsed = ""
        try {
            if (playbackEpoch.get() != epoch) {
                outcome = stoppedOutcome()
                return
            }
            if (CallGuard.inCall(appCtx)) {
                outcome = AnnouncementOutcome.SKIPPED_CALL
                return
            }
            _isSpeaking.value = true
            requestTransientDuckFocus(appCtx)
            var best: SpeakResult? = null
            for ((idx, line) in lines.withIndex()) {
                if (playbackEpoch.get() != epoch || CallGuard.inCall(appCtx)) break
                AnnouncementKeepAlive.extend(appCtx)
                val result = speakSingleBlocking(appCtx, line, epoch, sampleTamil)
                if (best == null || result.outcome == AnnouncementOutcome.SPOKEN) best = result
                if (idx < lines.lastIndex && gapMs > 0L && playbackEpoch.get() == epoch) {
                    runCatching { Thread.sleep(gapMs) }
                }
            }
            engineUsed = best?.engine.orEmpty()
            outcome = when {
                playbackEpoch.get() != epoch -> stoppedOutcome()
                best == null -> AnnouncementOutcome.SKIPPED_CALL
                else -> best.outcome
            }
        } catch (_: Throwable) {
            outcome = AnnouncementOutcome.FAILED
        } finally {
            if (playbackEpoch.get() == epoch) {
                _isSpeaking.value = false
                abandonAudioFocus(appCtx)
            }
            recordOutcome(
                appCtx,
                requestedAtWall,
                outcome,
                engineUsed,
                waitMs = startedAt - requestedAtElapsed,
                runMs = SystemClock.elapsedRealtime() - startedAt,
                keptAwake = keptAwake && AnnouncementKeepAlive.foregroundConfirmed,
            )
            AnnouncementKeepAlive.end(appCtx)
        }
    }

    private fun stoppedOutcome(): AnnouncementOutcome = when (lastStopReason) {
        StopReason.SCREEN -> AnnouncementOutcome.STOPPED_SCREEN
        StopReason.REPLACED -> AnnouncementOutcome.REPLACED
        StopReason.OWNER -> AnnouncementOutcome.STOPPED_BY_OWNER
    }

    private fun recordOutcome(
        appCtx: Context,
        requestedAtWall: Long,
        outcome: AnnouncementOutcome,
        engine: String,
        waitMs: Long,
        runMs: Long,
        keptAwake: Boolean,
    ) {
        runCatching {
            // Announcements follow the phone's media volume; at zero they are silent however
            // high the app's own voice volume is set.
            val mediaVolumeZero = runCatching {
                appCtx.getSystemService(AudioManager::class.java)
                    ?.getStreamVolume(AudioManager.STREAM_MUSIC) == 0
            }.getOrDefault(false)
            AnnouncementDiagnostics.record(
                appCtx,
                AnnouncementRecord(
                    atEpochMs = requestedAtWall,
                    outcome = outcome,
                    engine = engine,
                    waitMs = waitMs.coerceAtLeast(0L),
                    runMs = runMs.coerceAtLeast(0L),
                    keptAwake = keptAwake,
                    mediaVolumeZero = mediaVolumeZero,
                ),
            )
        }
    }

    private data class SpeakResult(val outcome: AnnouncementOutcome, val engine: String)

    private val PRIVATE_NOTHING_TO_SAY = SpeakResult(AnnouncementOutcome.SKIPPED_PRIVATE, "")

    private fun containsTamilScript(text: String): Boolean =
        text.any { it.code in 0x0B80..0x0BFF }

    private fun resolveTargetTamilFlag(prefs: GuardPrefs, text: String): Boolean = when (prefs.voiceLanguageMode) {
        1 -> true
        2 -> false
        else -> when {
            containsTamilScript(text) -> true
            text.any { it in 'a'..'z' || it in 'A'..'Z' } -> false
            else -> prefs.tamil
        }
    }

    /**
     * Announcements are spoken on-device. Default is the phone's own installed system TTS voice.
     * Only voices that report no network requirement are selected. The chosen Android speech
     * engine is a separate app, so its privacy behavior depends on that engine.
     */
    private fun speakSingleBlocking(
        context: Context,
        text: String,
        epoch: Long,
        sampleTamil: Boolean?,
    ): SpeakResult {
        val prefs = GuardSettingsStore.ensureLoaded(context)
        val safeText = com.universalrp.smsguard.engine.SpeechPrivacy.prepare(text) ?: return PRIVATE_NOTHING_TO_SAY
        val useTamil = sampleTamil ?: resolveTargetTamilFlag(prefs, safeText)
        if (playbackEpoch.get() != epoch) return SpeakResult(stoppedOutcome(), "")

        _activeVoiceStatus.value = if (prefs.tamil) "📱 போன் சிஸ்டம் குரல்" else "📱 Installed System Voice"
        val systemOutcome = speakViaSystemTtsBlocking(
            context = context,
            text = safeText,
            prefs = prefs,
            useTamil = useTamil,
            desiredGender = dailyRotationGender(prefs, safeText),
            epoch = epoch,
        )
        return SpeakResult(systemOutcome, ENGINE_SYSTEM)
    }

    /** The phone's own daily Male <-> Female rotation among installed voices (offline only). */
    private fun dailyRotationGender(prefs: GuardPrefs, text: String): VoiceGender {
        val pref = prefs.preferredVoiceName
        if (pref.isNotBlank() && looksLikeFemaleVoiceName(pref)) return VoiceGender.FEMALE
        if (pref.isNotBlank() && looksLikeMaleVoiceName(pref)) return VoiceGender.MALE
        // Stable per-day choice so consecutive announcements do not flip voices mid-list.
        val seed = LocalDate.now().toEpochDay() + text.length
        return if (seed % 2L == 0L) VoiceGender.MALE else VoiceGender.FEMALE
    }

    private fun looksLikeMaleVoiceName(name: String): Boolean {
        val n = name.lowercase(Locale.US)
        return "male" in n || n.contains("-tag") || n.contains("-end") || n.contains("-enb") ||
            n.contains("valluvar") || n.contains("prabhat")
    }

    private fun looksLikeFemaleVoiceName(name: String): Boolean {
        val n = name.lowercase(Locale.US)
        return "female" in n || n.contains("-taf") || n.contains("-enc") || n.contains("-ena") ||
            n.contains("pallavi") || n.contains("neerja")
    }

    private fun voiceLooksMale(v: Voice): Boolean {
        val n = v.name.orEmpty().lowercase(Locale.US)
        val feats = runCatching { v.features?.joinToString(" ").orEmpty().lowercase(Locale.US) }.getOrDefault("")
        if ("female" in n || "female" in feats) return false
        if ("male" in n || "male" in feats) return true
        // Common Google TTS voice naming patterns (e.g. ta-in-x-tag, en-in-x-end, en-in-x-enb)
        return n.contains("-tag") || n.contains("-end") || n.contains("-enb") || n.contains("valluvar") || n.contains("prabhat")
    }

    private fun voiceLooksFemale(v: Voice): Boolean {
        val n = v.name.orEmpty().lowercase(Locale.US)
        val feats = runCatching { v.features?.joinToString(" ").orEmpty().lowercase(Locale.US) }.getOrDefault("")
        if ("female" in n || "female" in feats) return true
        if ("male" in n || "male" in feats) return false
        return n.contains("-taf") || n.contains("-enc") || n.contains("-ena") || n.contains("pallavi") || n.contains("neerja")
    }

    private fun speakViaSystemTtsBlocking(
        context: Context,
        text: String,
        prefs: GuardPrefs,
        useTamil: Boolean,
        desiredGender: VoiceGender,
        epoch: Long,
    ): AnnouncementOutcome {
        if (!ready) {
            // The phone's speech engine is a separate app that has to be started and bound when
            // SMS Guard itself was just started by the incoming message. 2.5 s was not always
            // enough; a slow start then meant silence. The announcement is kept alive meanwhile.
            runCatching { initLatch.await(SYSTEM_VOICE_START_WAIT_MS, TimeUnit.MILLISECONDS) }
        }
        val engine = tts ?: return AnnouncementOutcome.FAILED
        if (!ready) return AnnouncementOutcome.FAILED
        if (playbackEpoch.get() != epoch) return stoppedOutcome()

        val targetLocale = if (useTamil) Locale.forLanguageTag("ta-IN") else Locale.forLanguageTag("en-IN")
        runCatching { engine.language = targetLocale }

        // Offline only: a network-backed system voice would send text to its TTS provider.
        val candidates = runCatching { engine.voices?.toList().orEmpty().filter { v ->
            v.locale.language.equals(targetLocale.language, ignoreCase = true) &&
                !v.isNetworkConnectionRequired
        } }.getOrDefault(emptyList())
        val explicit = candidates.firstOrNull { it.name == prefs.preferredVoiceName }
        val genderMatches = candidates.filter { if (desiredGender == VoiceGender.MALE) voiceLooksMale(it) else voiceLooksFemale(it) }
        val chosen = explicit ?: genderMatches.ifEmpty { candidates }.maxByOrNull { it.quality }
        if (chosen == null) {
            _activeVoiceStatus.value = if (prefs.tamil) "தமிழ்/ஆங்கில இணையமில்லா குரலை நிறுவி Android குரல் அமைப்பில் தேர்ந்தெடுக்கவும்."
                else "Install an offline Tamil/English voice and select it in Android speech settings."
            return AnnouncementOutcome.NO_VOICE
        }
        val matchedGenderDistinctly = explicit != null || genderMatches.isNotEmpty()
        if (runCatching { engine.voice = chosen }.isFailure) return AnnouncementOutcome.FAILED
        if (engine.voice?.isNetworkConnectionRequired != false) return AnnouncementOutcome.NO_VOICE

        // Subtle natural vocal pitch tuning when device ships only 1 offline voice so daily Male <-> Female still feels distinct!
        val pitch = if (matchedGenderDistinctly) {
            1.0f
        } else if (desiredGender == VoiceGender.MALE) {
            0.91f
        } else {
            1.07f
        }
        runCatching { engine.setPitch(pitch) }

        val speed = when (prefs.speechRateMode) {
            0 -> 0.86f
            2 -> 1.18f
            else -> 1.0f
        }
        runCatching { engine.setSpeechRate(speed) }

        val volumeScalar = (prefs.voiceVolumePercent.coerceIn(0, 100) / 100f)
        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, volumeScalar)
        }

        val uttId = "smsguard_${UUID.randomUUID()}"
        val latch = CountDownLatch(1)
        utteranceCompletionLatches[uttId] = latch
        val status = runCatching {
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, params, uttId)
        }.getOrDefault(TextToSpeech.ERROR)

        var completed = false
        if (status == TextToSpeech.SUCCESS) {
            var waited = 0L
            while (waited < 90_000L && playbackEpoch.get() == epoch) {
                if (latch.await(150L, TimeUnit.MILLISECONDS)) {
                    completed = true
                    break
                }
                waited += 150L
            }
        }
        utteranceCompletionLatches.remove(uttId)
        val failed = failedUtterances.remove(uttId)
        return when {
            playbackEpoch.get() != epoch -> stoppedOutcome()
            status != TextToSpeech.SUCCESS || failed || !completed -> AnnouncementOutcome.FAILED
            else -> AnnouncementOutcome.SPOKEN
        }
    }

    private fun interruptActivePlayback(context: Context, reason: StopReason): Long {
        lastStopReason = reason
        val nextEpoch = playbackEpoch.incrementAndGet()
        runCatching { tts?.stop() }
        utteranceCompletionLatches.values.forEach { it.countDown() }
        utteranceCompletionLatches.clear()
        return nextEpoch
    }

    /** The owner asked for silence (Stop button in the app or on the notification). */
    fun stop(context: Context) = stop(context, StopReason.OWNER)

    private fun stop(context: Context, reason: StopReason) {
        interruptActivePlayback(context.applicationContext, reason)
        _isSpeaking.value = false
        abandonAudioFocus(context.applicationContext)
    }

    private const val SYSTEM_VOICE_START_WAIT_MS = 8_000L
    private const val ENGINE_SYSTEM = "system"

    private fun requestTransientDuckFocus(context: Context) {
        runCatching {
            val am = context.getSystemService(AudioManager::class.java) ?: return
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(speechAudioAttributes())
                .build()
            activeFocusRequest = req
            am.requestAudioFocus(req)
        }
    }

    private fun abandonAudioFocus(context: Context) {
        runCatching {
            val am = context.getSystemService(AudioManager::class.java) ?: return
            activeFocusRequest?.let { am.abandonAudioFocusRequest(it) }
            activeFocusRequest = null
        }
    }
}
