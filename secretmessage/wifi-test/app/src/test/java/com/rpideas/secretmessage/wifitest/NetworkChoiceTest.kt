package com.rpideas.secretmessage.wifitest

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Report 13's two pure pieces: the sentence that explains which network is in use, and the invite
 * found inside text shared from another app. Both are decided here, without Android, because both
 * are wording — and wording that claims the wrong thing is the bug the owner reported.
 */
class NetworkChoiceTest {

    private val wifi = NetworkChoice.Option("wlan0", "Wi-Fi", "192.168.10.100", isDefault = false)
    private val mobile = NetworkChoice.Option("rmnet_data1", "mobile data", "100.99.40.211", isDefault = true)

    @Test
    fun theNetworkCarryingTrafficIsNamedFirstAndTheOtherOneExplained() {
        val sentence = NetworkChoice.sentence(
            using = "mobile data",
            options = listOf(mobile, wifi),
            chat = null,
        )
        assertTrue(sentence.startsWith("Android is sending ordinary traffic over mobile data"))
        // The owner's confusion in one clause: why a second address is on the screen at all.
        assertTrue(sentence.contains("Wi-Fi (wlan0 · 192.168.10.100) is also up"))
        assertTrue(sentence.contains("No chat is open, so nothing has picked a network yet."))
    }

    @Test
    fun withNoChatTheSentenceDoesNotPretendTheChatMoved() {
        val sentence = NetworkChoice.sentence("Wi-Fi", listOf(wifi), null)
        assertFalse(sentence.contains("The open chat follows"))
        assertFalse(sentence.contains("does not move it"))
    }

    @Test
    fun aSameWifiChatSaysPlainlyThatItDoesNotMove() {
        val sentence = NetworkChoice.sentence(
            using = "mobile data",
            options = listOf(mobile, wifi),
            chat = NetworkChoice.ChatState(open = true, direct = true),
        )
        assertTrue(sentence.contains("does not move it"))
    }

    @Test
    fun aRelayChatSaysItFollowedTheSwitch() {
        val sentence = NetworkChoice.sentence(
            using = "mobile data",
            options = listOf(mobile),
            chat = NetworkChoice.ChatState(open = true, direct = false),
        )
        assertTrue(sentence.contains("moved with you"))
    }

    @Test
    fun oneOtherInterfaceReadsAsOneNotAsAQuestion() {
        val sentence = NetworkChoice.sentence("mobile data", listOf(mobile, wifi), null)
        assertTrue(sentence.contains(" is also up."))
        assertFalse(sentence.contains(" are also up."))
    }

    @Test
    fun twoOtherInterfacesReadAsTwo() {
        val third = NetworkChoice.Option("tun0", "a VPN", null, isDefault = false)
        val sentence = NetworkChoice.sentence("mobile data", listOf(mobile, wifi, third), null)
        assertTrue(sentence.contains(" are also up."))
    }

    @Test
    fun theTransportIsNamedFromTheInterfaceNameWhenCapabilitiesGoMissing() {
        // A phone reports the capabilities for its active network and sometimes nothing for the
        // rest; the name is still readable, so the screen still says something true.
        assertEquals("Wi-Fi", NetworkChoice.transport(null, "wlan0"))
        assertEquals("mobile data", NetworkChoice.transport(null, "rmnet_data1"))
        assertEquals("Ethernet", NetworkChoice.transport(null, "eth0"))
        assertNotNull(NetworkChoice.transport(null, "somethingelse"))
    }

    @Test
    fun aChatThatHasNotStartedHasNoPathToDescribe() {
        assertFalse(ConnectionFacts().hasChat())
        assertTrue(ConnectionFacts(sameWifi = true).hasChat())
        assertTrue(ConnectionFacts(relayConnectedMillis = 120L).hasChat())
        assertFalse(ConnectionFacts(relayEnded = "the relay refused").hasChat())
    }
}

/** Text and files shared into the app from Android's share sheet. */
class SharedInboxTest {

    @Test
    fun anInviteInsideASharedTextIsFound() {
        val text = "Join me here secretmessage://chat?relay=wss://x&token=abc&v=2 see you"
        assertEquals("secretmessage://chat?relay=wss://x&token=abc&v=2", SharedInbox.inviteIn(text))
    }

    @Test
    fun theOldSchemeIsStillRecognised() {
        assertNotNull(SharedInbox.inviteIn("secretmessage://chat?token=abc"))
    }

    @Test
    fun ordinaryTextIsNotAnInvite() {
        assertNull(SharedInbox.inviteIn("just a note from another app"))
    }

    // Uri is stubbed in local unit tests (unitTests.isReturnDefaultValues = true), so the name
    // helpers are covered by the JVM gate that reads the source rather than here.
}
