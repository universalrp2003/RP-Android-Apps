package com.universalrp.speechengine

import android.content.Context
import android.media.*
import kotlin.math.abs

internal class CallInterrupted : IllegalStateException("Call detected • recording discarded")

/** Decides when accumulated audio is worth a partial-decode snapshot (16 kHz samples). */
internal class SnapshotGate(private val firstSamples: Int, private val intervalSamples: Int) {
    private var last = -1
    fun due(position: Int): Boolean {
        if (position < firstSamples) return false
        if (last >= 0 && position - last < intervalSamples) return false
        last = position
        return true
    }
}

/** Sample positions are at 16 kHz. Initial silence is not a completed phrase. */
internal class SilenceGate(private val enabled: Boolean) {
    private var lastVoice = -1
    fun finished(position: Int, peak: Int): Boolean {
        if (peak > 600) lastVoice = position
        return enabled && lastVoice >= 0 && position - lastVoice >= 24_000
    }
}

// Both entry points check RECORD_AUDIO before dispatching capture to their worker.
@android.annotation.SuppressLint("MissingPermission")
internal fun Context.captureClip(
    autoStop: Boolean,
    active: () -> Boolean,
    stopRequested: () -> Boolean,
    snapshotGate: SnapshotGate? = null,
    onSnapshot: (FloatArray) -> Unit = {},
    update: (Int, Int) -> Unit = { _, _ -> }
): FloatArray {
    val manager = checkNotNull(getSystemService(AudioManager::class.java))
    fun checkCall() {
        if (manager.mode != AudioManager.MODE_NORMAL) throw CallInterrupted()
    }
    checkCall()
    val mono=AudioFormat.CHANNEL_IN_MONO
    val pcm=AudioFormat.ENCODING_PCM_16BIT
    val min=AudioRecord.getMinBufferSize(16000,mono,pcm)
    check(min>0){"16 kHz microphone unavailable"}
    // VOICE_RECOGNITION enables platform noise/echo handling where available; fall back to MIC.
    var recorder=AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,16000,mono,pcm,maxOf(min,8192))
    if(recorder.state!=AudioRecord.STATE_INITIALIZED){
        recorder.release()
        recorder=AudioRecord(MediaRecorder.AudioSource.MIC,16000,mono,pcm,maxOf(min,8192))
    }
    try {
        check(recorder.state==AudioRecord.STATE_INITIALIZED){"Microphone not ready"}
        recorder.startRecording()
        check(recorder.recordingState==AudioRecord.RECORDSTATE_RECORDING){"Microphone busy"}
        val samples=FloatArray(20*16000);val buf=ShortArray(1600);var n=0
        val silence = SilenceGate(autoStop)
        var end=samples.size
        while(active() && n<end){
            checkCall()
            // A manual stop retains up to 300 ms of final consonants. Cancel bypasses it.
            if(stopRequested())end=minOf(end,n+4800)
            val count=recorder.read(buf,0,minOf(buf.size,end-n))
            check(count>0){"Microphone interrupted"}
            var peak=0
            for(i in 0 until count){samples[n++]=buf[i]/32768f;peak=maxOf(peak,abs(buf[i].toInt()))}
            if (silence.finished(n, peak)) break
            if (snapshotGate != null && snapshotGate.due(n)) onSnapshot(samples.copyOf(n))
            update(n/16000,(peak/100).coerceAtMost(100))
        }
        checkCall()
        return samples.copyOf(n)
    } finally { recorder.release() }
}
