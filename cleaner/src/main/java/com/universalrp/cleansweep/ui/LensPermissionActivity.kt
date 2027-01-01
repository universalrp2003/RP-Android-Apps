package com.universalrp.cleansweep.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import com.universalrp.cleansweep.notify.FloatingLensControl
import com.universalrp.cleansweep.notify.LensProjectionService

/**
 * The one screen the floating magnifier lens adds to the app: an invisible trampoline that asks Android
 * for permission to capture the screen, then finishes.
 *
 * It has to be an [Activity] rather than a call from the service, for two reasons Android insists on.
 * The capture consent dialog can only be started from a visible context, and a `mediaProjection`
 * foreground service may only be started while the app is in the foreground — so the handoff happens
 * here, in the result callback, before [finish].
 *
 * The activity holds no window of its own and never stays in Recents. It requests consent per session:
 * Android 14+ treats a saved result as spent, and a lens that quietly kept capturing between sessions
 * is the opposite of what this feature promises.
 */
class LensPermissionActivity : ComponentActivity() {
    private var launcher: ActivityResultLauncher<Intent>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
        if (manager == null) {
            abandon()
            return
        }
        // Registered before launch, as Android requires, and the contract is the plain
        // start-for-result one: createScreenCaptureIntent() is an intent, not a permission request.
        val registered = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == Activity.RESULT_OK && result.data != null) {
                LensProjectionService.open(this, result.resultCode, result.data, FloatingLensControl.zoom(this))
            } else {
                // Denied: the handle stays, the lens does not open, and nothing was captured.
                FloatingLensControl.showControls(this, false)
            }
            finish()
        }
        launcher = registered
        val consent = runCatching { manager.createScreenCaptureIntent() }.getOrNull()
        if (consent == null) {
            abandon()
            return
        }
        // A device with no capture service, or a profile that forbids it, fails here rather than
        // leaving a transparent activity stacked under the user's app.
        runCatching { registered.launch(consent) }.onFailure { abandon() }
    }

    override fun onDestroy() {
        launcher = null
        super.onDestroy()
    }

    private fun abandon() {
        FloatingLensControl.showControls(this, false)
        finish()
    }

    companion object {
        /** Opened from the overlay handle, so it needs NEW_TASK: the caller is not an activity. */
        fun start(context: Context) {
            runCatching {
                context.startActivity(
                    Intent(context.applicationContext, LensPermissionActivity::class.java)
                        .addFlags(
                            Intent.FLAG_ACTIVITY_NEW_TASK or
                                Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS or
                                Intent.FLAG_ACTIVITY_NO_ANIMATION or
                                Intent.FLAG_ACTIVITY_CLEAR_TOP,
                        ),
                )
            }
        }
    }
}
