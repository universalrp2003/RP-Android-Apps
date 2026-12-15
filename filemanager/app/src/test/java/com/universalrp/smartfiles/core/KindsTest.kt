package com.universalrp.smartfiles.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KindsTest {
    @Test
    fun aStarAcceptsEveryFile() {
        assertTrue(Kinds.accepts("notes.txt", "text/plain", listOf("*/*")))
        assertTrue(Kinds.accepts("thing.xyz", null, listOf("*/*")))
        assertTrue(Kinds.accepts("thing.xyz", null, emptyList()))
    }

    @Test
    fun aFamilyAcceptsItsFilesOnly() {
        val audio = listOf("audio/*")
        assertTrue(Kinds.accepts("song.mp3", "audio/mpeg", audio))
        assertFalse(Kinds.accepts("photo.jpg", "image/jpeg", audio))
        assertFalse(Kinds.accepts("notes.txt", "text/plain", audio))
        // "audiobook/x" is not "audio/…": the family name must be whole.
        assertFalse(Kinds.accepts("thing.xyz", "audiobook/x", audio))
    }

    @Test
    fun aSongIsAcceptedWhenTheDeviceDoesNotKnowItsEnding() {
        // A television's table of endings can be short; the ending still says it is a sound file.
        assertTrue(Kinds.accepts("song.m4a", null, listOf("audio/*")))
        assertTrue(Kinds.accepts("song.M4A", "application/octet-stream", listOf("audio/*")))
        assertFalse(Kinds.accepts("song.m4a", null, listOf("image/*")))
    }

    @Test
    fun anExactKindMustMatchExactly() {
        assertTrue(Kinds.accepts("a.pdf", "application/pdf", listOf("application/pdf")))
        assertTrue(Kinds.accepts("a.pdf", "Application/PDF", listOf(" application/pdf ")))
        assertFalse(Kinds.accepts("a.png", "image/png", listOf("application/pdf")))
        assertFalse(Kinds.accepts("a.pdf", null, listOf("application/pdf")))
    }

    @Test
    fun oneOfSeveralKindsIsEnough() {
        val wanted = listOf("image/*", "application/pdf")
        assertTrue(Kinds.accepts("a.pdf", "application/pdf", wanted))
        assertTrue(Kinds.accepts("a.webp", "image/webp", wanted))
        assertFalse(Kinds.accepts("a.mp3", "audio/mpeg", wanted))
    }

    @Test
    fun androidsInstallerIsKnownByItsName() {
        assertTrue(Kinds.isInstaller("com.google.android.packageinstaller"))
        assertTrue(Kinds.isInstaller("com.android.packageinstaller"))
        assertTrue(Kinds.isInstaller("com.miui.packageinstaller"))
        assertTrue(Kinds.isInstaller("com.samsung.android.packageinstaller"))
        assertFalse(Kinds.isInstaller("com.google.android.apps.nbu.files"))
        assertFalse(Kinds.isInstaller("com.android.documentsui"))
        assertFalse(Kinds.isInstaller("com.universalrp.smartfiles"))
    }

    @Test
    fun theChooserStepsAsideOnlyForAnotherApp() {
        val own = "com.universalrp.smartfiles"
        assertFalse(Kinds.othersAnswer(emptyList(), own))
        assertFalse(Kinds.othersAnswer(listOf(own), own))
        assertTrue(Kinds.othersAnswer(listOf("com.android.documentsui"), own))
        assertTrue(Kinds.othersAnswer(listOf(own, "com.google.android.documentsui"), own))
    }
}
