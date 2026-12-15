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
    val confidence: Float
) {
    val supportsIntentionalClosedEyes: Boolean
        get() = intentionalClosedEyes && confidence >= 0.75f

    fun summary(): String = listOf(scene, primarySubject, activity, moment)
        .filter { it.isNotBlank() }
        .distinct()
        .joinToString(" | ")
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
                Analyze this photo for a personal photo gallery. Return ONLY valid JSON:
                {
                  "scene": "short scene description",
                  "primary_subject": "main person, animal, object, or scenery",
                  "activity": "observable activity or unknown",
                  "moment": "what meaningful moment, if any, is being captured",
                  "intentional_moment": true or false,
                  "intentional_closed_eyes": true or false,
                  "confidence": number from 0.0 to 1.0
                }
                Be conservative. Do not infer relationships, identities, emotions, or events
                that are not visibly supported. Mark intentional_moment true only for a
                visibly meaningful candid, expressive, action, celebration, performance,
                ritual, interaction, or other deliberate moment. Set intentional_closed_eyes true only when closed eyes\n                are clearly visible and context strongly indicates they are deliberate (for example, prayer,\n                meditation, or sleep); otherwise keep it false. A technically imperfect
                image is not automatically a bad photo. Do not assess image sharpness,
                exposure, or technical quality in this stage.
            """.trimIndent()
            val request = GenerateContentRequest.builder(ImagePart(bitmap), TextPart(prompt)).build()
            val raw = generativeClient.generateContent(request).candidates.firstOrNull()?.text ?: return null
            val jsonText = raw.substringAfter("{", "").let { "{" + it.substringBeforeLast("}", "") + "}" }
            val json = JSONObject(jsonText)
            ContextAssessment(
                scene = json.optString("scene"),
                primarySubject = json.optString("primary_subject"),
                activity = json.optString("activity"),
                moment = json.optString("moment"),
                intentionalMoment = json.optBoolean("intentional_moment", false),
                intentionalClosedEyes = json.optBoolean("intentional_closed_eyes", false),
                confidence = json.optDouble("confidence", 0.0).toFloat().coerceIn(0f, 1f)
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
