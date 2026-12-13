package com.universalrp.smsguard.engine

/**
 * Decides whether "the screen came on" should silence a voice announcement.
 *
 * Turning the screen on stops speech so the owner can read in peace (1.1.3). But the SMS
 * notification itself wakes the lock screen on many phones (MIUI/HyperOS do it by default),
 * and a phone without a screen lock reports "user present" on that same wake. Treating that
 * wake as "the owner is reading" cancelled the announcement of the very message that caused
 * it, before a single word was spoken.
 *
 * So a wake that arrives within [NOTIFICATION_WAKE_GRACE_MS] of an announcement being
 * requested is taken to be the notification's own wake and is ignored. A later one - the owner
 * pressing the power button or unlocking while the phone is talking - still stops speech.
 */
object AnnouncementStopPolicy {
    const val NOTIFICATION_WAKE_GRACE_MS = 4_000L

    /**
     * @param nowElapsedMs monotonic "now"
     * @param lastRequestElapsedMs monotonic time of the latest announcement request, or null
     *        when nothing has been requested since the process started
     */
    fun shouldStopForScreenWake(nowElapsedMs: Long, lastRequestElapsedMs: Long?): Boolean {
        if (lastRequestElapsedMs == null) return true
        val sinceRequest = nowElapsedMs - lastRequestElapsedMs
        // A clock that appears to run backwards is not evidence that the owner is reading.
        if (sinceRequest < 0L) return false
        return sinceRequest > NOTIFICATION_WAKE_GRACE_MS
    }
}

/**
 * How long to wait for a prepared clip to finish playing before giving up on it.
 *
 * The wait used to be "until the play position reaches the end". If the position never
 * advanced, the single voice thread waited for ever and no later message was announced until
 * the app was restarted.
 */
object PlaybackWaitPolicy {
    const val SLACK_MS = 3_000L

    fun maxWaitMillis(sampleCount: Int, sampleRate: Int): Long {
        if (sampleCount <= 0 || sampleRate <= 0) return SLACK_MS
        return sampleCount.toLong() * 1000L / sampleRate.toLong() + SLACK_MS
    }
}

/** What finally happened to one announcement. Never carries message text or a sender. */
enum class AnnouncementOutcome(val code: String) {
    SPOKEN("spoken"),
    STOPPED_SCREEN("stopped_screen"),
    STOPPED_BY_OWNER("stopped_owner"),
    REPLACED("replaced"),
    SKIPPED_CALL("skipped_call"),
    SKIPPED_APP_VOLUME_ZERO("skipped_volume"),
    SKIPPED_PRIVATE("skipped_private"),
    NO_VOICE("no_voice"),
    FAILED("failed");

    companion object {
        fun fromCode(code: String): AnnouncementOutcome? = entries.firstOrNull { it.code == code }
    }
}

/**
 * One line of the "recent announcements" list on the Controls screen.
 *
 * @param atEpochMs wall-clock time the announcement was requested
 * @param engine "downloaded", "system" or "" when no engine was reached
 * @param waitMs time between the request and the voice worker picking it up; a large value
 *        means Android kept the app from running
 * @param runMs time the worker spent preparing and speaking
 * @param keptAwake true when the short "reading aloud" service could be started
 * @param mediaVolumeZero true when the phone's own media volume was at zero
 */
data class AnnouncementRecord(
    val atEpochMs: Long,
    val outcome: AnnouncementOutcome,
    val engine: String,
    val waitMs: Long,
    val runMs: Long,
    val keptAwake: Boolean,
    val mediaVolumeZero: Boolean,
)

/** Plain-text storage for [AnnouncementRecord]s: one record per line, newest last. */
object AnnouncementLogCodec {
    const val MAX_RECORDS = 12
    private const val SEP = '|'
    private val ENGINES = setOf("", "downloaded", "system")

    /** An announcement that started more than this long after it was requested was late. */
    const val LATE_WAIT_MS = 20_000L

    fun encode(records: List<AnnouncementRecord>): String =
        records.takeLast(MAX_RECORDS).joinToString("\n") { r ->
            listOf(
                r.atEpochMs.toString(),
                r.outcome.code,
                r.engine.takeIf { it in ENGINES }.orEmpty(),
                r.waitMs.coerceAtLeast(0L).toString(),
                r.runMs.coerceAtLeast(0L).toString(),
                if (r.keptAwake) "1" else "0",
                if (r.mediaVolumeZero) "1" else "0",
            ).joinToString(SEP.toString())
        }

    /** Unreadable lines are dropped rather than guessed at. */
    fun decode(raw: String?): List<AnnouncementRecord> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.lineSequence().mapNotNull { line ->
            val parts = line.split(SEP)
            if (parts.size != 7) return@mapNotNull null
            val at = parts[0].toLongOrNull() ?: return@mapNotNull null
            val outcome = AnnouncementOutcome.fromCode(parts[1]) ?: return@mapNotNull null
            val engine = parts[2].takeIf { it in ENGINES } ?: return@mapNotNull null
            val wait = parts[3].toLongOrNull() ?: return@mapNotNull null
            val run = parts[4].toLongOrNull() ?: return@mapNotNull null
            if (at <= 0L || wait < 0L || run < 0L) return@mapNotNull null
            val awake = when (parts[5]) { "1" -> true; "0" -> false; else -> return@mapNotNull null }
            val muted = when (parts[6]) { "1" -> true; "0" -> false; else -> return@mapNotNull null }
            AnnouncementRecord(at, outcome, engine, wait, run, awake, muted)
        }.toList().takeLast(MAX_RECORDS)
    }

    fun append(existing: List<AnnouncementRecord>, record: AnnouncementRecord): List<AnnouncementRecord> =
        (existing + record).takeLast(MAX_RECORDS)

    fun wasLate(record: AnnouncementRecord): Boolean =
        record.outcome == AnnouncementOutcome.SPOKEN && record.waitMs >= LATE_WAIT_MS
}
