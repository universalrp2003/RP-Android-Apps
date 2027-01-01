package com.universalrp.cleansweep.voice

import com.universalrp.cleansweep.data.BalancedNewsPolicy
import com.universalrp.cleansweep.data.NewsHeadline
import com.universalrp.cleansweep.data.NewsSpeechSanitizer

/**
 * A clip never straddles two stories, so completion can be attributed without guessing.
 *
 * v3.23 review: the bulletin reads the opening line, then every story back to back, then the closing
 * line. It never announces which section a story came from — "அடுத்து …", "Next, …", "இந்திய செய்திகள்",
 * "உலக செய்திகள்", "அறிவியல் செய்திகள்" and the rest are gone. Those cues cost characters out of the
 * clip budget, and an owner who asked for the headlines wants headlines.
 */
object NewsPlaybackPlan {
    data class Part(val text: String, val completedHeadline: Int? = null, val original:String="")

    /** v3.23 — the bulletin now announces its own end, so an eight-story read does not just stop. */
    fun closing(tamil: Boolean): String =
        if (tamil) "இத்துடன் இன்றைய செய்தி அறிக்கை நிறைவடைகிறது." else "That wraps up today's headlines."

    /** One speakable story: its position in the selection, its text and its title. */
    private data class Story(val index: Int, val text: String, val title: String)

    fun build(headlines: List<NewsHeadline>, tamil: Boolean, lead: String = ""): List<Part> {
        val stories = ArrayList<Story>()
        headlines.forEachIndexed { index, item ->
            val story = NewsSpeechSanitizer.forSpeech(item.spokenText.ifBlank {
                NewsSpeechSanitizer.cleanHeadline(item.title, item.source)
            }).trimEnd('.', '!', '?', ' ', ',', ';', ':', '·')
            if (story.isBlank()) return@forEachIndexed
            // Not a section label: this one says the item is a joke rather than a report, which is the
            // only thing in the bulletin the listener cannot infer from the story itself.
            val humour = if (BalancedNewsPolicy.category(item) == BalancedNewsPolicy.Category.HUMOUR)
                (if (tamil) "நகைச்சுவை; உண்மைச் செய்தியல்ல. " else "Humour, not factual news. ") else ""
            stories.add(Story(index, humour + story + ".", item.title))
        }
        if (stories.isEmpty()) return emptyList()
        return buildList {
            stories.forEachIndexed { position, story ->
                // The opening line once, then the stories back to back: nothing between them.
                val intro = if (position == 0) lead.trim().let { if (it.isBlank()) "" else "$it " } +
                    (if (tamil) "இன்றைய முக்கியச் செய்திகள். " else "Today's top news headlines. ") else ""
                // The closing line rides on the final story's clips rather than becoming a clip of its
                // own, so "this clip completed story N" stays exactly true for every clip in the plan.
                val tail = if (position == stories.lastIndex) " " + closing(tamil) else ""
                val clips = NewsSpeechSanitizer.splitForHd("$intro${story.text}$tail")
                clips.forEachIndexed { clip, text ->
                    add(Part(text, story.index.takeIf { clip == clips.lastIndex }, story.title))
                }
            }
        }
    }

    /** isMusicActive includes our own player, including its between-clip release tail. */
    fun checkOtherMedia(playbackStarted: Boolean): Boolean = !playbackStarted
}
