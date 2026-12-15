package com.universalrp.smartfiles.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.util.Date

class SelfSignedTest {
    private val address = InetAddress.getByName("192.168.10.100")
    private val day = 24L * 60 * 60 * 1000

    @Test fun theCertificateIsSignedWithItsOwnKeyAndNamesTheAddress() {
        val now = System.currentTimeMillis()
        val made = SelfSigned.make(address, now)
        val certificate = made.certificate
        certificate.verify(certificate.publicKey)
        assertEquals(3, certificate.version)
        assertEquals("EC", certificate.publicKey.algorithm)
        assertEquals(certificate.subjectX500Principal, certificate.issuerX500Principal)
        assertTrue(certificate.subjectX500Principal.name.contains("Smart File Manager"))
        // 7 is the kind "IP address" in a certificate's list of names.
        val names = certificate.subjectAlternativeNames.map { it[0] to it[1] }
        assertEquals(listOf<Pair<Any?, Any?>>(7 to "192.168.10.100"), names)
        assertEquals(32 * 3 - 1, made.fingerprint.length)
    }

    @Test fun itIsValidNowAndForAYearAndNotLonger() {
        val now = System.currentTimeMillis()
        val certificate = SelfSigned.make(address, now).certificate
        certificate.checkValidity(Date(now))
        certificate.checkValidity(Date(now + 364 * day))
        val after = try { certificate.checkValidity(Date(now + 367 * day)); true } catch (e: java.security.cert.CertificateException) { false }
        assertFalse(after)
        val before = try { certificate.checkValidity(Date(now - 2 * day)); true } catch (e: java.security.cert.CertificateException) { false }
        assertFalse(before)
    }

    @Test fun everyStartMakesANewKey() {
        val one = SelfSigned.make(address)
        val two = SelfSigned.make(address)
        assertFalse(one.fingerprint == two.fingerprint)
        assertFalse(one.certificate.publicKey == two.certificate.publicKey)
    }

    @Test fun datesFrom2050OnAreWrittenWithFourDigitYears() {
        // 1 January 2060: the certificate must still parse and carry the right dates.
        val at = 2840140800000L
        val certificate = SelfSigned.make(address, at).certificate
        certificate.checkValidity(Date(at))
        assertEquals(at - day, certificate.notBefore.time)
    }
}
