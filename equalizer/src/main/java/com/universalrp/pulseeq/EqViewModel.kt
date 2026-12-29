package com.universalrp.pulseeq

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.universalrp.pulseeq.audio.AudioFolder
import com.universalrp.pulseeq.audio.AudioFolderRules
import com.universalrp.pulseeq.audio.Bands
import com.universalrp.pulseeq.audio.DeviceEq
import com.universalrp.pulseeq.audio.EqCore
import com.universalrp.pulseeq.audio.EqSettings
import com.universalrp.pulseeq.audio.EqSettingsCodec
import com.universalrp.pulseeq.audio.EqStats
import com.universalrp.pulseeq.audio.PlayerEngine
import com.universalrp.pulseeq.audio.PlaylistTitles
import com.universalrp.pulseeq.audio.Presets
import com.universalrp.pulseeq.audio.SavedCurve
import com.universalrp.pulseeq.audio.SavedCurves
import com.universalrp.pulseeq.audio.ToneSnapshot
import com.universalrp.pulseeq.service.EqService
import com.universalrp.updates.AppStrings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class EqTab { EQUALIZER, PRESETS, PLAYER, SETTINGS, ABOUT }

data class EqUiState(
    val tab: EqTab = EqTab.EQUALIZER,
    val gains: List<Float> = List(Bands.COUNT) { 0f },
    val preampDb: Float = 0f,
    val presetName: String = Presets.FLAT.name,
    val bypass: Boolean = false,
    // service / reach
    val serviceRunning: Boolean = false,
    val systemEqWanted: Boolean = false,
    val systemEqActive: Boolean = false,
    val deviceBandInfo: String = "Unknown",
    val systemStatus: String = "",
    val cooperating: Boolean = true,
    val cooperatingSessions: Int = 0,
    val batteryOptimized: Boolean = true,
    /** The user's own named curves, in the order they were saved. */
    val savedCurves: List<SavedCurve> = emptyList(),
    // player
    val playerState: PlayerEngine.State = PlayerEngine.State.IDLE,
    val playerTitle: String = "",
    val playerError: String? = null,
    val playerPositionMs: Long = 0L,
    val playerDurationMs: Long = 0L,
    val lastUri: String? = null,
    val lastTitle: String? = null,
    val continuous: Boolean = true,
    val randomMode: Boolean = false,
    val repeatMode: Int = 0,
    val queueSize: Int = 0,
    /** True while a chosen folder is being read for songs. */
    val folderBusy: Boolean = false,
    /** Names of the queued songs in play order, for the tappable playlist. */
    val playlist: List<String> = emptyList(),
    /** Row of [playlist] that is loaded in the player, or -1 when the queue is empty. */
    val queueIndex: Int = -1,
    /** Which sound ranges are strong and weak in the current song; null until enough has played. */
    val songTone: ToneSnapshot? = null,
    // diagnostics
    val engineInfo: String = "",
    val message: String? = null,
)

class EqViewModel(app: Application) : AndroidViewModel(app) {

    private val ctx: Context = app.applicationContext
    private val settings: EqSettings = EqCore.settings(ctx)
    private val player: PlayerEngine = EqCore.player(ctx)

    private val _state = MutableStateFlow(
        EqUiState(
            gains = settings.gains,
            preampDb = settings.preampDb,
            presetName = settings.presetName,
            bypass = settings.bypass,
            systemEqWanted = settings.systemEqWanted,
            cooperating = settings.cooperating,
            savedCurves = settings.savedCurves,
            lastUri = settings.lastUri,
            lastTitle = settings.lastTitle,
            // The mode symbols must show the saved choice from the first frame.
            continuous = player.continuous,
            randomMode = player.randomMode,
            repeatMode = player.repeatMode,
        )
    )
    val state: StateFlow<EqUiState> = _state

    /** The queue the on-screen playlist was built from; see [syncPlaylist]. */
    private var playlistVersion = -1
    private var playlistJob: Job? = null

    /**
     * This ViewModel's own player listener, kept as one instance so it can be removed
     * again without touching the foreground service's listener (or anyone else's).
     */
    private val playerStateListener: (PlayerEngine.State) -> Unit = { st ->
        player.currentUri?.let {
            settings.lastUri = it.toString()
            // Stop clears the engine's title; keep the last real name on screen instead of a blank line.
            if (player.title.isNotBlank()) settings.lastTitle = player.title
        }
        mutate { it.copy(playerState = st, lastUri = settings.lastUri, lastTitle = settings.lastTitle) }
    }

    init {
        EqCore.refreshFromSettings(ctx)
        // Show the saved songs straight away; nothing plays until the user asks.
        player.preloadQueue()
        refresh()
        syncPlaylist()
        player.addStateListener(playerStateListener)
        // A light ticker so the transport bar and status stay truthful.
        viewModelScope.launch {
            var tick = 0
            while (true) {
                delay(700)
                // The battery setting is a system call and changes rarely: ask about every ten
                // seconds instead of on every tick.
                val battery = if (tick % 15 == 0) isBatteryOptimized() else _state.value.batteryOptimized
                tick++
                mutate {
                    it.copy(
                        playerState = player.state,
                        continuous = player.continuous,
                        randomMode = player.randomMode,
                        repeatMode = player.repeatMode,
                        queueSize = player.queueSize,
                        queueIndex = currentQueueIndex(),
                        playerTitle = player.title,
                        playerError = player.errorMessage,
                        playerPositionMs = player.positionMs,
                        playerDurationMs = player.durationMs,
                        systemEqActive = DeviceEq.globalActive,
                        systemStatus = DeviceEq.status,
                        cooperatingSessions = DeviceEq.cooperatingSessions,
                        serviceRunning = settings.serviceWanted,
                        batteryOptimized = battery,
                        songTone = player.tone.snapshot,
                    )
                }
                syncPlaylist()
            }
        }
    }

    private fun currentQueueIndex(): Int = if (player.queueSize > 0) player.currentIndex else -1

    /**
     * Rebuilds the playlist names when a different queue has been loaded. Naming songs that were
     * picked one by one asks their storage provider, so it runs off the main thread; a newer
     * queue cancels the naming of an older one.
     */
    private fun syncPlaylist() {
        val version = player.queueVersion
        if (version == playlistVersion) return
        playlistVersion = version
        val songs = player.queueSnapshot
        playlistJob?.cancel()
        playlistJob = viewModelScope.launch {
            val names = withContext(Dispatchers.IO) { PlaylistTitles.resolve(ctx, songs) }
            mutate { it.copy(playlist = names, queueSize = songs.size, queueIndex = currentQueueIndex()) }
        }
    }

    private fun mutate(block: (EqUiState) -> EqUiState) = _state.update(block)

    fun refresh() {
        mutate {
            it.copy(
                gains = settings.gains,
                preampDb = settings.preampDb,
                presetName = settings.presetName,
                bypass = settings.bypass,
                serviceRunning = settings.serviceWanted,
                systemEqWanted = settings.systemEqWanted,
                systemEqActive = DeviceEq.globalActive,
                systemStatus = DeviceEq.status,
                deviceBandInfo = DeviceEq.deviceBandInfo,
                cooperatingSessions = DeviceEq.cooperatingSessions,
                batteryOptimized = isBatteryOptimized(),
                playerState = player.state,
                playerTitle = player.title,
                playerError = player.errorMessage,
                playerPositionMs = player.positionMs,
                playerDurationMs = player.durationMs,
                lastUri = settings.lastUri,
                lastTitle = settings.lastTitle,
                engineInfo = engineInfo(),
            )
        }
    }

    fun navigate(tab: EqTab) = mutate { it.copy(tab = tab) }
    fun dismissMessage() = mutate { it.copy(message = null) }

    // ------------------------------------------------------------------ curve

    fun setBand(index: Int, gainDb: Float) {
        val next = _state.value.gains.toMutableList()
        if (index !in next.indices) return
        next[index] = EqSettingsCodec.sanitizeGain(gainDb)
        val preamp = autoPreamp(next)
        EqCore.applyCurve(ctx, next, preamp)
        mutate {
            it.copy(
                gains = next,
                preampDb = preamp,
                presetName = settings.presetName,
            )
        }
    }

    fun resetFlat() {
        EqCore.applyCurve(ctx, List(Bands.COUNT) { 0f }, 0f)
        refresh()
    }

    fun applyPreset(preset: com.universalrp.pulseeq.audio.EqPreset) {
        EqCore.applyPreset(ctx, preset)
        mutate {
            it.copy(
                gains = preset.gains.toList(),
                preampDb = preset.preampDb,
                presetName = preset.name,
            )
        }
        com.universalrp.pulseeq.audio.Sfx.tick(ctx)
    }

    fun setPreamp(db: Float) {
        val safe = EqSettingsCodec.sanitizePreamp(db)
        EqCore.applyCurve(ctx, _state.value.gains, safe)
        mutate { it.copy(preampDb = safe) }
    }

    fun setBypass(on: Boolean) {
        EqCore.setBypass(ctx, on)
        mutate { it.copy(bypass = on) }
    }

    fun nudgeAll(delta: Float) {
        val safeDelta = delta.takeIf { it.isFinite() } ?: 0f
        val next = _state.value.gains.map { EqSettingsCodec.sanitizeGain(it + safeDelta) }
        val preamp = autoPreamp(next)
        EqCore.applyCurve(ctx, next, preamp)
        mutate { it.copy(gains = next, preampDb = preamp, presetName = settings.presetName) }
    }

    /** Keeps the loudest boost at 0 dB, the way a sane EQ should. */
    private fun autoPreamp(gains: List<Float>): Float {
        val maxGain = gains.maxOrNull() ?: 0f
        return (-maxGain).coerceIn(-12f, 0f)
    }

    // ---------------------------------------------------------------- service

    fun setServiceWanted(on: Boolean) {
        settings.serviceWanted = on
        settings.systemEqWanted = on
        if (on) {
            EqService.start(ctx)
            mutate { it.copy(message = "PulseEQ will keep running in the background — you can close the app.") }
        } else {
            EqService.stop(ctx)
            DeviceEq.releaseEverything()
            mutate { it.copy(message = "Background equalizer stopped.") }
        }
        refresh()
    }

    fun setSystemEqWanted(on: Boolean) {
        settings.systemEqWanted = on
        if (on) {
            if (!settings.serviceWanted) setServiceWanted(true)
            val ok = EqCore.startGlobal()
            mutate {
                it.copy(
                    systemEqActive = ok,
                    message = if (ok)
                        "System-wide effect attached."
                    else
                        "Your ROM blocked system-wide effects. The PulseEQ player and cooperating apps still work — see Settings for details.",
                )
            }
        } else {
            EqCore.stopGlobal()
        }
        refresh()
    }

    fun setCooperating(on: Boolean) {
        settings.cooperating = on
        if (!on) DeviceEq.releaseAllSessions()
        refresh()
    }

    fun requestIgnoreBatteryOptimizations() {
        try {
            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                .setData(Uri.parse("package:" + ctx.packageName))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(intent)
        } catch (t: Throwable) {
            try {
                ctx.startActivity(
                    Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            } catch (t2: Throwable) {
                mutate { it.copy(message = "Open Settings → Apps → PulseEQ → Battery and choose “Unrestricted”.") }
            }
        }
    }

    fun isBatteryOptimized(): Boolean {
        return try {
            val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
            val ignoring = pm.isIgnoringBatteryOptimizations(ctx.packageName)
            ignoring == false
        } catch (t: Throwable) {
            true
        }
    }

    // ------------------------------------------------------------ saved curves

    /** A free "My curve N" name to offer in the save dialog, so one tap is enough on a TV remote. */
    fun suggestedCurveName(): String =
        SavedCurves.suggestName(_state.value.savedCurves, AppStrings.translate("My curve"))

    /**
     * Saves the 20 gains and the preamp that are on screen under [rawName]. A curve that already
     * has this name is replaced. Returns null when it was saved. When the name cannot be used or
     * the list is full it returns the reason (an English catalogue key), which the dialog shows
     * inside itself and stays open: a message under the dialog would be hidden by it.
     */
    fun saveCurve(rawName: String): String? {
        val name = SavedCurves.cleanName(rawName)
        if (name.isEmpty()) return "Type a name first."
        if (SavedCurves.isReserved(name)) return "That name belongs to a built-in preset. Choose another name."
        val current = _state.value
        val updated = SavedCurves.put(
            settings.savedCurves,
            SavedCurve(name, current.gains.toList(), EqSettingsCodec.sanitizePreamp(current.preampDb)),
        )
            ?: return "The list is full. Delete a saved curve first."
        settings.savedCurves = updated
        settings.presetName = name
        mutate { it.copy(savedCurves = updated, presetName = name, message = AppStrings.translate("Curve saved.")) }
        return null
    }

    /** A tap on a saved curve: its 20 gains and its preamp go to the faders and the sound. */
    fun applySaved(curve: SavedCurve) {
        EqCore.applyCurve(ctx, curve.gains, curve.preampDb)
        settings.presetName = curve.name
        mutate {
            it.copy(
                gains = settings.gains,
                preampDb = settings.preampDb,
                presetName = curve.name,
            )
        }
        com.universalrp.pulseeq.audio.Sfx.tick(ctx)
    }

    /** Removes a saved curve from the list. The faders stay where they are. */
    fun deleteSaved(name: String) {
        val updated = SavedCurves.remove(settings.savedCurves, name)
        settings.savedCurves = updated
        val nowNamed = SavedCurves.nameFor(_state.value.gains, updated)
        settings.presetName = nowNamed
        mutate { it.copy(savedCurves = updated, presetName = nowNamed, message = AppStrings.translate("Saved curve deleted.")) }
    }

    // ----------------------------------------------------------------- player

    fun playFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        uris.forEach { uri -> runCatching { ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } }
        EqService.start(ctx)
        player.playQueue(uris.take(1000))
        settings.lastUri = uris.first().toString()
        syncPlaylist()
    }

    /**
     * Plays every song of a folder picked with Android's folder picker: the folder's own songs
     * first, then its sub-folders, each in file-manager order. One saved read grant on the
     * folder covers all of its songs, so the queue still opens after a restart.
     */
    fun playFolder(treeUri: Uri) {
        if (_state.value.folderBusy) return
        runCatching { ctx.contentResolver.takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        mutate { it.copy(folderBusy = true) }
        viewModelScope.launch {
            // Listing a folder asks its storage provider; keep that off the main thread.
            val songs = withContext(Dispatchers.IO) {
                runCatching { AudioFolder.listSongs(ctx, treeUri) }.getOrNull()
            }
            if (songs == null) {
                mutate { it.copy(folderBusy = false, message = AppStrings.translate("Could not read that folder.")) }
            } else if (songs.isEmpty()) {
                mutate { it.copy(folderBusy = false, message = AppStrings.translate("No audio files were found in that folder.")) }
            } else {
                EqService.start(ctx)
                player.playQueue(songs.take(AudioFolderRules.MAX_SONGS))
                settings.lastUri = songs.first().toString()
                val found = if (songs.size == 1) "1 song found" else "${songs.size} songs found"
                mutate { it.copy(folderBusy = false, queueSize = player.queueSize, message = AppStrings.translate(found)) }
                syncPlaylist()
            }
        }
    }

    /** A tap on a playlist row: play that song now. */
    fun playAt(index: Int) {
        EqService.start(ctx)
        player.playAt(index)
        mutate { it.copy(queueIndex = currentQueueIndex()) }
    }

    /** Moves inside the current song; the slider calls this when the finger lifts. */
    fun seekTo(positionMs: Long) {
        player.seekTo(positionMs)
        mutate { it.copy(playerPositionMs = player.positionMs) }
    }

    // The mode buttons are symbols without words, so each change is also said in a short message.
    fun toggleContinuous() {
        player.toggleContinuous()
        val said = if (player.continuous) AppStrings.translate("Continuous: on") else AppStrings.translate("Continuous: off")
        mutate { it.copy(continuous = player.continuous, message = said) }
    }
    fun toggleRandom() {
        player.toggleRandom()
        val said = if (player.randomMode) AppStrings.translate("Random: on") else AppStrings.translate("Random: off")
        mutate { it.copy(randomMode = player.randomMode, message = said) }
    }
    fun cycleRepeat() {
        player.cycleRepeat()
        val said = when (player.repeatMode) {
            1 -> AppStrings.translate("Repeat: one")
            2 -> AppStrings.translate("Repeat: all")
            else -> AppStrings.translate("Repeat: off")
        }
        mutate { it.copy(repeatMode = player.repeatMode, message = said) }
    }
    fun nextTrack() { player.nextTrack(); mutate { it.copy(queueIndex = currentQueueIndex()) } }
    fun previousTrack() { player.previousTrack(); mutate { it.copy(queueIndex = currentQueueIndex()) } }

    fun playFile(uri: Uri) {
        try {
            ctx.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        } catch (t: Throwable) {
            // Not every picker grants a persistable permission; the immediate read still works.
        }
        settings.lastUri = uri.toString()
        val title = player.title.ifBlank { uri.lastPathSegment ?: "Audio file" }
        settings.lastTitle = title
        EqService.start(ctx)
        player.play(uri)
        mutate { it.copy(playerState = player.state, playerTitle = player.title, lastUri = uri.toString()) }
    }

    fun resumeLast() {
        val uri = _state.value.lastUri?.let { Uri.parse(it) } ?: return
        EqService.start(ctx)
        if (!player.restoreQueue()) player.play(uri)
    }

    fun togglePlayPause() {
        if (player.state == PlayerEngine.State.PLAYING || player.state == PlayerEngine.State.PAUSED) {
            player.toggle()
        } else {
            resumeLast()
        }
        mutate { it.copy(playerState = player.state, playerTitle = player.title) }
    }

    fun stopPlayer() {
        player.stop()
        mutate { it.copy(playerState = player.state) }
    }

    // ------------------------------------------------------------ diagnostics

    private fun engineInfo(): String {
        val t = EqStats.currentSampleRate
        return buildString {
            append("20-band peaking EQ (own DSP)\n")
            append("Sample rate: ${if (t > 0) "$t Hz" else "reported by the player when it starts"}\n")
            append("Preamp: %.1f dB • Soft limiter: on\n".format(_state.value.preampDb))
            append("Device effects: ${DeviceEq.deviceBandInfo}\n")
            append("Frames processed: ${EqStats.framesProcessed}\n")
            append("Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        }
    }

    fun copyDiagnostics() {
        val text = _state.value.engineInfo + "\n" + _state.value.systemStatus
        val clipboard = ctx.getSystemService(Context.CLIPBOARD_SERVICE)
            as android.content.ClipboardManager
        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("PulseEQ info", text))
        mutate { it.copy(message = "Copied.") }
    }

    override fun onCleared() {
        player.removeStateListener(playerStateListener)
        super.onCleared()
    }
}
