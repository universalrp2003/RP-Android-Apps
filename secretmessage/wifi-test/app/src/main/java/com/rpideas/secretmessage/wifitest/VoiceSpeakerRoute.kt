package com.rpideas.secretmessage.wifitest

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build

/** An explicit, call-scoped speaker request. Android remains responsible for normal routing. */
internal class VoiceSpeakerRoute(private val backend: Backend) : AutoCloseable {
    interface Backend { fun enable(): Boolean; fun release() }
    var requested: Boolean = false
        private set
    fun setSpeaker(enabled: Boolean): Boolean {
        if (enabled == requested) return true
        if (enabled) {
            if (!backend.enable()) return false
            requested = true
        } else {
            backend.release()
            requested = false
        }
        return true
    }
    override fun close() { if (requested) { backend.release(); requested = false } }
}

/** No Bluetooth permissions or forced Bluetooth route. Only override on an explicit tap. */
internal class AndroidVoiceSpeakerRoute(context: Context) : VoiceSpeakerRoute.Backend {
    private val audio = context.applicationContext.getSystemService(AudioManager::class.java)
    private var oldMode: Int? = null
    private var oldSpeaker = false
    private var speakerId: Int? = null

    @Suppress("DEPRECATION")
    override fun enable(): Boolean {
        val manager = audio ?: return false
        return try {
            val mode = manager.mode
            val wasSpeaker = manager.isSpeakerphoneOn
            val device = if (Build.VERSION.SDK_INT >= 31)
                manager.availableCommunicationDevices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
            else null
            if (Build.VERSION.SDK_INT >= 31 && device == null) return false
            oldMode = mode
            oldSpeaker = wasSpeaker
            manager.mode = AudioManager.MODE_IN_COMMUNICATION
            val selected = if (Build.VERSION.SDK_INT >= 31) {
                speakerId = device!!.id
                manager.setCommunicationDevice(device)
            } else {
                manager.isSpeakerphoneOn = true
                manager.isSpeakerphoneOn
            }
            if (!selected) release()
            selected
        } catch (_: SecurityException) { release(); false }
          catch (_: IllegalStateException) { release(); false }
    }

    @Suppress("DEPRECATION")
    override fun release() {
        val manager = audio ?: return
        val previousMode = oldMode ?: return
        try {
            // If another app/device already changed the route, do not overwrite its choice.
            val stillOurs = if (Build.VERSION.SDK_INT >= 31) manager.communicationDevice?.id == speakerId
                else manager.isSpeakerphoneOn
            if (stillOurs) {
                if (Build.VERSION.SDK_INT >= 31) manager.clearCommunicationDevice()
                else manager.isSpeakerphoneOn = oldSpeaker
            }
            if (manager.mode == AudioManager.MODE_IN_COMMUNICATION) manager.mode = previousMode
        } catch (_: SecurityException) { }
          catch (_: IllegalStateException) { }
        finally { oldMode = null; speakerId = null }
    }
}
