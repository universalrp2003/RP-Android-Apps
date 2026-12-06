package com.rpideas.secretmessage.wifitest

import android.content.Context
import android.os.Handler
import android.os.Looper

/** Process-scoped owners prevent screen recreation or reconnect from deleting an in-flight draft. */
internal class OfflineVoiceDrafts(context: Context, private val gate: AudioUseGate, private val mailbox: AttachmentMailbox) {
    private val app = context.applicationContext
    private val handler = Handler(Looper.getMainLooper())
    private val owners = mutableMapOf<String, OfflineVoiceDraft>()

    @Synchronized fun forPeer(pin: String): OfflineVoiceDraft {
        require(pin.matches(Regex("[0-9a-f]{16} [0-9a-f]{64}")))
        return owners.getOrPut(pin) {
            OfflineVoiceDraft(gate.newLease(), createRecorder = { id, failed ->
                AndroidVoiceNoteRecorder(app) { handler.post { failed(id) } }
            }, enqueue = { file, finished ->
                mailbox.notice(pin, "Saving voice message on this phone…")
                val lifetime = com.rpideas.secretmessage.preview.settings.PreviewSettingsStore(app).load().lifetimeSeconds
                val accepted = mailbox.enqueueVoice(pin, file, lifetime) { result ->
                    val saved = result is OfflineAttachmentQueue.Result.Saved
                    mailbox.notice(pin, if (saved) "Voice message saved here and waiting to send."
                        else "Could not save the voice message. Tap Send to retry.")
                    finished(saved)
                }
                if (!accepted) mailbox.notice(pin, "Could not save the voice message. Tap Send to retry.")
                accepted
            })
        }
    }
}
