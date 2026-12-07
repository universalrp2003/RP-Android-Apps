package com.rpideas.secretmessage.wifitest

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.io.IOException
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/**
 * Android storage boundary for the durable attachment outbox and receive checkpoints.
 *
 * Open on a worker thread before creating either store: generating/accessing a Keystore key and
 * scanning files can block. Files are app-private and excluded from backup; the independent AES key
 * is non-exportable and does not require an unlocked screen, so an approved background transfer can
 * resume. This class does not choose peers, accept offers, send messages, or delete queued files.
 */
internal class AndroidAttachmentQueueStorage private constructor(
    private val root: File,
    private val secret: SecretKey,
) {
    fun offers(): EncryptedAttachmentOffers = EncryptedAttachmentOffers(File(root, "offers"), { secret })
    fun outbox(): EncryptedAttachmentOutbox = EncryptedAttachmentOutbox(File(root, "outbox"), { secret })

    /** Call only after local consent and after matching the verified session to the saved peer. */
    fun checkpoint(peer: VerifiedAttachmentChannel.Handle, offer: AttachmentSignalCodec.Frame.Offer): EncryptedAttachmentCheckpoint =
        EncryptedAttachmentCheckpoint(File(root, "checkpoints"), { secret }, peer, offer,
            timelineMillis = offers().list("${peer.peerId} ${peer.peerKey}").firstOrNull { it.offer.id == offer.id }?.createdAt)

    /** Check a matching authenticated receipt without creating an empty checkpoint for an offer. */
    fun hasCompleted(peer: VerifiedAttachmentChannel.Handle, offer: AttachmentSignalCodec.Frame.Offer): Boolean {
        AttachmentSignalCodec.encode(offer)
        val root = File(root, "checkpoints")
        if (!File(root, offer.id).isDirectory) return false
        return EncryptedAttachmentCheckpoint(root, { secret }, peer, offer).isComplete()
    }

    /** Completed encrypted receives recoverable after process death; call from a worker. */
    fun completed(peerPin: String): List<AttachmentSignalCodec.Frame.Offer> =
        EncryptedAttachmentCheckpoint.completed(File(root, "checkpoints"), { secret }, peerPin)

    fun completedTimed(peerPin: String): List<EncryptedAttachmentCheckpoint.Companion.TimedOffer> =
        EncryptedAttachmentCheckpoint.completedTimed(File(root, "checkpoints"), { secret }, peerPin)

    fun completedPeerPins(): Set<String> =
        EncryptedAttachmentCheckpoint.completedPeerPins(File(root, "checkpoints"), { secret })

    fun deleteCompleted(peerPin: String, id: String): Boolean =
        EncryptedAttachmentCheckpoint.deleteCompleted(File(root, "checkpoints"), { secret }, peerPin, id)

    /** Clear only authenticated records for the selected key. Caller must quiesce transfer/capture. */
    fun deletePeer(peerPin: String): Boolean {
        val outbox = outbox()
        val outgoing = outbox.allForPeer(peerPin)
        val offers = offers().list(peerPin)
        if (!EncryptedAttachmentCheckpoint.deletePeer(File(root, "checkpoints"), { secret }, peerPin)) return false
        var ok = true
        outgoing.forEach { if (!outbox.delete(peerPin, it.offer.id)) ok = false }
        offers.forEach { if (!offers().remove(peerPin, it.offer.id)) ok = false }
        return ok
    }

    /** Stream a completed, peer-bound receive without loading it all in memory. */
    fun openCompleted(peerPin: String, offer: AttachmentSignalCodec.Frame.Offer): java.io.InputStream =
        EncryptedAttachmentCheckpoint.openCompleted(File(root, "checkpoints"), { secret }, peerPin, offer)

    /** Expire authenticated completed files across peers; partial receives stay intact. */
    fun sweepExpired(nowMillis: Long): Int =
        EncryptedAttachmentCheckpoint.sweepExpired(File(root, "checkpoints"), { secret }, nowMillis) +
            outbox().sweepSent(nowMillis)

    /** Create alongside a worker bound to this exact verified handle. */
    fun receiver(peer: VerifiedAttachmentChannel.Handle): DurableAttachmentReceiver =
        DurableAttachmentReceiver { offer -> checkpoint(peer, offer) }

    companion object {
        private const val DIRECTORY = "phone-to-phone-attachment-queue-v1"
        private const val KEY_ALIAS = "phone_to_phone_attachment_queue_v1"

        fun exists(context: Context): Boolean = File(context.applicationContext.noBackupFilesDir, DIRECTORY).exists()

        /** No storage is created just by starting the app. Use only from a background worker. */
        fun open(context: Context): AndroidAttachmentQueueStorage =
            openAt(File(context.applicationContext.noBackupFilesDir, DIRECTORY), KEY_ALIAS)

        /** Test seam: an isolated private directory and Keystore alias, never an external path. */
        internal fun openAt(root: File, alias: String): AndroidAttachmentQueueStorage =
            AndroidAttachmentQueueStorage(root, AndroidAttachmentQueueKey(root, alias).loadOrCreate())
    }
}

/**
 * Never replace a missing or unusable key while any old encrypted queue data exists. Creating a
 * fresh key would make that data impossible to recover and could conceal the loss by accepting new
 * transfers. A process-local lock serializes first creation; this does not claim multi-process
 * coordination. Explicit key/data recovery or deletion remains a separate user-controlled action.
 */
internal class AndroidAttachmentQueueKey(private val root: File, private val alias: String) {
    fun loadOrCreate(): SecretKey = synchronized(KEY_LOCK) {
        require(alias.isNotBlank())
        val keyStore = KeyStore.getInstance(PROVIDER).apply { load(null) }
        if (keyStore.containsAlias(alias)) {
            return@synchronized (keyStore.getKey(alias, null) as? SecretKey)
                ?: throw IOException("Attachment queue key is unavailable")
        }
        if (AttachmentQueueKeyPolicy.hasQueueData(root)) throw IOException("Attachment queue key is missing; queued data was kept")
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER)
        generator.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build(),
        )
        generator.generateKey()
    }

    private companion object {
        const val PROVIDER = "AndroidKeyStore"
        val KEY_LOCK = Any()
    }
}
