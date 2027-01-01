package com.universalrp.sitekanakku

import android.util.AtomicFile
import java.io.File

/** Small synchronized atomic-JSON repository; no network or database service is involved. */
class LedgerRepository(private val file: File) {
    @Synchronized
    fun read(): LedgerData {
        if (!file.exists()) return LedgerData()
        val atomic = AtomicFile(file)
        val input = atomic.openRead()
        return input.bufferedReader(Charsets.UTF_8).use { LedgerCodec.decode(it.readText()) }
    }

    @Synchronized
    fun write(data: LedgerData) {
        file.parentFile?.mkdirs()
        val encoded = LedgerCodec.encode(data)
        val atomic = AtomicFile(file)
        val output = atomic.startWrite()
        try {
            output.write(encoded.toByteArray(Charsets.UTF_8))
            output.flush()
            atomic.finishWrite(output)
        } catch (error: Throwable) {
            atomic.failWrite(output)
            throw error
        }
    }

    @Synchronized
    fun update(transform: (LedgerData) -> LedgerData): LedgerData {
        val next = transform(read())
        write(next)
        return next
    }
}
