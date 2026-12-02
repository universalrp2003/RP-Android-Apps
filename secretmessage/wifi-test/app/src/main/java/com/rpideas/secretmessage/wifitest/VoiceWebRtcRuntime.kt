package com.rpideas.secretmessage.wifitest

import android.content.Context
import org.webrtc.PeerConnectionFactory

/** Process-global WebRTC setup. Upstream forbids reinitializing while a factory is alive. */
internal object VoiceWebRtcRuntime {
    private var initialized = false

    @Synchronized fun initialize(context: Context) {
        if (initialized) return
        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(context.applicationContext).createInitializationOptions(),
        )
        initialized = true
    }
}
