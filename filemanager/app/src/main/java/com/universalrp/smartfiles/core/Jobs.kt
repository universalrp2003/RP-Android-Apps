package com.universalrp.smartfiles.core

import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

/** Thrown inside a job when the person pressed Cancel. */
class Cancelled : RuntimeException()

enum class JobKind { COPY, MOVE, DELETE, TRASH, RESTORE, EMPTY_BIN, EXTRACT, COMPRESS }
enum class JobState { WAITING, RUNNING, PAUSED, ASKING, DONE, FAILED, CANCELLED }
enum class Choice { OVERWRITE, SKIP, KEEP_BOTH }

/** "A file with this name is already there": the job waits until the person answers. */
class Question(val existing: Item, val incoming: Item)

/**
 * One piece of background work with its progress. All fields are read from the screen's thread
 * and written from the worker thread, so they are volatile and never updated in two steps.
 */
class Job internal constructor(
    val id: Long,
    val kind: JobKind,
    /** Name of the first item, for the list of tasks. */
    val title: String,
    val itemCount: Int,
    val destination: String?,
    private val work: (Job) -> Unit,
    private val changed: (Job) -> Unit,
) {
    @Volatile var state = JobState.WAITING; private set
    @Volatile var totalBytes = 0L
    @Volatile var doneBytes = 0L; private set
    @Volatile var totalFiles = 0
    @Volatile var doneFiles = 0; private set
    @Volatile var skipped = 0; private set
    @Volatile var currentName = ""
    @Volatile var speed = 0L; private set
    @Volatile var question: Question? = null; private set
    @Volatile var failure: Problem? = null; private set
    @Volatile var startedAt = 0L; private set
    @Volatile var finishedAt = 0L; private set
    /** Where the result is, when the work made one new thing (an archive, an extracted folder). */
    @Volatile var result: String? = null
    val problems = CopyOnWriteArrayList<Problem>()
    @Volatile var problemCount = 0; private set

    private val lock = Object()
    private var paused = false
    private var cancelled = false
    private var answer: Choice? = null
    private var forAll: Choice? = null
    private var lastNotify = 0L
    private var speedAt = 0L
    private var speedBytes = 0L

    val finished: Boolean get() = state == JobState.DONE || state == JobState.FAILED || state == JobState.CANCELLED

    /** Seconds left at the present speed, or -1 when it cannot be told. */
    val secondsLeft: Long get() {
        val s = speed
        val left = totalBytes - doneBytes
        return if (s <= 0 || left <= 0 || totalBytes <= 0) -1 else left / s
    }

    internal fun run() {
        synchronized(lock) {
            if (cancelled) { state = JobState.CANCELLED; finishedAt = System.currentTimeMillis(); changed(this); return }
            state = JobState.RUNNING
        }
        startedAt = System.currentTimeMillis()
        speedAt = startedAt
        changed(this)
        try {
            work(this)
            state = JobState.DONE
        } catch (c: Cancelled) {
            state = JobState.CANCELLED
        } catch (e: FaultException) {
            failure = Problem(e.fault, e.name, "")
            state = JobState.FAILED
        } catch (e: Exception) {
            failure = Problem(Fault.OTHER, title, e.message ?: e.javaClass.simpleName)
            state = JobState.FAILED
        } catch (e: OutOfMemoryError) {
            failure = Problem(Fault.OTHER, title, "out of memory")
            state = JobState.FAILED
        }
        question = null
        speed = 0
        finishedAt = System.currentTimeMillis()
        changed(this)
    }

    /** Called often by the work: stops it when cancelled, holds it while paused. */
    fun checkpoint() {
        synchronized(lock) {
            if (cancelled) throw Cancelled()
            if (paused) {
                state = JobState.PAUSED
                speed = 0
                changed(this)
                while (paused && !cancelled) lock.wait()
                if (cancelled) throw Cancelled()
                state = JobState.RUNNING
                speedAt = System.currentTimeMillis()
                speedBytes = doneBytes
                changed(this)
            }
        }
    }

    fun addBytes(n: Long) {
        doneBytes += n
        tick()
    }

    fun fileDone() {
        doneFiles++
        tick()
    }

    fun fileSkipped(bytes: Long) {
        skipped++
        doneFiles++
        doneBytes += bytes
        tick()
    }

    fun problem(fault: Fault, name: String, detail: String = "") {
        problemCount++
        if (problems.size < 200) problems.add(Problem(fault, name, detail))
        tick(force = true)
    }

    private fun tick(force: Boolean = false) {
        val now = System.currentTimeMillis()
        val dt = now - speedAt
        if (dt >= 1000) {
            val instant = (doneBytes - speedBytes) * 1000 / dt
            speed = if (speed == 0L) instant else (speed + instant) / 2
            speedAt = now
            speedBytes = doneBytes
        }
        if (force || now - lastNotify >= 200) {
            lastNotify = now
            changed(this)
        }
    }

    /** Blocks the work until the person chooses. "For all" answers every later question too. */
    fun ask(q: Question): Choice {
        synchronized(lock) {
            forAll?.let { return it }
            if (cancelled) throw Cancelled()
            answer = null
            // The state first: whoever sees the question must also see that the job is asking.
            state = JobState.ASKING
            question = q
            speed = 0
            changed(this)
            while (answer == null && !cancelled) lock.wait()
            question = null
            if (cancelled) throw Cancelled()
            state = JobState.RUNNING
            speedAt = System.currentTimeMillis()
            speedBytes = doneBytes
            changed(this)
            return answer!!
        }
    }

    fun answer(choice: Choice, applyToAll: Boolean) {
        synchronized(lock) {
            if (question == null) return
            answer = choice
            if (applyToAll) forAll = choice
            lock.notifyAll()
        }
    }

    /** Answers every question the same way from the start (used by tests and by "replace all"). */
    fun always(choice: Choice) { synchronized(lock) { forAll = choice } }

    fun pause() { synchronized(lock) { if (!finished && state != JobState.ASKING) paused = true } }

    fun resume() { synchronized(lock) { paused = false; lock.notifyAll() } }

    fun cancel() {
        synchronized(lock) {
            cancelled = true
            paused = false
            lock.notifyAll()
            if (state == JobState.WAITING) { state = JobState.CANCELLED; finishedAt = System.currentTimeMillis() }
        }
        changed(this)
    }
}

/** Runs jobs one after another on one worker thread, so two copies never fight for the disk. */
class JobEngine(private val onChange: (Job) -> Unit) {
    val jobs = CopyOnWriteArrayList<Job>()
    private val ids = AtomicLong(1)
    private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "smartfiles-jobs").apply { isDaemon = true } }

    fun submit(kind: JobKind, title: String, itemCount: Int, destination: String?, work: (Job) -> Unit): Job {
        val job = Job(ids.getAndIncrement(), kind, title, itemCount, destination, work, onChange)
        jobs.add(job)
        onChange(job)
        worker.execute { job.run() }
        return job
    }

    val active: Boolean get() = jobs.any { !it.finished }

    fun clearFinished() {
        jobs.removeAll { it.finished }
    }

    fun find(id: Long): Job? = jobs.firstOrNull { it.id == id }
}
