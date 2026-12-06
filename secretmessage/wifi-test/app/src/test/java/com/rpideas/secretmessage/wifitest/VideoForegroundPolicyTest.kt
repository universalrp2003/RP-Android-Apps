package com.rpideas.secretmessage.wifitest

import org.junit.Assert.*
import org.junit.Test

class VideoForegroundPolicyTest {
    @Test fun unansweredPermissionPromptNeverAuthorizesCapture() {
        val ringing = VideoInvitation.Phase.RINGING_IN
        assertTrue(VideoForegroundPolicy.canSignal(false, true, ringing, false, true, false))
        assertFalse(VideoForegroundPolicy.canCapture(false, true, true, false, true))
        assertFalse(VideoForegroundPolicy.canSignal(false, true, VideoInvitation.Phase.ACCEPTED, true, true, false))
        assertTrue(VideoForegroundPolicy.canSignal(false, false, ringing, false, true, false))
        assertTrue(VideoForegroundPolicy.canSignal(false, false, VideoInvitation.Phase.IDLE, false, true, false))
        assertTrue(VideoForegroundPolicy.canSignal(false, false, VideoInvitation.Phase.AWAITING_INVITE, false, true, false))
        assertFalse(VideoForegroundPolicy.canSignal(false, false, VideoInvitation.Phase.PROBING, true, true, false))
        assertFalse(VideoForegroundPolicy.canSignal(false, false, ringing, true, false, false))
    }
    @Test fun captureRequiresResumedBothPermissionsFeatureAndCurrentSession() {
        assertTrue(VideoForegroundPolicy.canCapture(true, true, true, false, true))
        assertFalse(VideoForegroundPolicy.canCapture(false, true, true, false, true))
        assertFalse(VideoForegroundPolicy.canCapture(true, false, true, false, true))
        assertFalse(VideoForegroundPolicy.canCapture(true, true, false, false, true))
        assertFalse(VideoForegroundPolicy.canCapture(true, true, true, true, true))
        assertFalse(VideoForegroundPolicy.canCapture(true, true, true, false, false))
        assertFalse(VideoForegroundPolicy.canSignal(true, false, VideoInvitation.Phase.ACCEPTED, false, true, false))
        assertFalse(VideoForegroundPolicy.canSignal(true, true, ringing(), true, false, false))
    }
    private fun ringing() = VideoInvitation.Phase.RINGING_IN
}
