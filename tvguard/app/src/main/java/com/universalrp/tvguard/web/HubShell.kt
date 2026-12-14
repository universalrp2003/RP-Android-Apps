package com.universalrp.tvguard.web

import com.universalrp.tvguard.debloat.DebloatEngine
import com.universalrp.tvguard.diagnostics.ShizukuDiagnostics
import rikka.shizuku.Shizuku
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * The two ways Android lets an app act outside its own window: a rooted TV, or a Shizuku service
 * the owner started and allowed for TV Guard. Used only by the browser remote, which is off until
 * its own switch is turned on. Every command comes from [HubRemote]; none is browser text.
 */
internal object HubShell {

    /** True when one of the two is present; asked before a restart, which cannot report back. */
    fun available(): Boolean = DebloatEngine.executeRootCommand("id").isSuccess || ShizukuDiagnostics.ready()

    fun run(command: String, timeoutSeconds: Long = 8): Boolean =
        DebloatEngine.executeRootCommand(command).isSuccess || viaShizuku(command, timeoutSeconds)

    /** True only when Shizuku ran [command] and it ended with success. */
    internal fun viaShizuku(command: String, timeoutSeconds: Long = 8): Boolean {
        if (!ShizukuDiagnostics.ready()) return false
        val executor = Executors.newSingleThreadExecutor()
        var process: Process? = null
        return try {
            // Shizuku keeps this entry point but no longer exposes it; the diagnostics screen uses it the same way.
            val method = Shizuku::class.java.getDeclaredMethod(
                "newProcess", Array<String>::class.java, Array<String>::class.java, String::class.java
            )
            method.isAccessible = true
            val running = method.invoke(null, arrayOf("/system/bin/sh", "-c", command), null, null) as Process
            process = running
            val finished = executor.submit<Boolean> {
                // Nothing is kept from the output; reading it only stops the command from blocking on a full pipe.
                running.inputStream.use { stream ->
                    val buffer = ByteArray(4096)
                    var total = 0L
                    while (total < 1_000_000L) {
                        val count = stream.read(buffer)
                        if (count == -1) break
                        total += count
                    }
                }
                running.waitFor() == 0
            }
            finished.get(timeoutSeconds, TimeUnit.SECONDS)
        } catch (interrupted: InterruptedException) {
            throw interrupted
        } catch (_: Exception) {
            false
        } finally {
            process?.destroy()
            executor.shutdownNow()
        }
    }
}
