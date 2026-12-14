package com.universalrp.tvguard.web

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.ImageView

/**
 * The arrow that the browser touch pad moves across the TV. It only draws: it takes no touches and
 * no focus, and a click is sent separately as an input command at the arrow's tip. It needs
 * "Display over other apps", and it leaves the screen a few seconds after the last movement.
 */
internal object PointerOverlay {
    private const val IDLE_MS = 6_000L

    /** Where the pointer now is, and the screen height a scroll is measured against. */
    data class Moved(val at: HubRemote.Point, val screenHeight: Int)

    private val main by lazy { Handler(Looper.getMainLooper()) }
    private val lock = Any()
    private var position: HubRemote.Point? = null
    @Volatile private var used = false

    // Touched on the main thread only.
    private var view: View? = null
    private var params: WindowManager.LayoutParams? = null
    private val hideTask = Runnable { removeView() }

    private fun screen(context: Context): HubRemote.Point {
        val metrics = DisplayMetrics()
        val manager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        // The size `input tap` measures in: the whole display, bars included.
        @Suppress("DEPRECATION")
        manager.defaultDisplay.getRealMetrics(metrics)
        return HubRemote.Point(metrics.widthPixels, metrics.heightPixels)
    }

    /** Moves and shows the pointer. Null: this TV has not allowed TV Guard to draw over other apps. */
    fun move(context: Context, dx: Int, dy: Int): Moved? {
        val app = context.applicationContext
        val size = try {
            if (!Settings.canDrawOverlays(app)) return null
            screen(app)
        } catch (_: Exception) {
            return null
        }
        if (size.x <= 0 || size.y <= 0) return null
        val next = synchronized(lock) {
            val current = position ?: HubRemote.Point(size.x / 2, size.y / 2)
            HubRemote.movePointer(current, dx, dy, size.x, size.y).also { position = it }
        }
        used = true
        main.post { show(app, next) }
        return Moved(next, size.y)
    }

    /** Takes the pointer off the screen, for when the remote or the hub is switched off. */
    fun hide() {
        if (!used) return
        main.post {
            main.removeCallbacks(hideTask)
            removeView()
        }
    }

    private fun show(context: Context, at: HubRemote.Point) {
        main.removeCallbacks(hideTask)
        main.postDelayed(hideTask, IDLE_MS)
        val manager = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return
        try {
            val existing = view
            val layout = params
            if (existing != null && layout != null) {
                layout.x = at.x + 1
                layout.y = at.y + 1
                manager.updateViewLayout(existing, layout)
                return
            }
            val size = (28 * context.resources.displayMetrics.density).toInt().coerceAtLeast(24)
            val created = WindowManager.LayoutParams(
                size, size,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            )
            created.gravity = Gravity.TOP or Gravity.START
            // One pixel below and right of the tip: the click lands beside this window, not through
            // it, because Android 12 and later refuse touches that pass through another app's overlay.
            created.x = at.x + 1
            created.y = at.y + 1
            val arrow = ImageView(context)
            arrow.setImageBitmap(arrowBitmap(size))
            manager.addView(arrow, created)
            view = arrow
            params = created
        } catch (_: Exception) {
            // The permission was withdrawn between the check and the drawing.
            view = null
            params = null
        }
    }

    private fun removeView() {
        val existing = view ?: return
        view = null
        params = null
        try {
            (existing.context.getSystemService(Context.WINDOW_SERVICE) as WindowManager).removeView(existing)
        } catch (_: Exception) {
            // Already detached.
        }
    }

    /** A white arrow with a dark edge, readable on any picture. Its tip is the top-left corner. */
    private fun arrowBitmap(size: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val s = size.toFloat()
        val shape = Path().apply {
            moveTo(s * 0.04f, s * 0.04f)
            lineTo(s * 0.04f, s * 0.80f)
            lineTo(s * 0.25f, s * 0.62f)
            lineTo(s * 0.40f, s * 0.95f)
            lineTo(s * 0.53f, s * 0.89f)
            lineTo(s * 0.38f, s * 0.57f)
            lineTo(s * 0.66f, s * 0.57f)
            close()
        }
        val canvas = Canvas(bitmap)
        canvas.drawPath(shape, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.FILL })
        canvas.drawPath(shape, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
            strokeWidth = s / 14f
        })
        return bitmap
    }
}
