package com.universalrp.vasanthi

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.text.SpannableString
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.ImageButton
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The floating window, and everything behind it.
 *
 * Vasanthi AI's whole value is that it works while the user is in another app: a deaf person
 * reading a message needs to know someone is at the door without leaving the message. So the
 * microphone, the classifier, the recogniser and the on-screen panel all live in a Service, not in
 * an Activity, and the Activity is only the full-screen view and the history.
 *
 * The overlay is built from plain views rather than Compose, and that is a correctness decision
 * rather than a stylistic one. A ComposeView added to the WindowManager has no
 * ViewTreeLifecycleOwner, because the WindowManager's view root is not a ComponentActivity, and
 * WindowRecomposer throws the moment it tries to compose. The panel is a small, fixed layout, so
 * plain views cost nothing here and remove an entire class of crash.
 */
class FloatingService : Service() {

    private lateinit var windowManager: WindowManager
    private var bubbleView: View? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var panelView: View? = null
    private var panelParams: WindowManager.LayoutParams? = null

    private var audioRecord: AudioRecord? = null
    private var captureThread: Thread? = null
    private var classifier: SoundClassifier? = null
    private var speech: SpeechEngine? = null
    private var vibrator: Vibrator? = null

    private val handler = Handler(Looper.getMainLooper())

    /** Ring buffer, because a read is not guaranteed to return a whole window. */
    private var pending = FloatArray(SoundClassifier.WINDOW_SAMPLES)
    private var pendingCount = 0

    private var lastUrgentHandled = 0L

    /**
     * The panel's views, resolved once when it is opened.
     *
     * refreshPanel() runs four times a second, and resolving eight views by id each time is eight
     * tree walks four times a second. On the 4 GB Samsung this app is built for that is real work
     * for nothing, so the references are held instead.
     */
    private class PanelViews(val root: View) {
        val title: TextView = root.findViewById(R.id.panel_title)
        val nowLabel: TextView = root.findViewById(R.id.panel_now_label)
        val sound: TextView = root.findViewById(R.id.panel_sound)
        val confidence: ProgressBar = root.findViewById(R.id.panel_confidence)
        val confidenceNote: TextView = root.findViewById(R.id.panel_confidence_note)
        val level: ProgressBar = root.findViewById(R.id.panel_level)
        val levelLabel: TextView = root.findViewById(R.id.panel_level_label)
        val levelNote: TextView = root.findViewById(R.id.panel_level_note)
        val speech: TextView = root.findViewById(R.id.panel_speech)
        val speechScroll: ScrollView = root.findViewById(R.id.panel_speech_scroll)
        val soundToggle: Button = root.findViewById(R.id.panel_sound_toggle)
        val voiceToggle: Button = root.findViewById(R.id.panel_voice_toggle)
        val mode: TextView = root.findViewById(R.id.panel_mode)
    }

    private var panelViews: PanelViews? = null

    override fun onCreate() {
        super.onCreate()
        VasanthiState.attach(this)
        windowManager = getSystemService(WindowManager::class.java)
        vibrator = resolveVibrator()
        // Only downloads the Tamil model if the recogniser ever hands back English, so a
        // Tamil-speaking household never pays for a capability it does not use.
        TamilTranslator.prepare()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                // The only thing that ends the service. Everything else just pauses the microphone
                // and leaves the notification, and the bubble, where they were.
                stopEverything()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE -> {
                if (!enterForeground()) return START_NOT_STICKY
                if (VasanthiState.listening) {
                    pauseListening()
                } else {
                    if (!VasanthiState.overlayVisible) showBubble()
                    startListening()
                    refreshNotification()
                }
                return START_STICKY
            }
            ACTION_APPLY -> {
                // A switch on the main screen changed which pipelines should run. The service is
                // already up (applySettings only sends this while listening or visible), so just
                // apply the new combination and redraw panel and notification to match.
                applyEnabled()
                refreshPanel()
                refreshNotification()
                return START_STICKY
            }
        }
        if (!enterForeground()) return START_NOT_STICKY
        if (!VasanthiState.overlayVisible) showBubble()
        startListening()
        return START_STICKY
    }

    /**
     * Puts the service in the foreground, or gives up.
     *
     * Android 14 refuses a microphone foreground service started from the background, and there is
     * nothing to fall back to, so it says nothing rather than half-starting.
     */
    private fun enterForeground(): Boolean = try {
        startInForeground()
        true
    } catch (error: Exception) {
        stopSelf()
        false
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stopEverything()
        super.onDestroy()
    }

    // ---------------------------------------------------------------- foreground

    private fun startInForeground(): Notification {
        val listening = VasanthiState.listening
        val notification = buildNotification(listening)
        postForeground(notification, listening)
        return notification
    }

    private fun buildNotification(listening: Boolean): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.notification_channel_description)
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }

        // The toggle is the reason this notification exists: the owner asked to be able to turn
        // listening on without going to find the app, and a notification that only offers a stop
        // makes him hunt for the launcher every time.
        val toggleIntent = Intent(this, FloatingService::class.java).setAction(ACTION_TOGGLE)
        // Starting from a notification action can happen while the app is in the background;
        // a foreground-service PendingIntent on API 26+ keeps that from throwing.
        val togglePending = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            PendingIntent.getForegroundService(
                this,
                1,
                toggleIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        } else {
            PendingIntent.getService(
                this,
                1,
                toggleIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
        val stopIntent = Intent(this, FloatingService::class.java).setAction(ACTION_STOP)
        val stopPending = PendingIntent.getService(
            this,
            0,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(
                getString(
                    if (listening) R.string.notification_title else R.string.notification_paused_title,
                ),
            )
            .setContentText(
                getString(
                    if (listening) R.string.notification_text else R.string.notification_paused_text,
                ),
            )
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(
                R.drawable.ic_notification,
                getString(
                    if (listening) R.string.stop else R.string.notification_action_start,
                ),
                togglePending,
            )
            .addAction(
                R.drawable.ic_close,
                getString(R.string.notification_action_close),
                stopPending,
            )
            .build()
        return notification
    }

    /**
     * Puts the service in the foreground, with the microphone type only while it has the microphone.
     *
     * A microphone-typed foreground service that never touches the microphone is timed out by
     * Android 15 and stopped, and this service is now meant to outlive a pause. The fallback is
     * there because a build that rejects a type of zero should still end up foregrounded with a
     * notification rather than not foregrounded at all.
     */
    private fun postForeground(notification: Notification, listening: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val type = if (listening) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            } else {
                0
            }
            val posted = runCatching { startForeground(NOTIFICATION_ID, notification, type) }
            if (posted.isSuccess) return
        }
        // Not caught: during the initial enterForeground() a failure here must reach its
        // catch, which stops the service cleanly, instead of leaving a service that believes
        // it is foreground and is later killed with ForegroundServiceDidNotStartInTimeException.
        // The refresh path already catches around startInForeground().
        startForeground(NOTIFICATION_ID, notification)
    }

    /** Redraws the notification to say what the app is doing now, without restarting anything. */
    private fun refreshNotification() {
        runCatching {
            if (VasanthiState.listening) {
                startInForeground()
            } else {
                // Paused: the service is already foreground, so update its notification in
                // place. Re-entering startForeground with type 0 is rejected on Android 14+.
                val notification = buildNotification(false)
                getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification)
            }
        }
    }

    /**
     * Stops the microphone but leaves the service, the notification and the bubble in place.
     *
     * This is what turning both switches off does. The alternative - tearing the whole service
     * down - is what 1.1 did, and it is the behaviour the owner was complaining about.
     */
    private fun pauseListening() {
        handler.removeCallbacks(refresher)
        stopListening()
        refreshNotification()
    }

    // ---------------------------------------------------------------- overlay

    private fun overlayType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

    private fun showBubble() {
        if (bubbleView != null) return
        val view = LayoutInflater.from(this).inflate(R.layout.overlay_bubble, null)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType(),
            // NOT_FOCUSABLE so the overlay never steals the keyboard from whatever app is open,
            // and LAYOUT_NO_LIMITS so it can be dragged to the very edge of the screen.
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0
            y = BUBBLE_START_Y
        }
        view.setOnTouchListener(BubbleTouchListener(params))
        runCatching { windowManager.addView(view, params) }
            .onSuccess {
                bubbleView = view
                bubbleParams = params
                VasanthiState.overlayVisible = true
            }
    }

    private fun removeBubble() {
        bubbleView?.let { runCatching { windowManager.removeView(it) } }
        bubbleView = null
        bubbleParams = null
        VasanthiState.overlayVisible = false
    }

    private fun showPanel() {
        if (panelView != null) {
            removePanel()
            return
        }
        val view = LayoutInflater.from(this).inflate(R.layout.overlay_panel, null)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.CENTER
        }
        view.findViewById<ImageButton>(R.id.panel_close).setOnClickListener { removePanel() }
        view.findViewById<ImageButton>(R.id.panel_open_app).setOnClickListener {
            startActivity(
                Intent(this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
        // A switch is thrown by hand, at any moment, from a tap on a view a Service owns. Neither
        // the apply nor the redraw may take the process down with it.
        view.findViewById<Button>(R.id.panel_sound_toggle).setOnClickListener {
            runCatching {
                VasanthiState.soundEnabled = !VasanthiState.soundEnabled
                applyEnabled()
                refreshPanel()
            }
        }
        view.findViewById<Button>(R.id.panel_voice_toggle).setOnClickListener {
            runCatching {
                VasanthiState.voiceEnabled = !VasanthiState.voiceEnabled
                applyEnabled()
                refreshPanel()
            }
        }
        runCatching { windowManager.addView(view, params) }
            .onSuccess {
                panelView = view
                panelParams = params
                panelViews = PanelViews(view)
                refreshPanel()
            }
    }

    private fun removePanel() {
        panelView?.let { runCatching { windowManager.removeView(it) } }
        panelView = null
        panelParams = null
        panelViews = null
    }

    /** Drags the bubble, and tells a tap apart from a drag. */
    private inner class BubbleTouchListener(
        private val params: WindowManager.LayoutParams,
    ) : View.OnTouchListener {
        private var startX = 0
        private var startY = 0
        private var downX = 0f
        private var downY = 0f
        private var dragged = false

        override fun onTouch(view: View, event: MotionEvent): Boolean {
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x
                    startY = params.y
                    downX = event.rawX
                    downY = event.rawY
                    dragged = false
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    if (!dragged && (abs(dx) > TAP_SLOP || abs(dy) > TAP_SLOP)) dragged = true
                    if (dragged) {
                        params.x = startX + dx.roundToInt()
                        params.y = startY + dy.roundToInt()
                        runCatching { windowManager.updateViewLayout(view, params) }
                    }
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    if (!dragged) showPanel()
                    return true
                }
            }
            return false
        }
    }

    // ---------------------------------------------------------------- listening

    private fun startListening() {
        if (VasanthiState.listening) return
        if (!VasanthiState.anyEnabled) return
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            VasanthiState.problem = RecognitionProblem.NO_RECOGNISER
            return
        }

        VasanthiState.listening = true
        classifier = classifier ?: SoundClassifier.create(this)
        if (VasanthiState.soundEnabled) startCapture()
        if (VasanthiState.voiceEnabled) startSpeech()

        handler.post(refresher)
        if (VasanthiState.voiceEnabled) scheduleSpeechAttempt()
        // The service was put in the foreground before listening began, so the notification was
        // drawn saying it was stopped. Redraw it now that it is not.
        refreshNotification()
    }

    /**
     * Creates the recogniser and wires it to the microphone handover.
     *
     * The microphone is handed over for one attempt at a time and taken straight back, because the
     * recognition service runs in another application's process and cannot share the microphone
     * with the classifier that names sounds.
     */
    private fun startSpeech() {
        speech = speech ?: SpeechEngine(this)
        speech?.onAttemptStarting = { releaseMic() }
        speech?.onAttemptFinished = { onSpeechAttemptFinished() }
        speech?.start(
            onText = { text -> VasanthiState.recordSpeech(text) },
            onPartial = { text -> VasanthiState.liveSpeech = text },
            onProblemChanged = { problem -> VasanthiState.problem = problem },
        )
    }

    /**
     * Applies a change to either switch without disturbing the other.
     *
     * They are separate switches rather than one master because they compete for a single
     * microphone. Turning sound naming off hands it to the recogniser outright, which is both more
     * accurate and reaches further, and that is the whole reason the owner asked for two.
     */
    private fun applyEnabled() {
        if (!VasanthiState.anyEnabled) {
            // Nothing is on, so the microphone closes - but the service, the notification and the
            // bubble stay, so he can start again with one tap from anywhere.
            pauseListening()
            return
        }
        if (!VasanthiState.listening) {
            startListening()
            return
        }
        if (VasanthiState.soundEnabled) {
            if (audioRecord == null && !micWithRecognizer) startCapture()
        } else {
            closeClassifierMic()
        }
        if (VasanthiState.voiceEnabled) {
            // Always, not only when the engine is missing. start() is what sets running back to
            // true, and an engine that was stopped by the switch being thrown off stays stopped
            // until start() is called on it again.
            startSpeech()
            scheduleSpeechAttempt()
        } else {
            handler.removeCallbacks(speechTick)
            handler.removeCallbacks(speechWatchdog)
            speech?.stop()
        }
    }

    private fun stopListening() {
        handler.removeCallbacks(speechTick)
        handler.removeCallbacks(speechWatchdog)
        closeClassifierMic()
        micWithRecognizer = false
        speech?.stop()
        VasanthiState.onStopped()
    }

    // ---------------------------------------------------------------- microphone sharing

    /**
     * True while the recogniser holds the microphone and the classifier is paused.
     *
     * The classifier needs the raw microphone continuously to name sounds, and the recogniser
     * needs it too. They cannot have it at the same time: the recognition service runs inside
     * another application's process, and Android will not let two applications capture at once.
     * The first version of this app held the microphone open for the classifier and then asked the
     * recogniser to start anyway, so every attempt failed and the app reported that the phone had
     * no recogniser at all, while sound naming worked perfectly.
     *
     * So the microphone is handed over for one attempt at a time. Sound naming is the app's
     * primary job and it is never stopped for long.
     */
    private var micWithRecognizer = false

    /**
     * Hands the microphone to the recogniser.
     *
     * The reader thread is waited for before the AudioRecord it reads from is released. Releasing
     * under a live reader is a native crash, and this runs several times a minute, so it is the
     * one thing here that must never be hurried.
     */
    private fun releaseMic() {
        if (micWithRecognizer) return
        micWithRecognizer = true
        closeClassifierMic()
    }

    /**
     * Closes the classifier's microphone, leaving the recogniser's alone.
     *
     * The reader thread is waited for before the AudioRecord it reads from is released. Releasing
     * under a live reader is a native crash, and this runs several times a minute and again every
     * time a switch is thrown, so it is the one thing here that must never be hurried.
     */
    private fun closeClassifierMic() {
        val record = audioRecord
        val reader = captureThread
        audioRecord = null
        captureThread = null
        // stop() before anything else: it is what makes a read that is already in flight return,
        // so the thread leaves its loop on its own rather than having to be killed under it.
        runCatching { record?.stop() }
        reader?.interrupt()
        runCatching { reader?.join(READER_JOIN_MS) }
        if (reader != null && reader.isAlive) {
            // It did not leave in time. Leave the object stopped rather than release it under a
            // thread that is still reading, and accept that the classifier pauses for this
            // cycle: a missed sound is recoverable, a crash is not.
            runCatching { record?.stop() }
        } else {
            runCatching { record?.release() }
        }
        // Drop the half-filled window rather than carry it across the gap, so a window is never
        // half from before the handover and half from after it.
        pendingCount = 0
        VasanthiState.level = 0f
    }

    /** Takes the microphone back for the classifier. */
    private fun resumeMic() {
        micWithRecognizer = false
        pendingCount = 0
        if (VasanthiState.listening) startCapture()
    }

    /**
     * Gives the recogniser a turn with the microphone, unless it has given up.
     *
     * The type is written out rather than inferred: this runnable schedules the watchdog and the
     * watchdog schedules this one, so leaving either type to inference is a cycle the compiler
     * refuses to resolve.
     */
    private val speechTick: Runnable = object : Runnable {
        override fun run() {
            if (!VasanthiState.listening) return
            if (!VasanthiState.voiceEnabled) return
            if (VasanthiState.problem == RecognitionProblem.NO_RECOGNISER) return
            if (micWithRecognizer) {
                // Every path that posts this tick has already taken the microphone back, so this
                // should be unreachable. Reschedule rather than silently stopping recognition for
                // good, which is the one failure this schedule must not have.
                handler.postDelayed(this, SPEECH_GAP_MS)
                return
            }
            // Sound naming is off, so the recogniser can have the microphone outright and listen
            // without interruption. That is both more accurate and reaches further, which is what
            // the owner asked for when he asked for two switches.
            if (!VasanthiState.soundEnabled) {
                val started = speech?.attempt() ?: false
                if (!started) {
                    handler.postDelayed(this, SPEECH_GAP_MS)
                } else {
                    handler.postDelayed(speechWatchdog, SPEECH_MAX_MS)
                }
                return
            }
            releaseMic()
            val started = speech?.attempt() ?: false
            if (!started) {
                resumeMic()
                handler.postDelayed(this, SPEECH_GAP_MS)
                return
            }
            handler.postDelayed(speechWatchdog, SPEECH_MAX_MS)
        }
    }

    /**
     * A recogniser that never reports back must not keep the microphone.
     *
     * The platform is not obliged to call the listener at all, and a silent recogniser would
     * otherwise stop sound naming for good, which is the one failure this app cannot afford.
     */
    private val speechWatchdog: Runnable = object : Runnable {
        override fun run() {
            // With sound naming off the recogniser holds the microphone outright, so there is
            // no shared mic to hand back (micWithRecognizer is false) — but a recogniser that
            // never reports back is still stuck and must be cancelled and retried.
            if (!micWithRecognizer && !(VasanthiState.listening && VasanthiState.voiceEnabled)) return
            speech?.cancelAttempt()
            if (micWithRecognizer) resumeMic()
            handler.postDelayed(speechTick, SPEECH_GAP_MS)
        }
    }

    private fun onSpeechAttemptFinished() {
        handler.removeCallbacks(speechWatchdog)
        val wasHeld = micWithRecognizer
        if (wasHeld) resumeMic()
        if (!VasanthiState.listening || !VasanthiState.voiceEnabled) return
        // Ask less often when it keeps failing for the same reason, so a phone with no network is
        // not retrying every few seconds all day. With sound naming off there is nothing to give
        // back, so the next attempt starts at once — unless it keeps failing, in which case the
        // error backoff still applies (backoffMs() is 0 while attempts succeed or stay silent).
        val gap = if (VasanthiState.soundEnabled) {
            SPEECH_GAP_MS + (speech?.backoffMs() ?: 0L)
        } else {
            speech?.backoffMs() ?: 0L
        }
        handler.postDelayed(speechTick, gap)
    }

    private fun scheduleSpeechAttempt() {
        handler.removeCallbacks(speechTick)
        handler.removeCallbacks(speechWatchdog)
        handler.postDelayed(speechTick, FIRST_SPEECH_DELAY_MS)
    }

    /**
     * The line under the two switches: what recognition is doing, and what it costs.
     *
     * Three things are said rather than left to be discovered. Audio goes to Google, so that is
     * stated outright. Phone sounds are paused while recognition runs, because the recogniser beeps
     * on every session it starts and stopping that beep is what the owner asked for. And when
     * recognition is failing the reason is named, because no network and a held microphone need
     * different fixes.
     */
    private fun modeNote(): String {
        val base = if (VasanthiState.voiceEnabled) {
            tr(
                "Google-இல் அறிதல். ஒலி இணையம் வழியாகச் செல்கிறது.",
                "Recognised by Google. Audio is sent over the internet.",
            )
        } else {
            tr("பேச்சு அறிதல் நிறுத்தப்பட்டுள்ளது.", "Speech recognition is off.")
        }
        return base + recognitionProblemNote(VasanthiState.problem)
    }

    private fun stopEverything() {
        handler.removeCallbacks(refresher)
        stopListening()
        speech?.release()
        speech = null
        classifier?.close()
        classifier = null
        removePanel()
        removeBubble()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    /**
     * Reads the microphone, feeds the level meter, and hands whole windows to the classifier.
     *
     * The classifier needs exactly WINDOW_SAMPLES samples, but a read returns whatever has
     * arrived, so what arrives is accumulated and only a full window is classified. Without that
     * accumulation a device that returns short reads would never classify anything at all, and the
     * app would silently do nothing on exactly that hardware.
     */
    private fun startCapture() {
        // The recogniser owns the microphone while it is listening. Opening here as well would
        // fail the very next attempt it makes.
        if (micWithRecognizer) return
        if (androidx.core.content.ContextCompat.checkSelfPermission(this, android.Manifest.permission.RECORD_AUDIO)
            != android.content.pm.PackageManager.PERMISSION_GRANTED) return
        val minBuffer = AudioRecord.getMinBufferSize(
            SoundClassifier.SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBuffer <= 0) return
        val bufferSize = maxOf(minBuffer, SoundClassifier.WINDOW_SAMPLES * 4)
        val record = try {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                SoundClassifier.SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize,
            )
        } catch (error: Exception) {
            return
        }
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            return
        }
        audioRecord = record
        runCatching { record.startRecording() }

        captureThread = Thread {
            val shorts = ShortArray(SoundClassifier.WINDOW_SAMPLES)
            while (!Thread.currentThread().isInterrupted) {
                val state = record.recordingState
                if (state != AudioRecord.RECORDSTATE_RECORDING) break
                val read = record.read(shorts, 0, shorts.size)
                if (read <= 0) continue
                val level = SoundMeter.levelOf(shorts, read)
                handler.post { VasanthiState.level = level }
                if (pendingCount + read < SoundClassifier.WINDOW_SAMPLES) {
                    for (i in 0 until read) pending[pendingCount + i] = shorts[i] / 32768f
                    pendingCount += read
                    continue
                }
                // Top up the window, classify it, then keep the remainder for the next one.
                val take = SoundClassifier.WINDOW_SAMPLES - pendingCount
                for (i in 0 until take) pending[pendingCount + i] = shorts[i] / 32768f
                val window = pending.copyOf()
                // A window this quiet is reported as silence without a model run; see SoundGate.
                val scores = if (SoundGate.shouldClassify(SoundMeter.levelOf(window))) {
                    classifier?.classify(window).orEmpty()
                } else {
                    listOfNotNull(SoundGate.silenceScore())
                }
                scores.firstOrNull()?.let { sound -> handler.post { VasanthiState.recordSound(sound) } }
                val leftover = read - take
                if (leftover > 0) {
                    for (i in 0 until leftover) pending[i] = shorts[take + i] / 32768f
                }
                pendingCount = leftover
            }
        }.apply { start() }
    }

    // ---------------------------------------------------------------- panel refresh

    private val refresher = object : Runnable {
        override fun run() {
            // A panel that cannot be drawn must not take the process down with it. This runs four
            // times a second for as long as the app is open, which is a lot of chances.
            runCatching { refreshPanel() }
            handler.postDelayed(this, REFRESH_MS)
        }
    }

    private fun refreshPanel() {
        val views = panelViews ?: return

        // The whole room block is hidden unless sound naming is on, which it is not by default.
        // The owner's complaint was that the panel was mostly things he did not ask for, and the
        // sound name, its confidence bar, the loudness bar and the loudness word are four things
        // he did not ask for. Speech is what he asked for, so it leads and these follow it.
        val roomVisibility = if (VasanthiState.soundEnabled) View.VISIBLE else View.GONE
        views.nowLabel.visibility = roomVisibility
        views.sound.visibility = roomVisibility
        views.confidence.visibility = roomVisibility
        views.confidenceNote.visibility = roomVisibility
        views.levelLabel.visibility = roomVisibility
        views.level.visibility = roomVisibility
        views.levelNote.visibility = roomVisibility

        val sound = VasanthiState.currentSound
        val silence = sound?.englishLabel == SoundGate.SILENCE_LABEL
        views.sound.text = sound?.let { cuedSoundText(it) } ?: getString(R.string.nothing_heard_yet)
        views.confidence.progress = if (silence) 0 else ((sound?.confidence ?: 0f) * 100f).roundToInt()
        // A measured quiet has no percentage to show; the loudness word under it already says it.
        views.confidenceNote.text = when {
            sound == null -> ""
            silence -> tr("மிக அமைதி", "very quiet")
            else -> tr("நம்பகத்தன்மை", "confidence") + " " + percent(sound.confidence) + "%"
        }

        val level = VasanthiState.level
        views.level.progress = (level * 100f).roundToInt()
        val (ta, en) = SoundMeter.describe(level)
        views.levelNote.text = tr(ta, en)

        val speech = VasanthiState.liveSpeech
        views.speech.text = if (VasanthiState.voiceEnabled) {
            speech.ifEmpty { getString(R.string.nothing_said_yet) }
        } else {
            tr("பேச்சு அறிதல் நிறுத்தப்பட்டுள்ளது", "Speech recognition is off")
        }
        views.speechScroll.post { views.speechScroll.fullScroll(View.FOCUS_DOWN) }

        // The two switches, each saying plainly which way it is. Tamil only: this panel is read by
        // someone who reads Tamil, and an English word on it is a word she does not have.
        views.soundToggle.text = tr("ஒலி", "Sound") + " · " +
            if (VasanthiState.soundEnabled) tr("ஆன்", "on") else tr("ஆஃப்", "off")
        views.voiceToggle.text = tr("பேச்சு", "Speech") + " · " +
            if (VasanthiState.voiceEnabled) tr("ஆன்", "on") else tr("ஆஃப்", "off")

        views.mode.text = modeNote()

        handleUrgent()
    }

    /** "🐕 நாய்" — the picture drawn large in front of the name, so it is read before the word. */
    private fun cuedSoundText(sound: SoundScore): CharSequence {
        val cue = SoundCue.emojiFor(sound.englishLabel)
        if (cue.isEmpty()) return sound.tamilLabel
        val text = "$cue ${sound.tamilLabel}"
        return SpannableString(text).apply {
            setSpan(RelativeSizeSpan(1.7f), 0, cue.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    /** Vibrates once per urgent sound, because she may not be looking at the screen. */
    private fun handleUrgent() {
        val at = VasanthiState.urgentAt
        if (at <= lastUrgentHandled) return
        lastUrgentHandled = at
        val device = vibrator ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                device.vibrate(
                    VibrationEffect.createOneShot(URGENT_BUZZ_MS, VibrationEffect.DEFAULT_AMPLITUDE),
                )
            } else {
                @Suppress("DEPRECATION")
                device.vibrate(URGENT_BUZZ_MS)
            }
        }
    }

    private fun percent(value: Float): String = ((value * 100f).roundToInt()).toString()

    private fun resolveVibrator(): Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Vibrator::class.java)
        }

    companion object {
        private const val CHANNEL_ID = "vasanthi_listening"
        private const val NOTIFICATION_ID = 4701
        private const val ACTION_STOP = "com.universalrp.vasanthi.STOP"
        private const val ACTION_TOGGLE = "com.universalrp.vasanthi.TOGGLE"
        private const val ACTION_APPLY = "com.universalrp.vasanthi.APPLY"
        private const val BUBBLE_START_Y = 220
        private const val REFRESH_MS = 200L
        private const val URGENT_BUZZ_MS = 220L
        private const val TAP_SLOP = 12f

        /**
         * How long the classifier keeps the microphone between recognition attempts.
         *
         * Long enough for several windows of sound naming, because that is the job the app is
         * really for, and short enough that a sentence spoken in the gap is not missed for long.
         */
        private const val SPEECH_GAP_MS = 4_000L

        /**
         * The longest one recognition attempt may hold the microphone.
         *
         * The platform is not obliged to report back, so this is the backstop that guarantees
         * sound naming resumes. It has to be generous, because the recogniser needs time to
         * initialise before it can hear anything.
         */
        private const val SPEECH_MAX_MS = 12_000L

        /** Let the classifier settle before the recogniser's first turn. */
        private const val FIRST_SPEECH_DELAY_MS = 1_200L

        /**
         * How long to wait for the microphone reader to leave before releasing the AudioRecord.
         *
         * Bounded, because this is on the main thread and happens several times a minute. stop()
         * has already unblocked any read in flight, so the only thing being waited for is the tail
         * of one classification pass.
         */
        private const val READER_JOIN_MS = 150L

        fun start(context: Context) {
            val intent = Intent(context, FloatingService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.startService(
                Intent(context, FloatingService::class.java).setAction(ACTION_STOP),
            )
        }

        /** Turns listening on or off without ending the service or its notification. */
        fun toggle(context: Context) {
            // Foreground-service start on API 26+ so a toggle fired from the notification
            // while the app is in the background does not throw IllegalStateException;
            // ContextCompat falls back to a plain startService before that.
            ContextCompat.startForegroundService(
                context,
                Intent(context, FloatingService::class.java).setAction(ACTION_TOGGLE),
            )
        }

        /**
         * Tells a running service that a main-screen switch changed.
         *
         * Sent only while listening or visible, when the service is already foreground, so a
         * plain startService to the existing instance is safe and cannot be rejected.
         */
        fun applySettings(context: Context) {
            if (VasanthiState.listening || VasanthiState.overlayVisible) {
                context.startService(
                    Intent(context, FloatingService::class.java).setAction(ACTION_APPLY),
                )
            }
        }
    }
}
