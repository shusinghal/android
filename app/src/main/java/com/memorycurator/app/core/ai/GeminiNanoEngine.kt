package com.memorycurator.app.core.ai

import android.content.Context
import android.graphics.Bitmap
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.prompt.*
import kotlinx.coroutines.tasks.await
import org.json.JSONObject

data class ContextAssessment(
    val scene: String,
    val primarySubject: String,
    val activity: String,
    val moment: String,
    val intentionalMoment: Boolean,
    val intentionalClosedEyes: Boolean,
    val confidence: Float,
    val subjectCategory: String = "unknown",
    val subjectType: String = "",
    val subjectConfidence: Float = confidence,
    val composition: String = "unknown",
    val framing: String = "unknown",
    val subjectCount: Int = 0,
    val subjectPosition: String = "unknown",
    val environment: String = scene,
    val paragraph: String = ""
) {
    val supportsIntentionalClosedEyes: Boolean
        get() = intentionalClosedEyes && confidence >= 0.75f

    fun summary(): String = listOf(scene, primarySubject, activity, moment)
        .filter { it.isNotBlank() }
        .distinct()
        .joinToString(" | ")

    fun paragraphText(): String = paragraph.trim().ifBlank {
        listOf(
            scene.takeIf { it.isNotBlank() }?.let { "Scene: $it" },
            primarySubject.takeIf { it.isNotBlank() }?.let { "Main subject: $it" },
            activity.takeIf { it.isNotBlank() }?.let { "Activity: $it" },
            composition.takeIf { it.isNotBlank() && !it.equals("unknown", ignoreCase = true) }?.let { "Composition: ${it.replace('_', ' ')}" },
            environment.takeIf { it.isNotBlank() && !it.equals("unknown", ignoreCase = true) }?.let { "Environment: $it" },
            moment.takeIf { it.isNotBlank() && !it.equals("unknown", ignoreCase = true) }?.let { "Moment: $it" }
        ).filterNotNull().joinToString(". ").let { if (it.isBlank()) "" else "$it." }
    }

    fun toJsonString(): String = JSONObject().apply {
        put("schema_version", 1)
        put("scene", scene)
        put("primary_subject", primarySubject)
        put("subject_category", subjectCategory)
        put("subject_type", subjectType)
        put("subject_confidence", subjectConfidence.coerceIn(0f, 1f).toDouble())
        put("composition", composition)
        put("framing", framing)
        put("subject_count", subjectCount)
        put("subject_position", subjectPosition)
        put("environment", environment)
        put("activity", activity)
        put("moment", moment)
        put("intentional_moment", intentionalMoment)
        put("intentional_closed_eyes", intentionalClosedEyes)
        put("confidence", confidence.coerceIn(0f, 1f).toDouble())
        put("paragraph", paragraphText())
    }.toString()
}

/**
 * Point 3: Gemini Nano for Deep Semantic Description (VQA)
 * Uses on-device GenAI via Android AICore with graceful fallback on unsupported hardware.
 */
class GeminiNanoEngine(private val context: Context) {
    
    private val clientDelegate = lazy {
        try {
            Generation.getClient()
        } catch (e: Exception) {
            android.util.Log.w("GeminiNano", "GenerativeModel client not available on this device: ${e.message}")
            null
        }
    }
    
    private val client: GenerativeModel? by clientDelegate

    /**
     * Stage A: understand the scene and likely moment before technical scoring.
     * A failed or unavailable on-device model returns null; callers must then
     * continue with deterministic ML Kit signals without inventing context.
     */
    suspend fun analyzeContext(bitmap: Bitmap): ContextAssessment? {
        val generativeClient = client ?: return null
        return try {
            if (generativeClient.checkStatus() != FeatureStatus.AVAILABLE) return null
            val prompt = """
                Analyze this photo independently for a personal photo gallery. Return ONLY one valid JSON object.
                Use the exact keys and types shown below:
                {
                  "schema_version": 1,
                  "scene": "short description of the visible scene",
                  "primary_subject": "most prominent subject, not merely a generic label",
                  "subject_category": "person, animal, object, scenery, multiple, or unknown",
                  "subject_type": "most specific visually supportable type, e.g. parrot, bear, dog, person",
                  "subject_confidence": 0.0,
                  "composition": "close_up, portrait, group, wide, landscape, macro, or other concise type",
                  "framing": "head_only, head_and_body, full_body, multiple_subjects, distant, or other concise framing",
                  "subject_count": 1,
                  "subject_position": "center, left, right, foreground, background, or unknown",
                  "environment": "visible setting or habitat",
                  "activity": "observable action, or unknown",
                  "moment": "what meaningful moment is visibly captured, or unknown",
                  "intentional_moment": false,
                  "intentional_closed_eyes": false,
                  "confidence": 0.0,
                  "paragraph": "one or two concise factual sentences describing the photo for a person reviewing it"
                }
                Be conservative and distinguish specific subject types. For animals, identify the visible animal
                type as specifically as the image supports; do not label every animal simply as animal. Never
                guess a species from an unclear image. If several subjects are present, identify the primary one
                and report the visible subject count. Describe composition separately from subject identity.
                Describe only visible evidence. Do not infer identity, relationships, emotions, or events that
                cannot be seen. Use confidence values from 0.0 to 1.0. Use "unknown" when uncertain.
                Mark intentional_moment true only for a visibly meaningful candid, action, celebration,
                performance, ritual, interaction, or deliberate moment. Set intentional_closed_eyes true only
                when closed eyes are clearly visible and context strongly indicates they are deliberate
                (for example, prayer, meditation, or sleep). A technically imperfect image is not automatically
                a bad photo. Do not assess sharpness, blur, exposure, noise, or technical quality in this stage.
                The paragraph must agree with the structured fields and must not add unsupported details.
            """.trimIndent()
            val request = GenerateContentRequest.builder(ImagePart(bitmap), TextPart(prompt)).build()
            val raw = generativeClient.generateContent(request).candidates.firstOrNull()?.text ?: return null
            val objectStart = raw.indexOf('{')
            val objectEnd = raw.lastIndexOf('}')
            if (objectStart < 0 || objectEnd <= objectStart) return null
            val json = JSONObject(raw.substring(objectStart, objectEnd + 1))
            if (!json.has("primary_subject") || !json.has("confidence")) return null
            ContextAssessment(
                scene = json.optString("scene", ""),
                primarySubject = json.optString("primary_subject", ""),
                activity = json.optString("activity", "unknown"),
                moment = json.optString("moment", "unknown"),
                intentionalMoment = json.optBoolean("intentional_moment", false),
                intentionalClosedEyes = json.optBoolean("intentional_closed_eyes", false),
                confidence = json.optDouble("confidence", 0.0).toFloat().coerceIn(0f, 1f),
                subjectCategory = when (json.optString("subject_category", "unknown").lowercase()) {
                    "bird", "mammal", "fish", "reptile", "insect", "wildlife" -> "animal"
                    "human", "people" -> "person"
                    "landscape", "nature" -> "scenery"
                    else -> json.optString("subject_category", "unknown").lowercase()
                },
                subjectType = json.optString("subject_type", ""),
                subjectConfidence = json.optDouble("subject_confidence", json.optDouble("confidence", 0.0)).toFloat().coerceIn(0f, 1f),
                composition = json.optString("composition", "unknown").lowercase(),
                framing = json.optString("framing", "unknown").lowercase(),
                subjectCount = json.optInt("subject_count", 0).coerceAtLeast(0),
                subjectPosition = json.optString("subject_position", "unknown").lowercase(),
                environment = json.optString("environment", json.optString("scene", "")),
                paragraph = json.optString("paragraph", "")
            )
        } catch (e: Exception) {
            android.util.Log.w("GeminiNano", "Context analysis unavailable: ${e.message}")
            null
        }
    }

    suspend fun generateDeepDescription(bitmap: Bitmap): String? {
        val generativeClient = client ?: return null
        return try {
            val status = generativeClient.checkStatus()
            if (status == FeatureStatus.AVAILABLE) {
                val prompt = "Describe this image in detail for a gallery app. " +
                             "Include subjects, their expressions, clothing colors, and the overall scene " +
                             "so I could generate a similar image with AI."
                
                val request = GenerateContentRequest.builder(
                    ImagePart(bitmap),
                    TextPart(prompt)
                ).build()
                
                val response = generativeClient.generateContent(request)
                response.candidates.firstOrNull()?.text
            } else if (status == FeatureStatus.DOWNLOADABLE) {
                null
            } else {
                null
            }
        } catch (e: Exception) {
            android.util.Log.e("GeminiNano", "Error generating description: ${e.message}")
            null
        }
    }

    fun close() {
        if (clientDelegate.isInitialized()) runCatching { client?.close() }
    }
}
