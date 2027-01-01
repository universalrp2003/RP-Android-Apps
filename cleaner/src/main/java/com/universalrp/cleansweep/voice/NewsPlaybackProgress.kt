package com.universalrp.cleansweep.voice

import com.universalrp.cleansweep.data.NewsHeadline
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * v3.23 — which story of the current news bulletin is being spoken.
 *
 * The News card needs this to offer "Open article" and "Skip next" while a read is running, and the
 * only thing the announcement loop actually knows is which clip boundary was last *completed*. This
 * object turns that into "story N of M": a clip belongs to the story whose closing clip comes at or
 * after it, because [NewsPlaybackPlan] marks completion only on a story's final clip.
 *
 * Session state on purpose — nothing here is persisted, and a bulletin that never started reads as
 * not playing. A disaster-update tail appended after the headlines has no story boundary, so it
 * reports no article to open rather than pretending to still be a news story.
 */
object NewsPlaybackProgress {

    data class Status(
        val reading: Boolean = false,
        val manual: Boolean = false,
        /** Index of the story being spoken inside [stories], or -1 when none. */
        val storyIndex: Int = -1,
        val stories: List<NewsHeadline> = emptyList(),
    ) {
        val totalStories: Int get() = stories.size
        /** The story an "Open article" button should open, or null when there is nothing to open. */
        val current: NewsHeadline? get() = stories.getOrNull(storyIndex)
        val hasNextStory: Boolean get() = storyIndex in 0 until stories.size - 1
        /** True while a "Skip next" would move forward instead of simply ending the read. */
        val canSkip: Boolean get() = reading && storyIndex >= 0 && hasNextStory
    }

    private val mutable = MutableStateFlow(Status())
    val state = mutable.asStateFlow()

    /** storyOfClip[clip] = story that clip belongs to, -1 when the clip is not a news story. */
    private var storyOfClip = IntArray(0)
    private var clip = 0

    /** Called once, before the first clip is queued. */
    fun start(plan: List<NewsPlaybackPlan.Part>, stories: List<NewsHeadline>, manual: Boolean) {
        clip = 0
        storyOfClip = IntArray(plan.size) { index ->
            (index until plan.size).firstNotNullOfOrNull { plan[it].completedHeadline } ?: -1
        }
        mutable.value = Status(reading = plan.isNotEmpty(), manual = manual,
            storyIndex = storyOfClip.getOrElse(0) { -1 }, stories = stories)
    }

    /** One clip finished: advance to whatever story owns the next clip. */
    fun clipCompleted(part: Int) = advanceTo(part + 1)

    /** A skip moved playback to clip [part] directly. */
    fun jumpedTo(part: Int) = advanceTo(part)

    private fun advanceTo(next: Int) {
        val status = mutable.value
        if (!status.reading) return
        if (next >= storyOfClip.size) { mutable.value = Status(); storyOfClip = IntArray(0); return }
        clip = next
        mutable.value = status.copy(storyIndex = storyOfClip[next])
    }

    /**
     * The clip where the *next* story begins, or -1 when the current story is the last news story.
     * "Skip next" jumps the announcement there, so the rest of the bulletin still plays.
     */
    fun nextStoryClip(): Int {
        val status = mutable.value
        if (!status.reading || status.storyIndex < 0) return -1
        val closing = (clip until storyOfClip.size).firstOrNull { storyOfClip[it] == status.storyIndex } ?: return -1
        val target = closing + 1
        return if (target in storyOfClip.indices && storyOfClip[target] >= 0) target else -1
    }

    fun finish() {
        mutable.value = Status()
        storyOfClip = IntArray(0)
        clip = 0
    }
}
