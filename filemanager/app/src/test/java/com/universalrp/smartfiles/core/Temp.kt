package com.universalrp.smartfiles.core

import java.io.File
import java.nio.file.Files

/** A folder that exists for one test. */
class Temp {
    val root: File = Files.createTempDirectory("smartfiles").toFile().canonicalFile

    fun file(path: String, text: String = path): File {
        val f = File(root, path)
        f.parentFile.mkdirs()
        f.writeText(text)
        return f
    }

    fun dir(path: String): File = File(root, path).also { it.mkdirs() }

    fun clean() { root.deleteRecursively() }

    /** Every file below [dir] as "relative/path=content", sorted. */
    fun tree(dir: File = root): List<String> =
        dir.walkTopDown().filter { it.isFile }.map { it.relativeTo(dir).path + "=" + it.readText() }.sorted().toList()
}

/** Runs one job to its end on the calling thread's time, and returns it. */
fun runJob(kind: JobKind = JobKind.COPY, prepare: (Job) -> Unit = {}, work: (Job) -> Unit): Job {
    val engine = JobEngine { }
    val gate = java.util.concurrent.CountDownLatch(1)
    val job = engine.submit(kind, "test", 1, null) { j -> gate.await(); work(j) }
    prepare(job)
    gate.countDown()
    val end = System.currentTimeMillis() + 20_000
    while (!job.finished && System.currentTimeMillis() < end) Thread.sleep(5)
    check(job.finished) { "job did not finish: ${job.state}" }
    return job
}
