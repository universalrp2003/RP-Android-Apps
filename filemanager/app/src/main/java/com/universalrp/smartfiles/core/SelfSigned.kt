package com.universalrp.smartfiles.core

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.net.InetAddress
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext

/**
 * The phone's own certificate for the Wi-Fi page, for a browser that insists on the encrypted
 * form (https) and will not take the plain address.
 *
 * Nobody outside the phone has signed it, so the browser cannot check that it really is this
 * phone and shows a warning first; the person has to choose to go on. After that the traffic is
 * encrypted against someone who only listens. It does not protect against someone on the same
 * network who actively poses as the phone, and the app never says that it does.
 *
 * The key is made anew every time Wi-Fi transfer is switched on and is kept in memory only.
 */
class SelfSigned private constructor(val certificate: X509Certificate, val context: SSLContext) {
    /** SHA-256 of the certificate, the way a browser shows it: pairs of hex digits with colons. */
    val fingerprint: String
        get() = MessageDigest.getInstance("SHA-256").digest(certificate.encoded).joinToString(":") { "%02X".format(it) }

    companion object {
        private const val ECDSA_WITH_SHA256 = "1.2.840.10045.4.3.2"
        private const val COMMON_NAME = "2.5.4.3"
        private const val SUBJECT_ALT_NAME = "2.5.29.17"
        private const val DAY_MS = 24L * 60 * 60 * 1000
        const val VALID_DAYS = 365

        fun make(address: InetAddress, now: Long = System.currentTimeMillis()): SelfSigned {
            val generator = KeyPairGenerator.getInstance("EC")
            generator.initialize(ECGenParameterSpec("secp256r1"), SecureRandom())
            val keys = generator.generateKeyPair()
            val certificate = certificate(keys, address, now)
            val password = CharArray(0)
            val store = KeyStore.getInstance(KeyStore.getDefaultType())
            store.load(null, null)
            store.setKeyEntry("wifi", keys.private, password, arrayOf(certificate))
            val managers = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
            managers.init(store, password)
            val context = SSLContext.getInstance("TLS")
            context.init(managers.keyManagers, null, null)
            return SelfSigned(certificate, context)
        }

        /** An X.509 certificate for [address], signed with its own key, written out byte by byte. */
        internal fun certificate(keys: KeyPair, address: InetAddress, now: Long): X509Certificate {
            val algorithm = seq(oid(ECDSA_WITH_SHA256))
            val name = seq(set(seq(oid(COMMON_NAME), tlv(0x0C, "Smart File Manager".toByteArray(Charsets.UTF_8)))))
            val serial = BigInteger(63, SecureRandom()).add(BigInteger.ONE)
            // The address the browser was given, so that the name in the certificate matches it.
            val names = seq(tlv(0x87, address.address))
            val extensions = tlv(0xA3, seq(seq(oid(SUBJECT_ALT_NAME), tlv(0x04, names))))
            val body = seq(
                tlv(0xA0, integer(BigInteger.valueOf(2))),
                integer(serial),
                algorithm,
                name,
                seq(time(now - DAY_MS), time(now + VALID_DAYS * DAY_MS)),
                name,
                keys.public.encoded,
                extensions,
            )
            val signer = Signature.getInstance("SHA256withECDSA")
            signer.initSign(keys.private)
            signer.update(body)
            val signature = signer.sign()
            val der = seq(body, algorithm, tlv(0x03, byteArrayOf(0) + signature))
            return CertificateFactory.getInstance("X.509").generateCertificate(ByteArrayInputStream(der)) as X509Certificate
        }

        // ------------------------------------------------------------ the few DER pieces needed

        private fun tlv(tag: Int, value: ByteArray): ByteArray {
            val out = ByteArrayOutputStream(value.size + 6)
            out.write(tag)
            val n = value.size
            when {
                n < 0x80 -> out.write(n)
                n < 0x100 -> { out.write(0x81); out.write(n) }
                n < 0x10000 -> { out.write(0x82); out.write(n shr 8); out.write(n and 0xFF) }
                else -> throw IllegalArgumentException("too long")
            }
            out.write(value)
            return out.toByteArray()
        }

        private fun join(parts: Array<out ByteArray>): ByteArray {
            val out = ByteArrayOutputStream()
            for (part in parts) out.write(part)
            return out.toByteArray()
        }

        private fun seq(vararg parts: ByteArray) = tlv(0x30, join(parts))
        private fun set(vararg parts: ByteArray) = tlv(0x31, join(parts))
        private fun integer(value: BigInteger) = tlv(0x02, value.toByteArray())

        private fun oid(dotted: String): ByteArray {
            val arcs = dotted.split('.').map { it.toLong() }
            val out = ByteArrayOutputStream()
            out.write((arcs[0] * 40 + arcs[1]).toInt())
            for (arc in arcs.drop(2)) {
                val groups = ArrayList<Int>()
                var rest = arc
                do { groups.add((rest and 0x7F).toInt()); rest = rest shr 7 } while (rest > 0)
                for (i in groups.indices.reversed()) out.write(if (i > 0) groups[i] or 0x80 else groups[i])
            }
            return tlv(0x06, out.toByteArray())
        }

        /** Two-digit years up to 2049, four digits from 2050, as the certificate rules say. */
        private fun time(at: Long): ByteArray {
            val utc = TimeZone.getTimeZone("UTC")
            val year = SimpleDateFormat("yyyy", Locale.US).apply { timeZone = utc }.format(Date(at)).toInt()
            val pattern = if (year < 2050) "yyMMddHHmmss'Z'" else "yyyyMMddHHmmss'Z'"
            val text = SimpleDateFormat(pattern, Locale.US).apply { timeZone = utc }.format(Date(at))
            return tlv(if (year < 2050) 0x17 else 0x18, text.toByteArray(Charsets.US_ASCII))
        }
    }
}
