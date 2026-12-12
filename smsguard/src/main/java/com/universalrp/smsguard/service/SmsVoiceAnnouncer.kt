package com.universalrp.smsguard.service

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.universalrp.smsguard.data.GuardPrefs
import com.universalrp.smsguard.data.GuardSettingsStore
import com.universalrp.smsguard.tts.SherpaOnnxTtsEngine
import com.universalrp.smsguard.tts.SherpaVoiceCatalog
import com.universalrp.smsguard.tts.SherpaVoiceManager
import com.universalrp.smsguard.tts.TtsEngineMode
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

    private val initLatch = CountDownLatch(1)
    private val utteranceCompletionLatches = ConcurrentHashMap<String, CountDownLatch>()
    private val playbackEpoch = AtomicLong(1L)

    @Volatile
    private var screenReceiverRegistered = false

    private var activeFocusRequest: AudioFocusRequest? = null

    private val sherpaEngines = LinkedHashMap<String, SherpaOnnxTtsEngine>()

    private val screenOnReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == android.content.Intent.ACTION_SCREEN_ON) {
                context?.let { stop(it) }
            }
        }
    }

    @Synchronized
    private fun ensureScreenReceiverRegistered(appCtx: Context) {
        if (screenReceiverRegistered) return
        runCatching {
            val filter = android.content.IntentFilter(android.content.Intent.ACTION_SCREEN_ON)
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
        runCatching {
            tts = TextToSpeech(appCtx) { status ->
                synchronized(this@SmsVoiceAnnouncer) {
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
                                    utteranceId?.let { utteranceCompletionLatches.remove(it)?.countDown() }
                                }
                            })
                        }
                        refreshVoicesList()
                    }
                    initLatch.countDown()
                }
            }
        }.onFailure {
            initLatch.countDown()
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
    ) {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return
        val appCtx = context.applicationContext
        if (CallGuard.inCall(appCtx)) return
        val prefs = GuardSettingsStore.ensureLoaded(appCtx)
        if (prefs.voiceVolumePercent <= 0) return

        ensureInitialized(appCtx)
        val epoch = if (flushExisting) interruptActivePlayback(appCtx) else playbackEpoch.get()

        speechWorker.execute {
            if (playbackEpoch.get() != epoch || CallGuard.inCall(appCtx)) return@execute
            try {
                _isSpeaking.value = true
                requestTransientDuckFocus(appCtx)
                speakSingleBlocking(appCtx, cleaned, epoch)
            } finally {
                if (playbackEpoch.get() == epoch) {
                    _isSpeaking.value = false
                    abandonAudioFocus(appCtx)
                }
            }
        }
    }

    /**
     * Reads a list of queued Bank / Money SMS messages cleanly ONE BY ONE in strict order
     * with a crisp silence pause between each message (always the phone's own installed voice).
     */
    fun speakSequenceOneByOne(context: Context, utterances: List<String>, gapMs: Long = 700L) {
        val cleaned = utterances.map { it.trim() }.filter { it.isNotEmpty() }
        if (cleaned.isEmpty()) return
        val appCtx = context.applicationContext
        if (CallGuard.inCall(appCtx)) return
        val prefs = GuardSettingsStore.ensureLoaded(appCtx)
        if (prefs.voiceVolumePercent <= 0) return

        ensureInitialized(appCtx)
        val epoch = interruptActivePlayback(appCtx)

        speechWorker.execute {
            if (playbackEpoch.get() != epoch || CallGuard.inCall(appCtx)) return@execute
            try {
                _isSpeaking.value = true
                requestTransientDuckFocus(appCtx)
                for ((idx, line) in cleaned.withIndex()) {
                    if (playbackEpoch.get() != epoch || CallGuard.inCall(appCtx)) break
                    speakSingleBlocking(appCtx, line, epoch)
                    if (idx < cleaned.lastIndex && gapMs > 0L && playbackEpoch.get() == epoch) {
                        runCatching { Thread.sleep(gapMs) }
                    }
                }
            } finally {
                if (playbackEpoch.get() == epoch) {
                    _isSpeaking.value = false
                    abandonAudioFocus(appCtx)
                }
            }
        }
    }

    private fun containsTamilScript(text: String): Boolean =
        text.any { it.code in 0x0B80..0x0BFF }

    private fun resolveTargetTamilFlag(prefs: GuardPrefs, text: String): Boolean = when (prefs.voiceLanguageMode) {
        1 -> true
        2 -> false
        else -> containsTamilScript(text) || prefs.tamil
    }

    /**
     * Announcements are spoken on-device. Default is the phone's own installed system TTS voice.
     * If the user selected a downloaded sherpa-onnx voice, that is used (also on-device, no
     * network). Text never leaves the device.
     */
    private fun speakSingleBlocking(
        context: Context,
        text: String,
        epoch: Long,
    ) {
        val prefs = GuardSettingsStore.ensureLoaded(context)
        val safeText = com.universalrp.smsguard.engine.SpeechPrivacy.prepare(text) ?: return
        val useTamil = resolveTargetTamilFlag(prefs, safeText)
        if (playbackEpoch.get() != epoch) return

        val mode = TtsEngineMode.fromId(prefs.ttsEngineMode)
        if (mode == TtsEngineMode.SHERPA_ONNX) {
            val sherpaOk = speakViaSherpaBlocking(
                context = context,
                text = safeText,
                prefs = prefs,
                useTamil = useTamil,
                epoch = epoch,
            )
            if (sherpaOk) return
            // Fall back to system TTS if the downloaded voice is missing/broken.
            _activeVoiceStatus.value = if (prefs.tamil) {
                "📱 பதிவிறக்கிய குரல் கிடைக்கவில்லை — சிஸ்டம் குரலுக்கு மாறுகிறது"
            } else {
                "📱 Downloaded voice unavailable — falling back to system voice"
            }
        }

        _activeVoiceStatus.value = if (prefs.tamil) "📱 போன் சிஸ்டம் குரல்" else "📱 Installed System Voice"
        speakViaSystemTtsBlocking(
            context = context,
            text = safeText,
            prefs = prefs,
            useTamil = useTamil,
            desiredGender = dailyRotationGender(prefs, safeText),
            epoch = epoch,
        )
    }

    private fun speakViaSherpaBlocking(
        context: Context,
        text: String,
        prefs: GuardPrefs,
        useTamil: Boolean,
        epoch: Long,
    ): Boolean {
        val speed = when (prefs.speechRateMode) {
            0 -> 0.86f
            2 -> 1.18f
            else -> 1.0f
        }
        val volume = (prefs.voiceVolumePercent.coerceIn(0, 100) / 100f)

        val autoSwitch = prefs.sherpaAutoSwitchLanguage
        val segments = if (autoSwitch) splitByLanguage(text) else listOf(LanguageSegment(useTamil, text))

        // If there is no installed voice at all, bail out to system TTS.
        val anyInstalled = SherpaVoiceCatalog.voices.any { SherpaVoiceManager.isInstalled(context, it.id) }
        if (!anyInstalled) return false

        var spokeAny = false
        for (seg in segments) {
            if (playbackEpoch.get() != epoch) break
            val segText = seg.text.trim()
            if (segText.isBlank()) continue
            val pack = resolveSherpaPackForLanguage(context, prefs, preferTamil = seg.tamil)
                ?: resolveSherpaPackForLanguage(context, prefs, preferTamil = !seg.tamil)
                ?: continue
            val engine = getOrCreateSherpaEngine(context, pack) ?: continue
            if (playbackEpoch.get() != epoch) break

            _activeVoiceStatus.value = if (prefs.tamil) {
                "⬇️ ${pack.titleTa} (ஆஃப்லைன்)"
            } else {
                "⬇️ ${pack.titleEn} (offline)"
            }

            val ok = runCatching {
                engine.speak(text = segText, speed = speed, volume = volume, sid = pack.speakerId)
            }.onFailure {
                releaseSherpaEngine(pack.id)
            }.getOrDefault(false)
            if (ok) spokeAny = true
        }
        return spokeAny
    }

    private data class LanguageSegment(val tamil: Boolean, val text: String)

    /**
     * Split text into Tamil / non-Tamil runs so we can speak each with the right voice.
     * Punctuation and whitespace are attached to the current run to keep speech natural.
     */
    private fun splitByLanguage(text: String): List<LanguageSegment> {
        if (text.isBlank()) return emptyList()
        val segments = mutableListOf<LanguageSegment>()
        val current = StringBuilder()
        var currentTamil: Boolean? = null

        fun flush() {
            if (current.isNotEmpty() && currentTamil != null) {
                segments.add(LanguageSegment(currentTamil == true, current.toString()))
                current.clear()
            }
        }

        for (ch in text) {
            val isTamil = ch.code in 0x0B80..0x0BFF
            val isLatinLetter = (ch in 'A'..'Z') || (ch in 'a'..'z')
            val isStrong = isTamil || isLatinLetter
            when {
                currentTamil == null && isStrong -> {
                    currentTamil = isTamil
                    current.append(ch)
                }
                currentTamil == null -> {
                    // Leading punctuation/whitespace: keep, decide later.
                    current.append(ch)
                }
                isStrong && isTamil == currentTamil -> current.append(ch)
                isStrong && isTamil != currentTamil -> {
                    flush()
                    currentTamil = isTamil
                    current.append(ch)
                }
                else -> {
                    // Neutral char (digit, space, punctuation) — attach to current segment.
                    current.append(ch)
                }
            }
        }
        flush()

        // If we never saw a strong char, treat as English.
        if (segments.isEmpty() && text.isNotBlank()) {
            segments.add(LanguageSegment(containsTamilScript(text), text))
        }
        return segments
    }

    private fun resolveSherpaPackForLanguage(
        context: Context,
        prefs: GuardPrefs,
        preferTamil: Boolean,
    ): com.universalrp.smsguard.tts.SherpaVoicePack? {
        val preferredId = if (preferTamil) prefs.sherpaTamilVoiceId else prefs.sherpaEnglishVoiceId
        val legacyId = prefs.sherpaVoiceId

        fun installed(id: String): com.universalrp.smsguard.tts.SherpaVoicePack? {
            if (id.isBlank()) return null
            val pack = SherpaVoiceCatalog.byId(id) ?: return null
            return pack.takeIf { SherpaVoiceManager.isInstalled(context, it.id) }
        }

        fun matchesLang(pack: com.universalrp.smsguard.tts.SherpaVoicePack): Boolean =
            if (preferTamil) pack.language.tag == "ta" else pack.language.tag == "en"

        val preferred = installed(preferredId)?.takeIf { matchesLang(it) }
        if (preferred != null) return preferred

        val legacy = installed(legacyId)?.takeIf { matchesLang(it) }
        if (legacy != null) return legacy

        // Any installed voice for the requested language.
        val any = SherpaVoiceCatalog.voices.firstOrNull {
            matchesLang(it) && SherpaVoiceManager.isInstalled(context, it.id)
        }
        if (any != null) return any

        // Last resort: the other-language installed voice (better than silence).
        return installed(legacyId) ?: SherpaVoiceCatalog.voices.firstOrNull {
            SherpaVoiceManager.isInstalled(context, it.id)
        }
    }

    @Synchronized
    private fun getOrCreateSherpaEngine(context: Context, pack: com.universalrp.smsguard.tts.SherpaVoicePack): SherpaOnnxTtsEngine? {
        sherpaEngines[pack.id]?.let { return it }
        val created = runCatching {
            SherpaOnnxTtsEngine.create(context.applicationContext, pack)
        }.getOrNull() ?: return null
        // Keep at most 2 engines (one per language) to limit memory.
        while (sherpaEngines.size >= 2) {
            val oldestKey = sherpaEngines.keys.firstOrNull() ?: break
            val old = sherpaEngines.remove(oldestKey)
            runCatching { old?.release() }
        }
        sherpaEngines[pack.id] = created
        return created
    }

    @Synchronized
    fun releaseSherpaEngine() {
        val engines = sherpaEngines.values.toList()
        sherpaEngines.clear()
        engines.forEach { runCatching { it.release() } }
    }

    @Synchronized
    private fun releaseSherpaEngine(packId: String) {
        val engine = sherpaEngines.remove(packId) ?: return
        runCatching { engine.release() }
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
    ) {
        if (!ready) {
            runCatching { initLatch.await(2500L, TimeUnit.MILLISECONDS) }
        }
        val engine = tts ?: return
        if (playbackEpoch.get() != epoch) return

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
            _activeVoiceStatus.value = if (prefs.tamil) "போனில் தமிழ்/ஆங்கில உள்ளூர் குரலை நிறுவுங்கள்; SMS Guard உங்கள் உரையை இணையத்திற்கு அனுப்புவதில்லை."
                else "Install an on-device Tamil/English voice; SMS Guard never sends your text over the Internet."
            return
        }
        val matchedGenderDistinctly = explicit != null || genderMatches.isNotEmpty()
        if (runCatching { engine.voice = chosen }.isFailure) return
        if (engine.voice?.isNetworkConnectionRequired != false) return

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

        if (status == TextToSpeech.SUCCESS) {
            var waited = 0L
            while (waited < 90_000L && playbackEpoch.get() == epoch) {
                if (latch.await(150L, TimeUnit.MILLISECONDS)) break
                waited += 150L
            }
        }
        utteranceCompletionLatches.remove(uttId)
    }

    private fun interruptActivePlayback(context: Context): Long {
        val nextEpoch = playbackEpoch.incrementAndGet()
        runCatching { tts?.stop() }
        synchronized(this) {
            sherpaEngines.values.forEach { runCatching { it.stop() } }
        }
        utteranceCompletionLatches.values.forEach { it.countDown() }
        utteranceCompletionLatches.clear()
        return nextEpoch
    }

    fun stop(context: Context) {
        interruptActivePlayback(context.applicationContext)
        _isSpeaking.value = false
        abandonAudioFocus(context.applicationContext)
    }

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
