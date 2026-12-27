package com.example.data

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

data class MoodPreset(
    val emoji: String,
    val label: String
)

data class CouplePrompt(
    val promptKey: String,
    val question: String
)

data class DateNightIdea(
    val emoji: String,
    val title: String,
    val description: String,
    val vibe: String
)

object CoupleFunData {

    val MoodPresets = listOf(
        MoodPreset("🥰", "Loved up"),
        MoodPreset("😊", "Happy & warm"),
        MoodPreset("🥺", "Missing you"),
        MoodPreset("☕", "Cozy & chill"),
        MoodPreset("😴", "Sleepy"),
        MoodPreset("🎧", "In my own zone"),
        MoodPreset("🔥", "Excited"),
        MoodPreset("💭", "Thinking of you")
    )

    val CallReactions = listOf(
        "❤️" to "Love",
        "😘" to "Kiss",
        "😂" to "Laugh",
        "🥺" to "Aww",
        "🔥" to "Fire",
        "🎉" to "Yay"
    )

    private val SparkQuestions = listOf(
        "What little thing did your partner do recently that made you smile?",
        "If we could teleport anywhere together for just one evening, where would we go?",
        "Which memory of us always makes you laugh out loud?",
        "What is a song that immediately reminds you of us?",
        "What is one cozy tradition you want us to start this year?",
        "What was the moment you knew I was someone truly special to you?",
        "If our love story had a movie title right now, what would it be?",
        "What is a small surprise you know would brighten my whole week?",
        "What food or drink will forever taste like 'us' to you?",
        "What is one dream adventure we still haven't checked off together?",
        "When we are apart, what do you miss most about being side-by-side?",
        "Which photo of us is your all-time favorite and why?",
        "What is something you're super proud of me for lately?",
        "If we had zero responsibilities tomorrow, how should we spend every hour?",
        "What habit of mine do you secretly find adorable?",
        "What's the best inside joke only the two of us understand?",
        "What kind of date night are you craving most this week?",
        "What does 'home' feel like to you when we're together?",
        "Tell me one thing you're looking forward to doing with me soon.",
        "If you could freeze one ordinary day we spent together and live it again, which one?",
        "What's a new hobby or recipe we should try side-by-side on a weekend?",
        "What compliment from me has stayed in your heart the longest?"
    )

    val DateIdeas = listOf(
        DateNightIdea("🍿", "Synchronized Movie Night", "Pick a comfort film, hop on a JustUs video call, hit play on 3-2-1, and share live reactions.", "Cozy"),
        DateNightIdea("🍳", "Same-Recipe Cook-Off", "Pick one pasta or dessert recipe, video call from the kitchen, and plate-judge each other's creations.", "Playful"),
        DateNightIdea("🎨", "10-Minute Portrait Swap", "Each of you sketches the other's face on paper during a call — no peeking until the dramatic reveal!", "Creative"),
        DateNightIdea("🌌", "Stargazing & Playlists", "Step outside or turn off the lights, queue each other's favorite late-night songs, and just talk.", "Romantic"),
        DateNightIdea("🗺️", "Dream Trip Itinerary", "Share your screen on a call and map out a weekend getaway spot by spot — cafes, views, and stays.", "Adventure"),
        DateNightIdea("🕯️", "Offline Candlelight Dinner", "Phones on Do Not Disturb (except JustUs!), light one candle, dress up a notch, and eat together.", "Romantic"),
        DateNightIdea("📸", "Memory Lane Scrapbook Night", "Scroll through your earliest photos together and add captions to 3 favorites in Our Moments.", "Nostalgic"),
        DateNightIdea("🧁", "Midnight Dessert Run", "Sneak out for waffles, gelato, or hot chocolate — or raid the kitchen for mug cakes.", "Spontaneous"),
        DateNightIdea("🎧", "5-Song Listening Party", "Each picks 5 tracks that capture your current mood or story and explain why each song matters.", "Music"),
        DateNightIdea("💌", "Future Us Time Capsule", "Write a Love Note in chat tonight imagining where you'll be together exactly one year from today.", "Sweet")
    )

    fun promptForToday(shuffleStep: Int = 0): CouplePrompt {
        val cal = Calendar.getInstance()
        val dayOfYear = cal.get(Calendar.DAY_OF_YEAR)
        val year = cal.get(Calendar.YEAR)
        val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(cal.timeInMillis))
        val index = abs(year * 31 + dayOfYear + shuffleStep) % SparkQuestions.size
        val key = if (shuffleStep == 0) dateStr else "${dateStr}_s$index"
        return CouplePrompt(
            promptKey = key,
            question = SparkQuestions[index]
        )
    }
}
