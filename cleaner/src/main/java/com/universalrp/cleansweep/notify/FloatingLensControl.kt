package com.universalrp.cleansweep.notify

import android.content.Context
import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import com.universalrp.cleansweep.data.Lang
import kotlin.math.abs

/**
 * The floating magnifier lens: one round handle, drawn by this object, and one magnified window drawn
 * by [LensProjectionService] above it.
 *
 * It is standalone by construction — its own keys in the same preference file, its own window, no
 * shared state with [StatusPill] or [FloatingVolumeControl] beyond the size of a finger. Turning the
 * volume button off leaves the lens alone and vice versa; neither one is a feature of the other.
 *
 * What the handle does:
 *  - tap: open the lens. The first tap asks for the screen-capture consent, because that is the only
 *    permission the lens needs, and it is asked for at the moment it is needed rather than at install;
 *  - drag: move it. The lens follows the handle, always above it, which is what "magnify what I am
 *    pointing at" means on a phone;
 *  - while the lens is open, a small row appears under the handle: 2× / 3× / 4× and a close button.
 *    Close stops the capture, the virtual display and the foreground service; it does not switch the
 *    feature off for next time.
 *
 * There is no Accessibility Service anywhere in this design. The lens is an overlay plus a
 * MediaProjection capture, and it cannot read, store, upload or transform what it magnifies — the
 * pixels go from the display into a bitmap in this process and back to the screen.
 */
object FloatingLensControl {
    const val PREFS = "cleansweep_state"
    const val KEY_ENABLED = "floating_lens_button"
    const val KEY_ZOOM = "floating_lens_zoom"

    private const val KEY_RIGHT = "floating_lens_right"
    private const val KEY_BOTTOM = "floating_lens_bottom"

    /**
     * The handle window's width, in dp. Explicit rather than WRAP_CONTENT on purpose: `params.width`
     * is what every on-screen clamp reads, and with wrap_content it is still zero during the first
     * layout pass — so the handle could be parked half off the edge of the screen. Wide enough for the
     * zoom row, and the circle sits centred inside it.
     */
    private const val WINDOW_WIDTH_DP = 176
    private const val CONTROLS_HEIGHT_DP = 34

    private const val IDLE_ALPHA = 0.34f
    private const val ACTIVE_ALPHA = 1f
    private const val IDLE_DELAY_MS = 2_800L

    private val main = Handler(Looper.getMainLooper())
    @Volatile private var container: LinearLayout? = null
    @Volatile private var handle: ImageView? = null
    @Volatile private var controls: LinearLayout? = null
    @Volatile private var manager: WindowManager? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var fadeTask: Runnable? = null

    fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun enabled(context: Context): Boolean = prefs(context).getBoolean(KEY_ENABLED, false)

    fun canDraw(context: Context): Boolean = try {
        Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(context)
    } catch (_: Exception) {
        false
    }

    fun zoom(context: Context): Float =
        LensGeometry.sanitizeZoom(prefs(context).getFloat(KEY_ZOOM, LensGeometry.DEFAULT_ZOOM))

    fun setZoom(context: Context, zoom: Float) {
        prefs(context).edit().putFloat(KEY_ZOOM, zoom).apply()
        LensProjectionService.setZoom(context, zoom)
    }

    /**
     * Called by [BootReceiver], by the settings switch and by the boot-time overlay sync. Enabled and
     * allowed to draw means the handle appears; anything else means the overlay and the capture both
     * go away, so switching the feature off in Settings stops the service as well as the button.
     */
    fun sync(context: Context, enabled: Boolean = enabled(context)) {
        prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
        if (!enabled || !canDraw(context)) {
            LensProjectionService.stop(context)
            remove()
            return
        }
        val app = context.applicationContext
        main.post {
            val current = container
            val currentManager = manager
            val currentParams = layoutParams
            if (current != null && currentManager != null && currentParams != null) {
                runCatching {
                    placeAtSavedCorner(app, currentManager, currentParams)
                    currentManager.updateViewLayout(current, currentParams)
                }.onFailure { removeCurrent() }
                return@post
            }
            attach(app)
        }
    }

    private fun attach(context: Context) {
        val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return
        val circle = ImageView(context).apply {
            setImageResource(android.R.drawable.ic_menu_search)
            imageTintList = ColorStateList.valueOf(Color.WHITE)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0xEE7C3AED.toInt())
                setStroke(dp(context, 1), 0xFFFFFFFF.toInt())
            }
            contentDescription = Lang.forContext(context, "Tap to open the magnifier lens; drag to move it")
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(0, 0, 0, 0)
            val size = dp(context, LensGeometry.HANDLE_DP)
            layoutParams = LinearLayout.LayoutParams(size, size)
            setOnClickListener { toggleLens(context) }
        }
        val row = buildControls(context)
        val shell = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            addView(circle)
            addView(row)
            elevation = dp(context, 6).toFloat()
        }
        val params = WindowManager.LayoutParams(
            dp(context, WINDOW_WIDTH_DP),
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.TOP or Gravity.LEFT }

        installDragBehavior(shell, circle, context, windowManager, params)
        placeAtSavedCorner(context, windowManager, params)
        try {
            windowManager.addView(shell, params)
            container = shell
            handle = circle
            controls = row
            manager = windowManager
            layoutParams = params
            scheduleFade()
            reportPosition(context, windowManager, params)
        } catch (_: Exception) {
            // Permission can be revoked or denied between the check and addView.
            container = null; handle = null; controls = null; manager = null; layoutParams = null
        }
    }

    /** The 2× / 3× / 4× and close row. Hidden until the lens is actually open. */
    private fun buildControls(context: Context): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        visibility = View.GONE
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(context, 14).toFloat()
            setColor(0xEE1E1B4B.toInt())
            setStroke(dp(context, 1), 0x66FFFFFF)
        }
        setPadding(dp(context, 4), dp(context, 2), dp(context, 4), dp(context, 2))
        LensGeometry.ZOOM_LEVELS.forEach { level ->
            val label = "${level.toInt()}×"
            addView(Button(context).apply {
                text = label
                isAllCaps = false
                setTextColor(Color.WHITE)
                setBackgroundColor(Color.TRANSPARENT)
                setStateListAnimator(null)
                minWidth = dp(context, 40)
                minHeight = dp(context, 32)
                minimumWidth = dp(context, 40)
                minimumHeight = dp(context, 32)
                setContentPadding(dp(context, 4), 0, dp(context, 4), 0)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                contentDescription = Lang.forContext(context, "Magnify $label")
                setOnClickListener {
                    // setZoom persists it and pushes it to the service; only the highlight is local.
                    setZoom(context, level)
                    paintZoomLevels(context)
                }
            })
        }
        addView(Button(context).apply {
            text = "×"
            isAllCaps = false
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.TRANSPARENT)
            setStateListAnimator(null)
            minWidth = dp(context, 34)
            minHeight = dp(context, 32)
            minimumWidth = dp(context, 34)
            minimumHeight = dp(context, 32)
            setContentPadding(dp(context, 4), 0, dp(context, 4), 0)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            contentDescription = Lang.forContext(context, "Close the magnifier lens")
            setOnClickListener { closeLens(context) }
        })
    }

    private fun paintZoomLevels(context: Context) {
        val row = controls ?: return
        val current = zoom(context)
        val last = row.childCount - 1
        for (index in 0 until last) {
            val button = row.getChildAt(index) as? Button ?: continue
            val level = LensGeometry.ZOOM_LEVELS.getOrNull(index) ?: continue
            button.setTextColor(if (LensGeometry.isLevel(current, level)) 0xFFC4B5FD.toInt() else Color.WHITE)
        }
    }

    private fun toggleLens(context: Context) {
        reveal()
        if (LensProjectionService.isRunning()) {
            if (!LensProjectionService.toggle(context)) showControls(context, false)
        } else {
            // No consent yet: ask for the one permission, and the lens opens when it is granted.
            com.universalrp.cleansweep.ui.LensPermissionActivity.start(context)
        }
    }

    private fun closeLens(context: Context) {
        LensProjectionService.stop(context)
        showControls(context, false)
        scheduleFade()
    }

    internal fun showControls(context: Context, open: Boolean) {
        main.post {
            val row = controls ?: return@post
            row.visibility = if (open) View.VISIBLE else View.GONE
            val params = layoutParams ?: return@post
            val windowManager = manager ?: return@post
            // The row grows downwards, so keep the whole window on screen when it appears.
            val size = displaySize(context, windowManager)
            params.y = params.y.coerceIn(0, max0(size.y - windowHeight(context, open)))
            runCatching { windowManager.updateViewLayout(container, params) }
            if (open) paintZoomLevels(context)
            reportPosition(context, windowManager, params)
        }
    }

    private fun max0(value: Int) = if (value < 0) 0 else value

    /** The circle, plus the zoom row while the lens is open. */
    private fun windowHeight(context: Context, open: Boolean): Int =
        dp(context, LensGeometry.HANDLE_DP) + if (open) dp(context, CONTROLS_HEIGHT_DP) else 0

    /** Where the handle is, so the lens can sit above it and follow it while it is dragged. */
    internal fun reportPosition(context: Context, windowManager: WindowManager, params: WindowManager.LayoutParams) {
        val width = dp(context, WINDOW_WIDTH_DP)
        val height = windowHeight(context, controls?.visibility == View.VISIBLE)
        val centreX = params.x + width / 2
        val bottom = params.y + height
        val size = displaySize(context, windowManager)
        LensProjectionService.move(
            context,
            fingerX = centreX.coerceIn(0, size.x),
            fingerY = bottom.coerceIn(0, size.y),
            lensWidthPx = dp(context, LensGeometry.LENS_WIDTH_DP),
            lensHeightPx = dp(context, LensGeometry.LENS_HEIGHT_DP),
            gapPx = dp(context, LensGeometry.FINGER_GAP_DP),
            screenWidthPx = size.x,
            screenHeightPx = size.y,
        )
    }

    private fun installDragBehavior(
        shell: LinearLayout,
        circle: View,
        context: Context,
        windowManager: WindowManager,
        params: WindowManager.LayoutParams,
    ) {
        val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
        var downX = 0f
        var downY = 0f
        var originX = 0
        var originY = 0
        var dragged = false
        shell.setOnTouchListener { target, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    originX = params.x
                    originY = params.y
                    dragged = false
                    circle.isPressed = true
                    reveal()
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    if (!dragged && (abs(dx) > touchSlop || abs(dy) > touchSlop)) dragged = true
                    if (dragged) {
                        val size = displaySize(context, windowManager)
                        params.x = (originX + dx.toInt()).coerceIn(0, max0(size.x - params.width))
                        params.y = (originY + dy.toInt()).coerceIn(0, max0(size.y - windowHeight(context, controls?.visibility == View.VISIBLE)))

                        runCatching { windowManager.updateViewLayout(target, params) }
                        reportPosition(context, windowManager, params)
                    }
                    true
                }

                MotionEvent.ACTION_UP -> {
                    circle.isPressed = false
                    if (dragged) {
                        snapToNearestCorner(context, windowManager, params)
                        persistCorner(context, params, windowManager)
                    } else {
                        circle.performClick()
                    }
                    scheduleFade()
                    true
                }

                MotionEvent.ACTION_CANCEL -> {
                    circle.isPressed = false
                    if (dragged) {
                        snapToNearestCorner(context, windowManager, params)
                        persistCorner(context, params, windowManager)
                    }
                    scheduleFade()
                    true
                }

                else -> true
            }
        }
    }

    private fun placeAtSavedCorner(context: Context, windowManager: WindowManager, params: WindowManager.LayoutParams) {
        val prefs = prefs(context)
        placeAtCorner(context, windowManager, params, prefs.getBoolean(KEY_RIGHT, true), prefs.getBoolean(KEY_BOTTOM, true))
    }

    private fun snapToNearestCorner(context: Context, windowManager: WindowManager, params: WindowManager.LayoutParams) {
        val size = displaySize(context, windowManager)
        val right = params.x + params.width / 2 >= size.x / 2
        val bottom = params.y + dp(context, LensGeometry.HANDLE_DP) / 2 >= size.y / 2
        placeAtCorner(context, windowManager, params, right, bottom)
        container?.let { current -> runCatching { windowManager.updateViewLayout(current, params) } }
        reportPosition(context, windowManager, params)
    }

    private fun placeAtCorner(
        context: Context,
        windowManager: WindowManager,
        params: WindowManager.LayoutParams,
        right: Boolean,
        bottom: Boolean,
    ) {
        val size = displaySize(context, windowManager)
        val width = dp(context, WINDOW_WIDTH_DP)
        val horizontalMax = max0(size.x - width)
        val horizontalMargin = dp(context, 10).coerceAtMost(horizontalMax)
        val topMargin = dp(context, 58)
        val bottomMargin = dp(context, 76)
        val verticalMax = (size.y - dp(context, LensGeometry.HANDLE_DP) - bottomMargin).coerceAtLeast(topMargin)
        params.gravity = Gravity.TOP or Gravity.LEFT
        params.x = if (right) (horizontalMax - horizontalMargin).coerceAtLeast(0) else horizontalMargin
        params.y = if (bottom) verticalMax else topMargin.coerceAtMost(verticalMax)
    }

    private fun persistCorner(context: Context, params: WindowManager.LayoutParams, windowManager: WindowManager) {
        val size = displaySize(context, windowManager)
        prefs(context).edit()
            .putBoolean(KEY_RIGHT, params.x + params.width / 2 >= size.x / 2)
            .putBoolean(KEY_BOTTOM, params.y + dp(context, LensGeometry.HANDLE_DP) / 2 >= size.y / 2)
            .apply()
    }

    private fun displaySize(context: Context, windowManager: WindowManager): Point = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.currentWindowMetrics.bounds
            Point(bounds.width(), bounds.height())
        } else {
            @Suppress("DEPRECATION")
            Point().also { windowManager.defaultDisplay.getRealSize(it) }
        }
    }.getOrElse {
        Point(context.resources.displayMetrics.widthPixels, context.resources.displayMetrics.heightPixels)
    }

    private fun reveal() {
        clearFade()
        handle?.animate()?.cancel()
        container?.alpha = ACTIVE_ALPHA
    }

    private fun scheduleFade() {
        clearFade()
        val task = Runnable {
            if (container != null && !LensProjectionService.isRunning()) {
                container?.animate()?.alpha(IDLE_ALPHA)?.setDuration(350L)?.start()
            }
        }
        fadeTask = task
        main.postDelayed(task, IDLE_DELAY_MS)
    }

    private fun clearFade() {
        fadeTask?.let { main.removeCallbacks(it) }
        fadeTask = null
    }

    fun remove() {
        main.post { removeCurrent() }
    }

    private fun removeCurrent() {
        clearFade()
        val current = container
        try {
            if (current != null) manager?.removeView(current)
        } catch (_: Exception) {
            // The window may already have been removed by Android.
        } finally {
            current?.animate()?.cancel()
            container = null
            handle = null
            controls = null
            manager = null
            layoutParams = null
        }
    }

    private fun dp(context: Context, value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt().coerceAtLeast(1)
}
