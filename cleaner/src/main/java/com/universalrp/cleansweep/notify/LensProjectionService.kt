package com.universalrp.cleansweep.notify

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.WindowManager
import android.widget.ImageView
import androidx.core.app.ServiceCompat
import com.universalrp.cleansweep.R
import com.universalrp.cleansweep.data.Lang
import java.nio.ByteBuffer

/**
 * The capture half of the floating magnifier lens.
 *
 * It is a foreground service of type `mediaProjection` for exactly one reason: Android only lets an
 * app see the screen while it says, in the shade, that it is doing so. The service holds the
 * [MediaProjection] the owner consented to on [com.universalrp.cleansweep.ui.LensPermissionActivity],
 * a [VirtualDisplay] backed by an [ImageReader], and one overlay window: a
 * [LensGeometry.LENS_WIDTH_DP] × [LensGeometry.LENS_HEIGHT_DP] bitmap of the region around the handle,
 * magnified by [zoom].
 *
 * Nothing else. The pixels are cropped into a bitmap inside this process and drawn back to the screen:
 * no file, no cache, no network, no accessibility service, no text recognition, and nothing that
 * outlives [onDestroy]. Closing the lens releases the virtual display, stops the projection, removes
 * the window and ends the foreground notification — a closed lens is not a lens that still captures.
 *
 * That is what makes the feature offerable at all: the same mechanism Android uses for screen
 * recording, scoped to a live magnifier, dropped the moment it is not wanted.
 */
class LensProjectionService : Service() {

    private val main = Handler(Looper.getMainLooper())

    /** Nearest neighbour, deliberately: a filtered upscale of sub-pixel text turns to grey mush. */
    private val nearestPaint = Paint().apply { isFilterBitmap = false }
    private var worker: HandlerThread? = null
    private var workerHandler: Handler? = null
    private var projection: MediaProjection? = null
    private var display: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private var lens: ImageView? = null
    private var lensParams: WindowManager.LayoutParams? = null
    private var windowManager: WindowManager? = null
    private var bitmap: Bitmap? = null
    private var cropBitmap: Bitmap? = null
    private var cropBytes: ByteArray? = null
    private var lastFrameMs = 0L

    @Volatile private var zoom = LensGeometry.DEFAULT_ZOOM
    @Volatile private var fingerX = 0
    @Volatile private var fingerY = 0
    @Volatile private var lensWidthPx = 0
    @Volatile private var lensHeightPx = 0
    @Volatile private var gapPx = 0
    @Volatile private var screenWidthPx = 0
    @Volatile private var screenHeightPx = 0
    @Volatile private var captureWidthPx = 0
    @Volatile private var captureHeightPx = 0

    private val callback = object : MediaProjection.Callback() {
        /** Android took the projection back — another recorder started, or the owner revoked it. */
        override fun onStop() {
            main.post { stopEverything() }
        }
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        running = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopEverything()
            return START_NOT_STICKY
        }
        // Android 14+: the notification must be up before the capture starts, and a mediaProjection
        // service may only be started from a visible context — which is the consent activity.
        startForegroundCompat(buildNotification())
        val extras = intent
        val code = extras?.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED) ?: Activity.RESULT_CANCELED
        val data = readResultData(extras)
        if (extras != null && extras.getBooleanExtra(EXTRA_SET_ZOOM, false)) {
            zoom = LensGeometry.sanitizeZoom(extras.getFloatExtra(EXTRA_ZOOM, zoom))
        }
        if (data == null || code != Activity.RESULT_OK) {
            stopEverything()
            return START_NOT_STICKY
        }
        FloatingLensControl.showControls(applicationContext, true)
        // A second consent is a new session: whatever the old one held is released first.
        if (projection != null) releaseCapture()
        startCapture(data, code)
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stopEverything()
        super.onDestroy()
    }

    private fun readResultData(intent: Intent?): Intent? {
        if (intent == null) return null
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(EXTRA_RESULT_DATA) as? Intent
        }
    }

    // ------------------------------------------------------------------ the lens window

    private fun ensureWindow() {
        if (lens != null) return
        val manager = getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return
        val view = ImageView(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                // Named receiver, not the implicit one: this line sits inside two nested apply blocks
                // (the ImageView's and this GradientDrawable's), and the density wanted is the device's.
                cornerRadius = 12 * this@LensProjectionService.resources.displayMetrics.density
                setColor(0xF00F172A.toInt())
                setStroke(1, 0x66FFFFFF)
            }
            scaleType = ImageView.ScaleType.FIT_XY
            contentDescription = Lang.forContext(this@LensProjectionService, "Magnified part of the screen")
        }
        val params = WindowManager.LayoutParams(
            lensWidthPx,
            lensHeightPx,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            // FLAG_NOT_TOUCHABLE is the important one. Touches fall straight through to the app
            // underneath, so the owner keeps scrolling and tapping while the lens is open; a lens that
            // swallows touches blocks the very text it exists to make readable.
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.TOP or Gravity.LEFT }
        windowManager = manager
        lens = view
        lensParams = params
        runCatching { manager.addView(view, params) }
            .onFailure { lens = null; lensParams = null; windowManager = null }
    }

    /**
     * Put the lens above the handle. The arithmetic is [LensGeometry]'s and is tested there; this only
     * hands it the current numbers, reallocates the bitmap when the lens size changed (which is what a
     * zoom change looks like from here), and moves the window.
     */
    private fun applyLayout() {
        val view = lens ?: return
        val params = lensParams ?: return
        if (lensWidthPx <= 0 || lensHeightPx <= 0 || screenWidthPx <= 0 || screenHeightPx <= 0) return
        if (params.width != lensWidthPx || params.height != lensHeightPx) {
            params.width = lensWidthPx
            params.height = lensHeightPx
            bitmap = Bitmap.createBitmap(lensWidthPx, lensHeightPx, Bitmap.Config.ARGB_8888)
        }
        if (bitmap == null) bitmap = Bitmap.createBitmap(lensWidthPx, lensHeightPx, Bitmap.Config.ARGB_8888)
        val screen = LensGeometry.Frame(screenWidthPx, screenHeightPx)
        params.x = LensGeometry.lensLeft(fingerX, lensWidthPx, screen)
        params.y = LensGeometry.lensTop(fingerY, lensHeightPx, gapPx, screen)
        runCatching { windowManager?.updateViewLayout(view, params) }
    }

    // ------------------------------------------------------------------ capture

    private fun startCapture(data: Intent, resultCode: Int) {
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager ?: run {
            stopEverything(); return
        }
        val granted = runCatching { manager.getMediaProjection(resultCode, data) }.getOrNull() ?: run {
            stopEverything(); return
        }
        val metrics = resources.displayMetrics
        val width = metrics.widthPixels
        val height = metrics.heightPixels
        if (width <= 0 || height <= 0) {
            runCatching { granted.stop() }
            stopEverything(); return
        }
        captureWidthPx = width
        captureHeightPx = height
        zoom = LensGeometry.sanitizeZoom(
            FloatingLensControl.prefs(applicationContext)
                .getFloat(FloatingLensControl.KEY_ZOOM, zoom),
        )
        if (lensWidthPx <= 0 || lensHeightPx <= 0) {
            lensWidthPx = LensGeometry.dpToPx(LensGeometry.LENS_WIDTH_DP, metrics.density)
            lensHeightPx = LensGeometry.dpToPx(LensGeometry.LENS_HEIGHT_DP, metrics.density)
            gapPx = LensGeometry.dpToPx(LensGeometry.FINGER_GAP_DP, metrics.density)
        }
        if (screenWidthPx <= 0) {
            screenWidthPx = width
            screenHeightPx = height
        }
        projection = granted
        val thread = HandlerThread("cleansweep-lens").also { it.start() }
        worker = thread
        workerHandler = Handler(thread.looper)
        runCatching { granted.registerCallback(callback, workerHandler ?: main) }
        bitmap = Bitmap.createBitmap(lensWidthPx, lensHeightPx, Bitmap.Config.ARGB_8888)
        val imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        reader = imageReader
        imageReader.setOnImageAvailableListener({ source ->
            val image = runCatching { source.acquireLatestImage() }.getOrNull() ?: return@setOnImageAvailableListener
            try {
                paint(image)
            } catch (_: Exception) {
                // One unreadable buffer is one skipped frame, not a dead lens.
            } finally {
                runCatching { image.close() }
            }
        }, workerHandler ?: main)
        ensureWindow()
        applyLayout()
        val created = runCatching {
            granted.createVirtualDisplay(
                "cleansweep-lens",
                width, height, metrics.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                imageReader.surface,
                null,
                workerHandler ?: main,
            )
        }.getOrNull()
        if (created == null) {
            stopEverything()
            return
        }
        display = created
        capturing = true
    }

    /**
     * Crop the region around the handle out of the captured frame and scale it into the lens bitmap.
     *
     * Runs on the lens thread, not the main thread: a full screen read at thirty frames a second is
     * exactly the kind of work that makes a phone stutter if it happens where the UI lives. Throttled
     * to about 33 ms because a magnifier is for reading, and copying only the cropped rows keeps the
     * per-frame work proportional to the lens rather than to the screen.
     *
     * Nearest neighbour on purpose. Smoothing an upscale of already-sub-pixel font rendering turns the
     * edges the owner is trying to read into grey mush.
     */
    private fun paint(image: Image) {
        val now = System.currentTimeMillis()
        if (now - lastFrameMs < 33L) return
        lastFrameMs = now
        val target = bitmap ?: return
        if (target.width != lensWidthPx || target.height != lensHeightPx) return
        val crop = LensGeometry.crop(
            fingerX, fingerY, lensWidthPx, lensHeightPx, zoom,
            LensGeometry.Frame(captureWidthPx, captureHeightPx),
        )
        val plane = image.planes.firstOrNull() ?: return
        if (plane.pixelStride != 4) return // an unexpected packing: keep the last good frame
        val planeBuffer = plane.buffer
        val rowStride = plane.rowStride
        val needed = crop.width * crop.height * 4
        // Reallocated only when the zoom changes, which is the only thing that changes the crop size.
        val bytes = cropBytes?.takeIf { it.size == needed } ?: ByteArray(needed).also { cropBytes = it }
        val small = cropBitmap?.takeIf { it.width == crop.width && it.height == crop.height }
            ?: Bitmap.createBitmap(crop.width, crop.height, Bitmap.Config.ARGB_8888).also { cropBitmap = it }
        val rowBytes = crop.width * 4
        // Row by row, straight out of the plane: the platform hands RGBA_8888 pixels in the order the
        // bitmap format already wants, so this is a copy, not a conversion. Nothing outside the crop is
        // ever read into the app's own memory.
        for (y in 0 until crop.height) {
            val sourceY = crop.y + y
            if (sourceY >= captureHeightPx) break
            val from = sourceY * rowStride + crop.x * 4
            if (from < 0 || from + rowBytes > planeBuffer.limit()) break
            planeBuffer.position(from)
            planeBuffer.get(bytes, y * rowBytes, rowBytes)
        }
        runCatching { small.copyPixelsFromBuffer(ByteBuffer.wrap(bytes)) }.onFailure { return }
        // One scaled blit, no filtering: nearest neighbour, so the edges of glyphs stay edges.
        runCatching {
            val canvas = Canvas(target)
            canvas.drawBitmap(small, null, Rect(0, 0, target.width, target.height), nearestPaint)
        }
        main.post { runCatching { lens?.invalidate() } }
    }

    // ------------------------------------------------------------------ lifecycle

    /** Stop the capture, the window and the notification, and tell the handle to drop its controls. */
    private fun stopEverything() {
        releaseCapture()
        FloatingLensControl.showControls(applicationContext, false)
        capturing = false
        running = false
        instance = null
        stopForegroundCompat()
        stopSelf()
    }

    private fun releaseCapture() {
        runCatching { reader?.setOnImageAvailableListener(null, null) }
        runCatching { reader?.close() }
        reader = null
        runCatching { display?.release() }
        display = null
        projection?.let { current ->
            runCatching { current.unregisterCallback(callback) }
            runCatching { current.stop() }
        }
        projection = null
        runCatching { worker?.quitSafely() }
        worker = null
        workerHandler = null
        runCatching { lens?.let { view -> windowManager?.removeView(view) } }
        lens = null
        lensParams = null
        windowManager = null
        bitmap = null
        cropBitmap = null
        cropBytes = null
    }

    private fun buildNotification(): Notification {
        val channelId = "cleansweep_lens"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            if (manager?.getNotificationChannel(channelId) == null) {
                manager.createNotificationChannel(
                    NotificationChannel(
                        channelId,
                        Lang.forContext(this, "Magnifier lens"),
                        NotificationManager.IMPORTANCE_LOW,
                    ).apply {
                        description = Lang.forContext(
                            this@LensProjectionService,
                            "Shown while the floating magnifier lens is open",
                        )
                    },
                )
            }
        }
        val stop = PendingIntent.getService(
            this,
            1,
            Intent(this, LensProjectionService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) Notification.Builder(this, channelId)
        else Notification.Builder(this)
        return builder
            .setContentTitle(Lang.forContext(this, "Magnifier lens is on"))
            .setContentText(Lang.forContext(this, "Live Guard can see the screen while this is running. Close the lens to stop."))
            .setSmallIcon(R.drawable.ic_stat_lens)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(android.R.drawable.ic_menu_close_clear_cancel, Lang.forContext(this, "Close"), stop).build())
            .build()
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun stopForegroundCompat() {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION") stopForeground(true)
            }
        }
    }

    companion object {
        const val EXTRA_RESULT_CODE = "lens_result_code"
        const val EXTRA_RESULT_DATA = "lens_result_data"
        const val EXTRA_SET_ZOOM = "lens_set_zoom"
        const val EXTRA_ZOOM = "lens_zoom"
        const val ACTION_STOP = "com.universalrp.cleansweep.action.LENS_STOP"
        private const val NOTIFICATION_ID = 4731

        @Volatile private var running = false
        @Volatile private var capturing = false
        @Volatile private var instance: LensProjectionService? = null

        /** True while the lens service is alive (consent given, window may or may not be up). */
        fun isRunning(): Boolean = running

        /** True only while the screen is actually being captured — what a switch has to reflect. */
        fun isCapturing(): Boolean = capturing

        /** Hand a fresh consent over to the service. Called only from the consent activity's result. */
        fun open(context: Context, resultCode: Int, data: Intent?, zoom: Float) {
            val app = context.applicationContext
            running = true
            val intent = Intent(app, LensProjectionService::class.java)
                .putExtra(EXTRA_RESULT_CODE, resultCode)
                .putExtra(EXTRA_RESULT_DATA, data)
                .putExtra(EXTRA_SET_ZOOM, true)
                .putExtra(EXTRA_ZOOM, zoom)
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) app.startForegroundService(intent) else app.startService(intent)
            }.onFailure { running = false }
        }

        /** The handle moved, or the lens opened: reposition it. Never touches the capture itself. */
        fun move(
            context: Context,
            fingerX: Int,
            fingerY: Int,
            lensWidthPx: Int,
            lensHeightPx: Int,
            gapPx: Int,
            screenWidthPx: Int,
            screenHeightPx: Int,
        ) {
            val service = instance ?: return
            service.fingerX = fingerX
            service.fingerY = fingerY
            service.lensWidthPx = lensWidthPx
            service.lensHeightPx = lensHeightPx
            service.gapPx = gapPx
            service.screenWidthPx = screenWidthPx
            service.screenHeightPx = screenHeightPx
            service.main.post { service.applyLayout() }
        }

        fun setZoom(context: Context, zoom: Float) {
            val service = instance ?: return
            service.zoom = LensGeometry.sanitizeZoom(zoom)
            service.main.post { service.applyLayout() }
        }

        /** Tapping the handle again closes the lens. False when there was nothing to close. */
        fun toggle(context: Context): Boolean {
            if (!running) return false
            stop(context)
            return true
        }

        fun stop(context: Context) {
            val app = context.applicationContext
            runCatching { app.stopService(Intent(app, LensProjectionService::class.java)) }
            // If the process never got the service up, the flags still have to come down.
            if (instance == null) {
                running = false
                capturing = false
                FloatingLensControl.showControls(app, false)
            }
        }
    }
}
