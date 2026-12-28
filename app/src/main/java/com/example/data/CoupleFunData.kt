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

data class WouldYouRatherItem(
    val question: String,
    val optionA: String,
    val optionB: String
)

data class CoupleQuizItem(
    val question: String,
    val options: List<String>
)

data class TruthOrDareItem(
    val type: String, // "Truth" or "Dare"
    val prompt: String
)

data class LoveCouponItem(
    val emoji: String,
    val title: String,
    val description: String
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

    val ChatQuickStarters = listOf(
        "Miss you 🥺" to "Miss you so much right now 🥺",
        "What's up? 👀" to "Hey love! What are you up to right now? 👀",
        "Call me? 📞" to "Free for a quick call? 📞",
        "Sending kisses 💋" to "Sending you a million kisses 💋",
        "Play a game? 🎮" to "Want to play Heart Tic-Tac-Toe or Would You Rather? 🎮",
        "Thinking of you ❤️" to "Just wanted to remind you I'm thinking of you ❤️"
    )

    val LoveCoupons = listOf(
        LoveCouponItem("🎬", "Movie Pick Pass", "Winner chooses tonight's movie with zero veto rights!"),
        LoveCouponItem("☕", "Surprise Coffee / Treat", "Redeemable for your favorite drink or sweet snack."),
        LoveCouponItem("💆", "15-Min Massage", "Full shoulder or back massage, no timers allowed."),
        LoveCouponItem("🎵", "DJ Aux Control", "Pick the next 5 songs or full playlist for our call."),
        LoveCouponItem("💌", "Long Voice Letter", "A 60-second voice note listing 5 things you adore about them."),
        LoveCouponItem("🍕", "Dinner Choice", "You pick what we eat tonight — no 'I don't mind'!"),
        LoveCouponItem("🎨", "Custom Doodle Request", "Ask your partner to draw anything you want on the widget."),
        LoveCouponItem("😴", "Sleep-In Pass", "Breakfast or good-morning video delivered with extra love."),
        LoveCouponItem("✨", "Instant Date Plan", "Plan a cozy 1-hour virtual or real-life mini date tonight."),
        LoveCouponItem("👑", "Compliment Shower", "3 genuine, overly dramatic compliments right now!")
    )

    val DecisionOptions = listOf(
        "Dinner / Snack",
        "Movie Night",
        "Game Choice",
        "Music Playlist",
        "Next Date Idea",
        "Who Calls First"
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

    val WouldYouRatherList = listOf(
        WouldYouRatherItem("For our next getaway, would you pick…", "Cozy mountain cabin 🔥", "Sunny beach villa 🌊"),
        WouldYouRatherItem("Ideal lazy Sunday together?", "Breakfast in bed & movies 🥞", "Long walk & coffee shop ☕"),
        WouldYouRatherItem("Would you rather receive…", "A handwritten love letter 💌", "A surprise mini trip ✈️"),
        WouldYouRatherItem("Late-night craving together?", "Sweet dessert run 🍦", "Savory pizza & fries 🍕"),
        WouldYouRatherItem("More fun together?", "Cooking a wild new recipe 🍳", "Stargazing with music 🌌"),
        WouldYouRatherItem("If we could time-travel once…", "Relive our very first date 💫", "Peek 10 years in the future 🏡"),
        WouldYouRatherItem("Which call vibe right now?", "2-hour chaotic giggling 😂", "Quiet falling asleep together 🌙"),
        WouldYouRatherItem("Choose a couple superpower:", "Instant teleportation to each other ✨", "Share dreams every night 💤"),
        WouldYouRatherItem("Matching outfits or matching mugs?", "Matching cozy hoodies 🧥", "Matching morning mugs ☕"),
        WouldYouRatherItem("Pick our movie genre tonight:", "Comfort rom-com 💖", "Edge-of-seat thriller 🎬")
    )

    val CoupleQuizList = listOf(
        CoupleQuizItem("Which snack wins my heart instantly?", listOf("Chocolate & sweets", "Chips & salty snacks", "Ice cream / gelato", "Fresh fruit & cheese")),
        CoupleQuizItem("My go-to morning energy?", listOf("Iced coffee ASAP", "Warm tea or cozy sip", "Water & slow stretch", "Sleep 10 more minutes")),
        CoupleQuizItem("What makes me feel most loved?", listOf("Sweet words & notes", "Quality unhurried time", "Little thoughtful acts", "Big warm hugs")),
        CoupleQuizItem("Our best date energy?", listOf("Stay home in pajamas", "Dress up & go out", "Spontaneous road trip", "Try something creative")),
        CoupleQuizItem("When I'm stressed, what helps most?", listOf("Listen & validate me", "Make me laugh hard", "Bring me comfort food", "Distract me on a call")),
        CoupleQuizItem("Dream weekend sleep schedule?", listOf("Early sunrise walk", "Sleep past noon", "Afternoon power nap", "Late-night movie marathon")),
        CoupleQuizItem("My love-song mood?", listOf("Soft acoustic ballad", "Upbeat pop banger", "Late-night R&B", "Throwback nostalgia")),
        CoupleQuizItem("First thing I pack for a trip?", listOf("Headphones & charger", "Extra cozy hoodie", "Snacks for the road", "Camera / perfume"))
    )

    val TruthOrDareList = listOf(
        TruthOrDareItem("Truth", "What's one moment this week when you wished I was right next to you?"),
        TruthOrDareItem("Dare", "Draw a tiny doodle of how I make you feel on our Live Screen Widget right now!"),
        TruthOrDareItem("Truth", "What was the very first thing you noticed about me?"),
        TruthOrDareItem("Dare", "Send a 15-second voice note in chat saying 3 things you adore about me."),
        TruthOrDareItem("Truth", "Which photo of us makes your heart melt every time?"),
        TruthOrDareItem("Dare", "Send a Love Note promising one specific thing for our next date!"),
        TruthOrDareItem("Truth", "What is a cute habit of mine that you hope I never change?"),
        TruthOrDareItem("Dare", "Call your partner right now just to say one compliment and blow a kiss!"),
        TruthOrDareItem("Truth", "What song describes our vibe together right now?"),
        TruthOrDareItem("Dare", "Change your Mood & Vibe check-in to match how you feel about me today!")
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
