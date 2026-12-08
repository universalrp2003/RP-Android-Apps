package com.rpideas.secretmessage.wifitest

import android.app.Application

/** Loads the persisted TURN switch before any Activity, receiver or call service uses it. */
internal class DirectTurnApp : Application() {
    override fun onCreate() {
        super.onCreate()
        DirectTurnSettings.initialize(this)
    }
}
