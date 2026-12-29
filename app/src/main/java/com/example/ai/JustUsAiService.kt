package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "JustUsAiService"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class AiQuizItem(
    val question: String,
    val options: List<String>
)

data class AiWyrItem(
    val optionA: String,
    val optionB: String
)

data class AiTruthOrDareItem(
    val type: String, // "Truth" or "Dare"
    val prompt: String
)

data class AiGamePack(
    val vibeLabel: String,
    val quizzes: List<AiQuizItem>,
    val wouldYouRather: List<AiWyrItem>,
    val truthOrDare: List<AiTruthOrDareItem>
)

data class AiMemoryCaption(
    val title: String,
    val caption: String
)

data class AiCallMomentAnalysis(
    val isSpecial: Boolean,
    val category: String, // "FUNNY", "ROMANTIC", or "NONE"
    val title: String,
    val caption: String
)

object JustUsAiService {

    private val gamePackSchema = Schema.obj(
        properties = mapOf(
            "vibeLabel" to Schema.string(description = "Short 2-3 word label describing this pack's theme"),
            "quizzes" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "question" to Schema.string(description = "Cute romantic or playful couple quiz question"),
                        "options" to Schema.array(
                            items = Schema.string(),
                            description = "Exactly 4 short answer choices"
                        )
                    )
                ),
                description = "3 couple quiz questions"
            ),
            "wouldYouRather" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "optionA" to Schema.string(description = "First playful or romantic option"),
                        "optionB" to Schema.string(description = "Second playful or romantic option")
                    )
                ),
                description = "2 Would You Rather pairs"
            ),
            "truthOrDare" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "type" to Schema.enumeration(
                            values = listOf("Truth", "Dare"),
                            description = "Whether this card is a Truth or a Dare"
                        ),
                        "prompt" to Schema.string(description = "Fun, warm, respectful couple prompt doable in person or over video call")
                    )
                ),
                description = "3 Truth or Dare prompts"
            )
        )
    )

    private val memoryCaptionSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Short poetic or sweet scrapbook title, 2 to 7 words, max 60 chars"),
            "caption" to Schema.string(description = "Heartfelt, authentic couple memory caption, 1 to 3 sentences, max 320 chars")
        )
    )

    private val callMomentSchema = Schema.obj(
        properties = mapOf(
            "isSpecial" to Schema.boolean(description = "True only if this frame shows a genuine funny, laughing, smiling, affectionate, heart-gesture, silly, or warm romantic moment"),
            "category" to Schema.enumeration(
                values = listOf("FUNNY", "ROMANTIC", "NONE"),
                description = "FUNNY for laughs/goofy expressions, ROMANTIC for warm smiles/hearts/affection, NONE for blank/blurry/neutral/away frames"
            ),
            "title" to Schema.string(description = "Short sweet title for the moment, 3 to 7 words"),
            "caption" to Schema.string(description = "One warm, natural sentence describing what makes this call moment worth remembering")
        )
    )

    private fun gamePackConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = gamePackSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private fun captionConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = memoryCaptionSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private fun callMomentConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = callMomentSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val gamePackPrimary by lazy {
        Firebase.ai.generativeModel(PRIMARY_MODEL, generationConfig = gamePackConfig(ThinkingLevel.LOW))
    }
    private val gamePackFallback by lazy {
        Firebase.ai.generativeModel(FALLBACK_MODEL, generationConfig = gamePackConfig(ThinkingLevel.MINIMAL))
    }

    private val captionPrimary by lazy {
        Firebase.ai.generativeModel(PRIMARY_MODEL, generationConfig = captionConfig(ThinkingLevel.LOW))
    }
    private val captionFallback by lazy {
        Firebase.ai.generativeModel(FALLBACK_MODEL, generationConfig = captionConfig(ThinkingLevel.MINIMAL))
    }

    private val callMomentPrimary by lazy {
        Firebase.ai.generativeModel(PRIMARY_MODEL, generationConfig = callMomentConfig(ThinkingLevel.LOW))
    }
    private val callMomentFallback by lazy {
        Firebase.ai.generativeModel(FALLBACK_MODEL, generationConfig = callMomentConfig(ThinkingLevel.MINIMAL))
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    private suspend fun streamJson(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        prompt: Content
    ): String = runWithFallback(primary, fallback) { model ->
        val buffer = StringBuilder()
        model.generateContentStream(prompt).collect { chunk ->
            buffer.append(chunk.text.orEmpty())
        }
        buffer.toString()
    }

    suspend fun generateCouplePack(
        vibe: String,
        partnerName: String
    ): Result<AiGamePack> = try {
        val cleanVibe = vibe.trim().ifBlank { "Romantic & playful" }.take(120)
        val cleanPartner = partnerName.trim().ifBlank { "my partner" }.take(40)
        val prompt = content {
            text(
                """
                Create a fresh, personalized couple games pack for a private couples app called JustUs.
                Partner name: $cleanPartner
                Requested mood/theme: $cleanVibe
                
                Requirements:
                - Keep everything warm, fun, respectful, creative, and exciting for two partners.
                - Avoid clichés and generic filler.
                - Produce 3 Couple Quiz questions (each with exactly 4 short, distinct answer options).
                - Produce 2 Would You Rather pairs (optionA vs optionB).
                - Produce 3 Truth or Dare prompts (mix of Truth and Dare, doable right now on chat or video call).
                """.trimIndent()
            )
        }
        val raw = streamJson(gamePackPrimary, gamePackFallback, prompt)
        if (raw.isBlank()) {
            Result.failure(IllegalStateException("AI returned an empty game pack. Please try again."))
        } else {
            val json = JSONObject(raw)
            val vibeLabel = json.optString("vibeLabel", cleanVibe).ifBlank { cleanVibe }
            val quizArr = json.optJSONArray("quizzes")
            val quizzes = buildList {
                if (quizArr != null) {
                    for (i in 0 until quizArr.length()) {
                        val obj = quizArr.optJSONObject(i) ?: continue
                        val q = obj.optString("question").trim()
                        val optsArr = obj.optJSONArray("options")
                        val opts = buildList {
                            if (optsArr != null) {
                                for (j in 0 until optsArr.length()) {
                                    val opt = optsArr.optString(j).trim()
                                    if (opt.isNotEmpty()) add(opt)
                                }
                            }
                        }
                        if (q.isNotEmpty() && opts.size >= 2) {
                            add(AiQuizItem(question = q, options = opts.take(4)))
                        }
                    }
                }
            }
            val wyrArr = json.optJSONArray("wouldYouRather")
            val wyrs = buildList {
                if (wyrArr != null) {
                    for (i in 0 until wyrArr.length()) {
                        val obj = wyrArr.optJSONObject(i) ?: continue
                        val a = obj.optString("optionA").trim()
                        val b = obj.optString("optionB").trim()
                        if (a.isNotEmpty() && b.isNotEmpty()) {
                            add(AiWyrItem(optionA = a, optionB = b))
                        }
                    }
                }
            }
            val todArr = json.optJSONArray("truthOrDare")
            val tods = buildList {
                if (todArr != null) {
                    for (i in 0 until todArr.length()) {
                        val obj = todArr.optJSONObject(i) ?: continue
                        val type = if (obj.optString("type").equals("Dare", ignoreCase = true)) "Dare" else "Truth"
                        val p = obj.optString("prompt").trim()
                        if (p.isNotEmpty()) {
                            add(AiTruthOrDareItem(type = type, prompt = p))
                        }
                    }
                }
            }
            if (quizzes.isEmpty() && wyrs.isEmpty() && tods.isEmpty()) {
                Result.failure(IllegalStateException("AI could not build valid game prompts. Please try again."))
            } else {
                Result.success(AiGamePack(vibeLabel, quizzes, wyrs, tods))
            }
        }
    } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "generateCouplePack timed out", e)
        Result.failure(IllegalStateException("AI generation timed out. Please try again."))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "generateCouplePack failed", e)
        Result.failure(e)
    }

    suspend fun writeMemoryCaption(
        titleHint: String,
        vibe: String,
        mediaTypeLabel: String,
        photoBitmap: Bitmap? = null
    ): Result<AiMemoryCaption> = try {
        val cleanHint = titleHint.trim().take(120)
        val cleanVibe = vibe.trim().ifBlank { "Romantic" }.take(40)
        val prompt = content {
            if (photoBitmap != null) {
                image(photoBitmap)
            }
            text(
                """
                Write a heartfelt, natural scrapbook title and caption for a private couples memory app called JustUs.
                Tone / vibe: $cleanVibe
                Media type: $mediaTypeLabel
                User notes / hint: ${cleanHint.ifBlank { "(none — base it warmly on the visual moment)" }}
                
                Rules:
                - Title must be 2 to 7 words, specific and evocative (max 60 chars).
                - Caption must be 1 to 3 natural sentences without hashtags or robotic clichés (max 320 chars).
                - If an image is attached, notice genuine details (smiles, lighting, setting, mood) naturally.
                """.trimIndent()
            )
        }
        val raw = streamJson(captionPrimary, captionFallback, prompt)
        if (raw.isBlank()) {
            Result.failure(IllegalStateException("AI returned an empty caption. Please try again."))
        } else {
            val json = JSONObject(raw)
            val title = json.optString("title").trim().take(100)
            val caption = json.optString("caption").trim().take(1000)
            if (title.isEmpty() && caption.isEmpty()) {
                Result.failure(IllegalStateException("AI could not generate a caption. Please try again."))
            } else {
                Result.success(AiMemoryCaption(title = title, caption = caption))
            }
        }
    } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "writeMemoryCaption timed out", e)
        Result.failure(IllegalStateException("Caption generation timed out. Please try again."))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "writeMemoryCaption failed", e)
        Result.failure(e)
    }

    suspend fun analyzeCallMoment(
        bitmap: Bitmap,
        partnerName: String,
        forceCapture: Boolean = false
    ): Result<AiCallMomentAnalysis> = try {
        val cleanPartner = partnerName.trim().ifBlank { "my partner" }.take(40)
        val prompt = content {
            image(bitmap)
            text(
                if (forceCapture) {
                    """
                    This is a live video call frame with $cleanPartner in a couples app called JustUs.
                    The user tapped Capture to save this moment right now!
                    Classify it as FUNNY or ROMANTIC based on the mood, and write a sweet short title (3-7 words) and one warm natural caption sentence describing the moment.
                    Set isSpecial to true.
                    """.trimIndent()
                } else {
                    """
                    Inspect this live video call snapshot with $cleanPartner in a couples app called JustUs.
                    Decide if this frame captures a genuinely memorable FUNNY or ROMANTIC moment worth saving automatically to their scrapbook!
                    - Mark isSpecial = true and category = "FUNNY" for big laughs, goofy faces, silly poses, playful surprises.
                    - Mark isSpecial = true and category = "ROMANTIC" for warm smiles, heart hand gestures, kisses blown, cozy close-ups, genuine happy eye contact.
                    - Mark isSpecial = false and category = "NONE" for neutral/blank expressions, dark/blurry screens, ceiling/wall/away frames, or looking down silently.
                    Always provide a sweet short title (3-7 words) and 1 warm sentence caption if isSpecial is true.
                    """.trimIndent()
                }
            )
        }
        val raw = streamJson(callMomentPrimary, callMomentFallback, prompt)
        if (raw.isBlank()) {
            Result.failure(IllegalStateException("AI returned an empty moment analysis."))
        } else {
            val json = JSONObject(raw)
            val category = json.optString("category", "NONE").uppercase()
            val isSpecial = forceCapture || (json.optBoolean("isSpecial", false) && (category == "FUNNY" || category == "ROMANTIC"))
            val resolvedCategory = when {
                category == "FUNNY" || category == "ROMANTIC" -> category
                forceCapture -> "ROMANTIC"
                else -> "NONE"
            }
            val title = json.optString("title").trim().take(100)
                .ifBlank {
                    if (resolvedCategory == "FUNNY") "Laughing with $cleanPartner"
                    else "Sweet moment with $cleanPartner"
                }
            val caption = json.optString("caption").trim().take(400)
                .ifBlank { "Captured live during a video call on JustUs." }
            Result.success(
                AiCallMomentAnalysis(
                    isSpecial = isSpecial,
                    category = resolvedCategory,
                    title = title,
                    caption = caption
                )
            )
        }
    } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "analyzeCallMoment timed out", e)
        Result.failure(IllegalStateException("Moment check timed out."))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "analyzeCallMoment failed", e)
        Result.failure(e)
    }
}
