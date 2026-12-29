package com.universalrp.pulseeq.audio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import java.nio.ByteOrder
import java.nio.ByteBuffer
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.atomic.AtomicLong

/**
 * PulseEQ's built-in player — the guaranteed way to hear the 20-band engine.
 *
 * It decodes your own audio files with MediaCodec, runs every sample through
 * [EqEngine], and writes the result to an AudioTrack. Because the samples pass
 * through our code, the equalizer here is the real 20-band one, not a 5-band
 * device approximation. [tone] takes a short piece of the song once per second to say which
 * sound ranges are strong and weak in it; nothing is analysed or drawn per sample any more.
 *
 * Playback is driven by a single worker thread; the engine is shared with the
 * rest of the app.
 */
class PlayerEngine(private val context: Context, private val eq: EqEngine) {

    enum class State { IDLE, PLAYING, PAUSED, FINISHED, ERROR }

    @Volatile
    var state: State = State.IDLE
        private set

    @Volatile
    var title: String = ""
        private set

    @Volatile
    var durationMs: Long = 0L
        private set

    /** Where the decoder has reached in the current song. */
    @Volatile
    private var decodedPositionMs: Long = 0L

    /** A seek the audio thread has not applied yet, in milliseconds; -1 when there is none. */
    private val seekRequestMs = AtomicLong(-1L)

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    /** The focus request held while playing; built lazily on API 26+. */
    private var audioFocusRequest: AudioFocusRequest? = null

    /**
     * True only while the current pause is because another app took the sound briefly.
     * A regain of focus resumes playback only for this kind of pause, so a pause the
     * user asked for is never undone by the system handing focus back.
     */
    @Volatile
    private var pausedByTransientFocusLoss = false

    /**
     * Headphones unplugged or Bluetooth disconnected while playing: the sound has
     * nowhere sensible to go, so playback pauses instead of continuing on the loudspeaker.
     */
    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) pause()
        }
    }

    @Volatile
    private var noisyReceiverRegistered = false

    private val onAudioFocusChange = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS -> pauseForFocusLoss(transient = false)
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> pauseForFocusLoss(transient = true)
            AudioManager.AUDIOFOCUS_GAIN -> {
                if (pausedByTransientFocusLoss) {
                    pausedByTransientFocusLoss = false
                    resumePlayback()
                }
            }
            // AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK: playback continues unchanged; there is
            // no ducking gain stage and none was asked for.
        }
    }

    /**
     * Position shown by the transport. A seek that is still waiting for the audio thread is
     * reported straight away, so the slider stays where the finger left it.
     */
    val positionMs: Long
        get() {
            val pending = seekRequestMs.get()
            return if (pending >= 0L) pending else decodedPositionMs
        }

    @Volatile
    var errorMessage: String? = null
        private set

    /**
     * State listeners (UI, foreground service, ...). Several owners may listen at once:
     * registering replaces nothing, and each owner removes only its own listener, so the
     * UI and the service can never silence each other. Called from the audio thread;
     * listeners copy what they need. Safe to add or remove from any thread.
     */
    private val stateListeners = CopyOnWriteArraySet<(State) -> Unit>()

    fun addStateListener(listener: (State) -> Unit) {
        stateListeners.add(listener)
    }

    fun removeStateListener(listener: (State) -> Unit) {
        stateListeners.remove(listener)
    }

    private fun notifyState(newState: State) {
        stateListeners.forEach { it(newState) }
    }

    private var worker: Thread? = null
    private val pauseLock = Object()

    /** Which sound ranges are strong and weak in the current song; see [SongTone]. */
    val tone = SongTone()

    /** The 16-bit block handed to the sound output; kept so no new array is made per block. */
    private var pcm = ShortArray(0)

    @Volatile
    private var paused = false

    @Volatile
    private var stopRequested = false

    private var pendingUri: Uri? = null
    private val queuePrefs = context.getSharedPreferences("player_queue", Context.MODE_PRIVATE)
    @Volatile private var queue: List<Uri> = emptyList()
    @Volatile private var queueIndex = 0
    @Volatile var continuous = queuePrefs.getBoolean("continuous", true)
        private set
    fun toggleContinuous() { continuous = !continuous; queuePrefs.edit().putBoolean("continuous", continuous).apply() }
    @Volatile var randomMode = queuePrefs.getBoolean("random", false)
        private set
    @Volatile var repeatMode = queuePrefs.getInt("repeat", 0).coerceIn(0, 2)
        private set
    val currentUri: Uri? get() = queue.getOrNull(queueIndex)
    val queueSize: Int get() = queue.size
    /** The songs of the queue in play order, for the on-screen playlist. */
    val queueSnapshot: List<Uri> get() = queue
    /** Position of the current song in [queueSnapshot]. */
    val currentIndex: Int get() = queueIndex
    /** Goes up whenever a different set of songs is loaded, so the playlist knows to redraw. */
    @Volatile var queueVersion = 0
        private set
    fun toggleRandom() { randomMode = !randomMode; queuePrefs.edit().putBoolean("random", randomMode).apply() }
    fun cycleRepeat() { repeatMode = (repeatMode + 1) % 3; queuePrefs.edit().putInt("repeat", repeatMode).apply() }
    fun playQueue(uris: List<Uri>, start: Int = 0) {
        val selected = uris.distinct().filter { it.scheme in listOf("content", "file") }
        if (selected.isEmpty()) return
        stop(notify = false)
        if (worker?.isAlive == true) { fail("Previous audio is stopping; please try again."); return }
        if (selected != queue) queueVersion++
        queue = selected
        queueIndex = start.coerceIn(0, queue.lastIndex)
        persistQueue()
        startWorker()
    }
    private fun savedQueue(): List<Uri> = runCatching {
        val array = org.json.JSONArray(queuePrefs.getString("uris", "[]"))
        (0 until array.length().coerceAtMost(1000)).map { Uri.parse(array.getString(it)) }
    }.getOrDefault(emptyList())
    fun restoreQueue(): Boolean {
        val restored = savedQueue()
        if (restored.isEmpty()) return false
        playQueue(restored, queuePrefs.getInt("index", 0))
        return true
    }
    /**
     * Loads the saved queue so the playlist can be shown when the app opens. Nothing starts
     * playing; a queue that is already loaded is left alone.
     */
    fun preloadQueue() {
        if (queue.isNotEmpty() || worker?.isAlive == true) return
        val saved = savedQueue().distinct().filter { it.scheme in listOf("content", "file") }
        if (saved.isEmpty()) return
        queue = saved
        queueIndex = queuePrefs.getInt("index", 0).coerceIn(0, saved.lastIndex)
        queueVersion++
    }
    /** Plays the song at [index] of the current queue: a tap on a playlist row. */
    fun playAt(index: Int) { if (index in queue.indices) playQueue(queue, index) }
    fun nextTrack() {
        val next = com.universalrp.updates.PlaybackOrder.next(queue.size, queueIndex, if (repeatMode == 1) 0 else repeatMode, randomMode)
        if (next >= 0) playQueue(queue, next)
    }
    fun previousTrack() { if (queueIndex > 0) playQueue(queue, queueIndex - 1) }
    private fun persistQueue() {
        queuePrefs.edit().putString("uris", org.json.JSONArray(queue.map { it.toString() }).toString()).putInt("index", queueIndex).apply()
    }
    private fun startWorker() {
        // The sound output is ours only while we hold audio focus: ask before anything plays.
        if (!requestAudioFocus()) {
            fail("Another app is using the sound right now. Please try again.")
            return
        }
        registerNoisyReceiver()
        stopRequested = false
        paused = false
        pausedByTransientFocusLoss = false
        errorMessage = null
        worker = Thread({
            try {
                val played = mutableSetOf(queueIndex)
                while (!stopRequested) {
                    val uri = currentUri ?: break
                    pendingUri = uri
                    title = readTitle(uri)
                    seekRequestMs.set(-1L)
                    decodedPositionMs = 0L
                    durationMs = 0L
                    runPipeline(uri)
                    if (stopRequested || state != State.FINISHED) break
                    // A pause/focus loss at the file boundary must not start the next track.
                    if (paused) {
                        state = State.PAUSED
                        notifyState(state)
                        synchronized(pauseLock) { while (paused && !stopRequested) pauseLock.wait(120) }
                    }
                    if (stopRequested) break
                    if (!continuous) { state = State.FINISHED; notifyState(state); break }
                    if (randomMode && repeatMode == 2 && played.size >= queue.size) {
                        played.clear()
                        played.add(queueIndex)
                    }
                    val next = com.universalrp.updates.PlaybackOrder.next(queue.size, queueIndex, repeatMode, randomMode, played)
                    if (next < 0) { notifyState(state); break }
                    queueIndex = next
                    played.add(next)
                    persistQueue()
                }
            } finally {
                // Natural finish, error or stop: release the sound output and the
                // noisy-watch here as well as in stop(), so focus is never left held.
                runCatching { releaseAudioSession() }
            }
        }, "pulseeq-player").also { it.start() }
    }

    // -------------------------------------------------------------- public API

    fun play(uri: Uri) { playQueue(listOf(uri)) }

    fun pause() {
        if (state != State.PLAYING) {
            // Already paused by a transient focus loss: the user is pausing for real, so
            // a later regain of focus must not restart playback behind their back.
            if (pausedByTransientFocusLoss) releaseAudioSession()
            return
        }
        releaseAudioSession()
        paused = true
        state = State.PAUSED
        notifyState(state)
    }

    /**
     * Pauses because another app took the sound. A permanent loss releases the audio
     * session; a transient one keeps the focus request, so the regain of focus can
     * resume exactly this pause and no other (see [pausedByTransientFocusLoss]).
     */
    private fun pauseForFocusLoss(transient: Boolean) {
        if (state != State.PLAYING) return
        if (transient) {
            pausedByTransientFocusLoss = true
        } else {
            releaseAudioSession()
        }
        paused = true
        state = State.PAUSED
        notifyState(state)
    }

    fun resume() {
        if (state != State.PAUSED) return
        // A user pause released the focus session, so ask for the sound again; while
        // another app still holds it, staying paused is the honest answer.
        if (!requestAudioFocus()) return
        pausedByTransientFocusLoss = false
        registerNoisyReceiver()
        resumePlayback()
    }

    /** The shared tail of a resume: wake the audio thread and report PLAYING. */
    private fun resumePlayback() {
        if (state != State.PAUSED) return
        paused = false
        synchronized(pauseLock) { pauseLock.notifyAll() }
        state = State.PLAYING
        notifyState(state)
    }

    /**
     * Jumps to another time inside the current song. The audio thread applies it: the extractor
     * moves to the nearest sync sample and the decoder and equalizer start clean from there.
     * Ignored when nothing is loaded or Android could not read the song's length.
     */
    fun seekTo(targetMs: Long) {
        if (state != State.PLAYING && state != State.PAUSED) return
        val target = PlayerSeek.clampTarget(targetMs, durationMs)
        if (target < 0L) return
        seekRequestMs.set(target)
        // A paused decoder is parked on this lock; wake it so the jump is applied while paused.
        synchronized(pauseLock) { pauseLock.notifyAll() }
    }

    fun toggle() {
        when (state) {
            State.PLAYING -> pause()
            State.PAUSED -> resume()
            else -> if (queue.isNotEmpty()) playQueue(queue, queueIndex) else pendingUri?.let { play(it) }
        }
    }

    fun stop(notify: Boolean = true) {
        releaseAudioSession()
        stopRequested = true
        paused = false
        synchronized(pauseLock) { pauseLock.notifyAll() }
        worker?.let { w ->
            if (w !== Thread.currentThread()) runCatching { w.join(1500) }
        }
        worker = worker?.takeIf { it.isAlive }
        pendingUri = null
        eq.flush()
        tone.clear()
        state = State.IDLE
        seekRequestMs.set(-1L)
        decodedPositionMs = 0L
        durationMs = 0L
        title = ""
        if (notify) notifyState(state)
    }

    // ---------------------------------------------------- audio focus + noisy

    /** Asks the system for the sound output; true only when granted outright. */
    private fun requestAudioFocus(): Boolean {
        val result = if (Build.VERSION.SDK_INT >= 26) {
            val request = audioFocusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setOnAudioFocusChangeListener(onAudioFocusChange)
                .build()
                .also { audioFocusRequest = it }
            audioManager.requestAudioFocus(request)
        } else {
            @Suppress("DEPRECATION")
            audioManager.requestAudioFocus(onAudioFocusChange, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
        }
        return result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    private fun abandonAudioFocus() {
        if (Build.VERSION.SDK_INT >= 26) {
            audioFocusRequest?.let { runCatching { audioManager.abandonAudioFocusRequest(it) } }
            audioFocusRequest = null
        } else {
            @Suppress("DEPRECATION")
            runCatching { audioManager.abandonAudioFocus(onAudioFocusChange) }
        }
    }

    private fun registerNoisyReceiver() {
        if (noisyReceiverRegistered) return
        runCatching {
            ContextCompat.registerReceiver(
                context,
                noisyReceiver,
                IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            noisyReceiverRegistered = true
        }
    }

    private fun unregisterNoisyReceiver() {
        if (!noisyReceiverRegistered) return
        noisyReceiverRegistered = false
        runCatching { context.unregisterReceiver(noisyReceiver) }
    }

    /** Releases the sound output and the noisy-watch: user pause, stop and finish. */
    private fun releaseAudioSession() {
        pausedByTransientFocusLoss = false
        abandonAudioFocus()
        unregisterNoisyReceiver()
    }

    // ------------------------------------------------------------- pipeline

    private fun runPipeline(uri: Uri) {
        var extractor: MediaExtractor? = null
        var codec: MediaCodec? = null
        var track: AudioTrack? = null
        try {
            extractor = MediaExtractor()
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                extractor.setDataSource(pfd.fileDescriptor)
            } ?: run {
                fail("Cannot open that file")
                return
            }

            var trackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    trackIndex = i
                    format = f
                    break
                }
            }
            val audioFormat = format
            if (trackIndex < 0 || audioFormat == null) {
                fail("No audio track in that file")
                return
            }
            extractor.selectTrack(trackIndex)

            val mime = audioFormat.getString(MediaFormat.KEY_MIME) ?: run {
                fail("Unknown audio format")
                return
            }
            durationMs = if (audioFormat.containsKey(MediaFormat.KEY_DURATION)) {
                audioFormat.getLong(MediaFormat.KEY_DURATION) / 1000L
            } else 0L

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(audioFormat, null, null, 0)
            codec.start()

            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var outSampleRate = 48000
            var outChannels = 2
            var pcmFloat = false
            var pcm8 = false
            var framesWritten = 0L
            // Frames written to the current AudioTrack, and the song time its first frame stands for.
            // Both restart whenever the track is rebuilt (first output, a seek, a new sample rate).
            var framesInTrack = 0L
            var trackBaseMs = 0L
            var stereo = FloatArray(16384)
            // How many times in a row the sound output had to be opened again after it failed.
            var outputRebuilds = 0

            while (!stopRequested && (!outputDone || (track != null && seekRequestMs.get() >= 0L))) {
                if (track != null) {
                    val wanted = seekRequestMs.getAndSet(-1L)
                    if (wanted >= 0L) {
                        val moved = try {
                            extractor.seekTo(wanted * 1000L, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                            true
                        } catch (t: Throwable) {
                            Log.w(TAG, "Seek refused by the extractor", t)
                            false
                        }
                        if (moved) {
                            codec.flush()
                            inputDone = false
                            outputDone = false
                            // A new AudioTrack drops the sound that was already buffered and
                            // restarts its playback head at zero, which the end-of-song drain needs.
                            releaseTrack(track)
                            track = buildTrack(outSampleRate, 2)
                            eq.flush()
                            trackBaseMs = PlayerSeek.landedMs(extractor.sampleTime, wanted)
                            framesInTrack = 0L
                            decodedPositionMs = trackBaseMs
                            if (!paused) track.play()
                        }
                    }
                }
                if (paused) {
                    holdWhilePaused(track)
                    if (track != null && seekRequestMs.get() >= 0L) continue
                }
                if (stopRequested) break

                if (!inputDone) {
                    val inIndex = codec.dequeueInputBuffer(TIMEOUT_US)
                    if (inIndex >= 0) {
                        val inBuf = codec.getInputBuffer(inIndex)
                        val size = if (inBuf == null) -1 else extractor.readSampleData(inBuf, 0)
                        if (size < 0) {
                            codec.queueInputBuffer(inIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIndex, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }

                val outIndex = codec.dequeueOutputBuffer(info, TIMEOUT_US)
                when {
                    outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val of = codec.outputFormat
                        val previousRate = outSampleRate
                        if (of.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            outSampleRate = of.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (of.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            outChannels = of.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        }
                        if (of.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                            when (of.getInteger(MediaFormat.KEY_PCM_ENCODING)) {
                                AudioFormat.ENCODING_PCM_FLOAT -> pcmFloat = true
                                AudioFormat.ENCODING_PCM_8BIT -> pcm8 = true
                            }
                        }
                        // Some decoders report the format again after a seek; keep the same
                        // AudioTrack unless the sample rate really changed.
                        if (track == null || outSampleRate != previousRate) {
                            eq.configure(outSampleRate)
                            // A new song starts its own measurement; a seek inside the song keeps it.
                            tone.start(outSampleRate)
                            releaseTrack(track)
                            track = buildTrack(outSampleRate, 2)
                            trackBaseMs = decodedPositionMs
                            framesInTrack = 0L
                            if (!paused) track.play()
                        }
                        if (!paused) {
                            state = State.PLAYING
                            notifyState(state)
                        }
                    }

                    outIndex >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outIndex)
                        val audioTrack = track
                        if (outBuf != null && info.size > 0 && audioTrack != null) {
                            outBuf.position(info.offset)
                            outBuf.limit(info.offset + info.size)
                            val channels = outChannels.coerceAtLeast(1)
                            val bytesPerSample = if (pcmFloat) 4 else if (pcm8) 1 else 2
                            val frames = info.size / (bytesPerSample * channels)
                            if (frames > 0) {
                                if (stereo.size < frames * 2) stereo = FloatArray(frames * 2)
                                toStereoFloat(outBuf, channels, frames, stereo, pcmFloat, pcm8)
                                // Measured before the equalizer, so it describes the song itself.
                                tone.feed(stereo, frames)
                                eq.process(stereo, frames)
                                val delivered = writeToTrack(audioTrack, stereo, frames)
                                framesWritten += frames
                                framesInTrack += frames
                                decodedPositionMs = PlayerSeek.positionMs(trackBaseMs, framesInTrack, outSampleRate)
                                if (delivered) {
                                    outputRebuilds = 0
                                } else if (!stopRequested) {
                                    // The sound output failed or stopped taking sound (for example the
                                    // TV or headset changed). Open a new one and carry on. Before 1.14
                                    // the rest of the song was decoded at full speed into nothing.
                                    outputRebuilds++
                                    if (outputRebuilds > MAX_OUTPUT_REBUILDS) {
                                        throw IllegalStateException("The sound output keeps failing")
                                    }
                                    releaseTrack(track)
                                    track = buildTrack(outSampleRate, 2)
                                    trackBaseMs = decodedPositionMs
                                    framesInTrack = 0L
                                    if (!paused) track.play()
                                }
                                if (paused) holdWhilePaused(track)
                            }
                        }
                        codec.releaseOutputBuffer(outIndex, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                    }
                }
            }

            if (!stopRequested && framesWritten == 0L) {
                fail("This file produced no audio samples")
                return
            }
            val drainDeadline = android.os.SystemClock.elapsedRealtime() + 5000L
            while (!stopRequested && ((track?.playbackHeadPosition?.toLong() ?: framesInTrack) and 0xffffffffL) < framesInTrack && android.os.SystemClock.elapsedRealtime() < drainDeadline) {
                Thread.sleep(10)
            }
            if (!stopRequested) {
                state = State.FINISHED
                // The worker decides whether to advance only after finally releases the old audio track.
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Playback failed", t)
            if (!stopRequested) fail(t.message ?: t.javaClass.simpleName)
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor?.release() }
            runCatching { track?.stop() }
            runCatching { track?.release() }
            eq.flush()
            // A seek that arrived too late for this song must not leak into the next one.
            seekRequestMs.set(-1L)
        }
    }

    /**
     * Parks the audio thread while playback is paused. A seek request ends the wait early so the
     * jump is applied even while paused; the track only starts again once playback is resumed.
     */
    private fun holdWhilePaused(track: AudioTrack?) {
        runCatching { track?.pause() }
        synchronized(pauseLock) {
            while (paused && !stopRequested && !(track != null && seekRequestMs.get() >= 0L)) {
                pauseLock.wait(120)
            }
        }
        if (!stopRequested && !paused) runCatching { track?.play() }
    }

    private fun releaseTrack(track: AudioTrack?) {
        if (track == null) return
        runCatching { track.pause() }
        runCatching { track.flush() }
        runCatching { track.release() }
    }

    private fun buildTrack(sampleRate: Int, channels: Int): AudioTrack {
        val channelMask = if (channels == 1) {
            AudioFormat.CHANNEL_OUT_MONO
        } else {
            AudioFormat.CHANNEL_OUT_STEREO
        }
        val minBytes = AudioTrack.getMinBufferSize(
            sampleRate,
            channelMask,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(sampleRate / 4)

        return AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .build()
            )
            .setBufferSizeInBytes(minBytes * 2)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
    }

    /** Converts whatever the decoder produced into interleaved stereo floats. */
    private fun toStereoFloat(
        buffer: ByteBuffer,
        channels: Int,
        frames: Int,
        out: FloatArray,
        floatPcm: Boolean,
        eightBit: Boolean,
    ) {
        buffer.order(ByteOrder.nativeOrder())
        when {
            floatPcm -> {
                val fb = buffer.asFloatBuffer()
                var i = 0
                for (n in 0 until frames) {
                    when (channels) {
                        1 -> {
                            val v = fb.get()
                            out[i] = v
                            out[i + 1] = v
                        }
                        else -> {
                            var l = fb.get()
                            var r = fb.get()
                            var extra = 2
                            while (extra < channels && fb.hasRemaining()) {
                                val m = fb.get()
                                l = (l + m) * 0.5f
                                r = (r + m) * 0.5f
                                extra++
                            }
                            out[i] = l
                            out[i + 1] = r
                        }
                    }
                    i += 2
                }
            }

            eightBit -> {
                val bb = buffer
                var i = 0
                for (n in 0 until frames) {
                    when (channels) {
                        1 -> {
                            val v = ((bb.get().toInt() and 0xFF) - 128) / 128f
                            out[i] = v
                            out[i + 1] = v
                        }
                        else -> {
                            out[i] = ((bb.get().toInt() and 0xFF) - 128) / 128f
                            out[i + 1] = ((bb.get().toInt() and 0xFF) - 128) / 128f
                            var extra = 2
                            while (extra < channels && bb.hasRemaining()) {
                                bb.get()
                                extra++
                            }
                        }
                    }
                    i += 2
                }
            }

            else -> {
                val sb = buffer.asShortBuffer()
                var i = 0
                for (n in 0 until frames) {
                    when (channels) {
                        1 -> {
                            val v = sb.get() / 32768f
                            out[i] = v
                            out[i + 1] = v
                        }
                        else -> {
                            var l = sb.get() / 32768f
                            var r = sb.get() / 32768f
                            var extra = 2
                            while (extra < channels && sb.hasRemaining()) {
                                val m = sb.get() / 32768f
                                l = (l + m) * 0.5f
                                r = (r + m) * 0.5f
                                extra++
                            }
                            out[i] = l
                            out[i + 1] = r
                        }
                    }
                    i += 2
                }
            }
        }
    }

    /**
     * Hands one block to the sound output and waits until it is taken. Returns false when the
     * output reported an error or stopped taking sound, so the caller can open a new one instead
     * of decoding the rest of the song at full speed into nothing.
     */
    private fun writeToTrack(track: AudioTrack, stereo: FloatArray, frames: Int): Boolean {
        val total = frames * 2
        if (pcm.size < total) pcm = ShortArray(total)
        val shorts = pcm
        for (i in 0 until total) {
            val v = stereo[i].coerceIn(-1f, 1f)
            shorts[i] = (v * 32767f).toInt().toShort()
        }
        var written = 0
        var stalls = 0
        while (written < total && !stopRequested) {
            val n = track.write(shorts, written, total - written, AudioTrack.WRITE_BLOCKING)
            if (n < 0) return false
            if (n == 0) {
                // A paused output takes nothing more; the caller parks until playback resumes.
                if (paused) return true
                // Playback is wanted but the output is not running: start it and wait, never spin.
                stalls++
                if (stalls > MAX_WRITE_STALLS) return false
                runCatching { track.play() }
                Thread.sleep(STALL_WAIT_MS)
                continue
            }
            stalls = 0
            written += n
        }
        return true
    }

    private fun fail(message: String) {
        errorMessage = message
        state = State.ERROR
        notifyState(state)
    }

    private fun readTitle(uri: Uri): String {
        val retriever = MediaMetadataRetriever()
        return try {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                retriever.setDataSource(pfd.fileDescriptor)
            } ?: return displayName(uri)
            val t = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
            val a = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
            when {
                t.isNullOrBlank() -> displayName(uri)
                a.isNullOrBlank() -> t
                else -> "$a — $t"
            }
        } catch (t: Throwable) {
            displayName(uri)
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun displayName(uri: Uri): String =
        uri.lastPathSegment?.substringAfterLast('/') ?: "Audio file"

    private companion object {
        const val TAG = "PulseEQ"
        const val TIMEOUT_US = 10_000L

        /** This many failed sound outputs in a row end the song with an error. */
        const val MAX_OUTPUT_REBUILDS = 3

        /** Two seconds of an output that takes no sound (200 waits of 10 ms) count as a failure. */
        const val MAX_WRITE_STALLS = 200
        const val STALL_WAIT_MS = 10L
    }
}
