package com.universalrp.cleansweep.voice

import com.universalrp.cleansweep.data.BalancedNewsPolicy
import com.universalrp.cleansweep.data.NewsHeadline
import com.universalrp.cleansweep.data.NewsSpeechSanitizer

/** A clip never straddles two stories, so completion can be attributed without guessing. */
object NewsPlaybackPlan {
    data class Part(val text: String, val completedHeadline: Int? = null, val original:String="")

    /**
     * v3.23 — a spoken category cue whenever the bulletin changes subject. Radio-style continuity:
     * the listener hears which section they are in instead of guessing from the story itself.
     * Deliberately short, because every character is part of the 240-character HD clip budget.
     */
    private fun transition(category: BalancedNewsPolicy.Category?, tamil: Boolean): String = when (category) {
        null -> ""
        BalancedNewsPolicy.Category.STATE -> if (tamil) "அடுத்து தமிழ்நாட்டுச் செய்திகள். " else "Next, Tamil Nadu news. "
        BalancedNewsPolicy.Category.INDIA -> if (tamil) "அடுத்து இந்திய செய்திகள். " else "Next, India news. "
        BalancedNewsPolicy.Category.WORLD -> if (tamil) "அடுத்து உலக செய்திகள். " else "Next, world news. "
        BalancedNewsPolicy.Category.SCIENCE -> if (tamil) "அடுத்து அறிவியல் செய்திகள். " else "Next, science news. "
        BalancedNewsPolicy.Category.CYBER -> if (tamil) "அடுத்து சைபர் செய்திகள். " else "Next, cyber security news. "
        BalancedNewsPolicy.Category.ENVIRONMENT -> if (tamil) "அடுத்து சுற்றுச்சூழல் செய்திகள். " else "Next, environment news. "
        BalancedNewsPolicy.Category.AI -> if (tamil) "அடுத்து செயற்கை நுண்ணறிவு. " else "Next, artificial intelligence. "
        BalancedNewsPolicy.Category.WEATHER -> if (tamil) "அடுத்து வானிலை. " else "Next, the weather. "
        BalancedNewsPolicy.Category.SPORTS -> if (tamil) "அடுத்து விளையாட்டு. " else "Next, sports. "
        BalancedNewsPolicy.Category.GOVERNMENT -> if (tamil) "அடுத்து அரசு அறிவிப்பு. " else "Next, a government announcement. "
        BalancedNewsPolicy.Category.JOBS -> if (tamil) "அடுத்து வேலைவாய்ப்பு. " else "Next, job news. "
        BalancedNewsPolicy.Category.ENTERTAINMENT -> if (tamil) "அடுத்து பொழுதுபோக்கு. " else "Next, entertainment. "
        BalancedNewsPolicy.Category.HUMOUR -> if (tamil) "அடுத்து நகைச்சுவை. " else "Next, humour. "
    }

    /** v3.23 — the bulletin now announces its own end, so an eight-story read does not just stop. */
    fun closing(tamil: Boolean): String =
        if (tamil) "இத்துடன் இன்றைய செய்தி அறிக்கை நிறைவடைகிறது." else "That wraps up today's headlines."

    /** One speakable story: its position in the selection, its section, its text and its title. */
    private data class Story(val index: Int, val category: BalancedNewsPolicy.Category?, val text: String, val title: String)

    fun build(headlines: List<NewsHeadline>, tamil: Boolean, lead: String = ""): List<Part> {
        val stories = ArrayList<Story>()
        headlines.forEachIndexed { index, item ->
            val story = NewsSpeechSanitizer.forSpeech(item.spokenText.ifBlank {
                NewsSpeechSanitizer.cleanHeadline(item.title, item.source)
            }).trimEnd('.', '!', '?', ' ', ',', ';', ':', '·')
            if (story.isBlank()) return@forEachIndexed
            val category = BalancedNewsPolicy.category(item)
            val humour = if (category == BalancedNewsPolicy.Category.HUMOUR)
                (if (tamil) "நகைச்சுவை; உண்மைச் செய்தியல்ல. " else "Humour, not factual news. ") else ""
            stories.add(Story(index, category, humour + story + ".", item.title))
        }
        if (stories.isEmpty()) return emptyList()
        return buildList {
            var previous: BalancedNewsPolicy.Category? = null
            stories.forEachIndexed { position, story ->
                val intro = if (position == 0) lead.trim().let { if (it.isBlank()) "" else "$it " } +
                    (if (tamil) "இன்றைய முக்கியச் செய்திகள். " else "Today's top news headlines. ") else ""
                // A transition only where the section actually changes, never before the first story.
                val cue = if (position == 0 || story.category == null || story.category == previous) ""
                    else transition(story.category, tamil)
                previous = story.category
                // The closing line rides on the final story's clips rather than becoming a clip of its
                // own, so "this clip completed story N" stays exactly true for every clip in the plan.
                val tail = if (position == stories.lastIndex) " " + closing(tamil) else ""
                val clips = NewsSpeechSanitizer.splitForHd("$intro$cue${story.text}$tail")
                clips.forEachIndexed { clip, text ->
                    add(Part(text, story.index.takeIf { clip == clips.lastIndex }, story.title))
                }
            }
        }
    }

    /** isMusicActive includes our own player, including its between-clip release tail. */
    fun checkOtherMedia(playbackStarted: Boolean): Boolean = !playbackStarted
}
