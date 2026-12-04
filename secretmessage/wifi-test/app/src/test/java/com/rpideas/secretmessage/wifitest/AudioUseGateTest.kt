package com.rpideas.secretmessage.wifitest

import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicInteger

class AudioUseGateTest {
    @Test fun leasesExcludeEachOtherAndLateReleaseCannotStealAudio() {
        val gate = AudioUseGate(); val call = gate.newLease(); val note = gate.newLease()
        assertTrue(note.acquire()); assertTrue(note.acquire()); assertFalse(call.acquire())
        call.release(); assertTrue(note.held())
        note.release(); assertTrue(call.acquire()); note.release(); assertTrue(call.held())
        call.release(); assertTrue(note.acquire()); note.release()
    }
    @Test fun competingThreadsHaveOnlyOneWinner() {
        val gate = AudioUseGate(); val a = gate.newLease(); val b = gate.newLease()
        val ready = CountDownLatch(2); val start = CountDownLatch(1); val done = CountDownLatch(2)
        val count = AtomicInteger()
        for (lease in listOf(a, b)) Thread {
            ready.countDown(); start.await()
            if (lease.acquire()) count.incrementAndGet()
            done.countDown()
        }.start()
        ready.await(); start.countDown(); done.await()
        assertEquals(1, count.get())
        a.release(); b.release()
    }
}
