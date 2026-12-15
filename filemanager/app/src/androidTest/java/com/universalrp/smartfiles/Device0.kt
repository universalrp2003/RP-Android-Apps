package com.universalrp.smartfiles

import android.Manifest
import android.os.Build
import android.os.Environment
import android.os.ParcelFileDescriptor
import androidx.test.platform.app.InstrumentationRegistry
import com.universalrp.smartfiles.core.Choice
import com.universalrp.smartfiles.core.Job
import com.universalrp.smartfiles.core.JobEngine
import com.universalrp.smartfiles.core.JobKind
import com.universalrp.smartfiles.core.JobState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.rules.ExternalResource
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Gives the app under test what a person would give it on the first start, before any screen opens. */
class Prepared : ExternalResource() {
    override fun before() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        Hub.init(context)
        Hub.store.notificationsAsked = true
        if (Build.VERSION.SDK_INT >= 33) {
            instrumentation.uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.POST_NOTIFICATIONS)
        }
        if (!Device.hasAccess(context)) {
            // The workflow switches "all files access" on before the tests; this is the same command for a run by hand.
            shell("appops set --uid ${context.packageName} MANAGE_EXTERNAL_STORAGE allow")
            val until = System.currentTimeMillis() + 10_000
            while (!Device.hasAccess(context) && System.currentTimeMillis() < until) Thread.sleep(200)
        }
        assertTrue("all files access was not given to the app under test", Device.hasAccess(context))
        Hub.refreshVolumes()
    }

    companion object {
        fun shell(command: String): String {
            val fd = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)
            return ParcelFileDescriptor.AutoCloseInputStream(fd).use { it.readBytes().toString(Charsets.UTF_8) }
        }

        fun folder(name: String): File {
            @Suppress("DEPRECATION")
            val dir = File(Environment.getExternalStorageDirectory(), "SmartFilesTest-$name-" + System.nanoTime())
            assertTrue(dir.mkdirs())
            return dir
        }

        /** Removes the test folder, and what the test left in the recycle bin. */
        fun clean(dir: File) {
            dir.deleteRecursively()
            for (entry in Hub.trash.list()) if (entry.originalPath.startsWith(dir.path)) Hub.trash.deleteForever(entry)
        }

        fun run(kind: JobKind, work: (Job) -> Unit): Job {
            val done = CountDownLatch(1)
            val engine = JobEngine { if (it.finished) done.countDown() }
            // A name that is already there is kept beside the new one, without a question on the screen.
            val job = engine.submit(kind, "test", 1, null) { it.always(Choice.KEEP_BOTH); work(it) }
            assertTrue("the task did not finish", done.await(180, TimeUnit.SECONDS))
            assertEquals(job.failure?.let { it.fault.name + " " + it.name + " " + it.detail }, JobState.DONE, job.state)
            return job
        }
    }
}
