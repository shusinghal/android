package com.memorycurator.app.core.ai

import android.content.Context
import android.graphics.*
import android.net.Uri
import android.util.Log
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.exifinterface.media.ExifInterface
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.label.ImageLabel
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import com.google.mlkit.vision.objects.DetectedObject
import com.google.mlkit.vision.objects.ObjectDetection
import com.google.mlkit.vision.objects.defaults.ObjectDetectorOptions
import com.memorycurator.app.data.media.MediaPhoto
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.*
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.sync.withLock
import kotlin.math.*

private const val KEEPER_SCORE_THRESHOLD = 0.70f

/**
 * Why it's not "just simple compare":
 * 1. Transitive Drift: If A looks like B, and B looks like C, but A doesn't look like C. 
 *    Simple comparison might group A and C erroneously. We need "Moment/Cluster" boundaries.
 * 2. Non-Linear Captures: Users often take Photo A, move slightly (Photo B), then go back 
 *    to the original spot (Photo C). Simple linear drop would keep B and lose A/C connection.
 * 3. Best-in-Set: We want the best pose from a "Pose Set", not just the better of two adjacent frames.
 */

enum class RejectionReason {
    NONE, BLURRY, EYES_CLOSED, BAD_EXPRESSION, POOR_LIGHTING, POOR_COMPOSITION, DUPLICATE, LOW_QUALITY, MANUAL, UTILITY, NO_SUBJECT;
    val label: String get() = name.replace("_", " ").lowercase().replaceFirstChar { it.uppercase() }
    val icon: ImageVector get() = when(this) {
        NONE -> Icons.Default.CheckCircle
        BLURRY -> Icons.Default.BlurOn
        EYES_CLOSED -> Icons.Default.VisibilityOff
        DUPLICATE -> Icons.Default.CopyAll
        else -> Icons.Default.ThumbDown
    }
}

enum class SubjectCategory { PEOPLE, PETS, FOOD, SCENERY, OBJECTS, UTILITY, UNCLEAR }

data class SubjectAnalysis(
    val category: SubjectCategory,
    val bounds: Rect?,
    val normalizedBounds: RectF?,
    val prominence: Float,
    val isolationScore: Float,
    val mainSubjectName: String
)

data class ScoreBreakdown(val technicalScore: Float, val expressionScore: Float, val aestheticScore: Float, val symmetryScore: Float)

data class TechnicalMetrics(
    val sharpness: Float,
    val exposureHealth: Float,
    val highlightClipped: Float,
    val shadowCrushed: Float,
    val isNightScene: Boolean = false,
    val subjectLuminance: Float = 0.5f
)

data class CuratedResult(
    val photo: MediaPhoto,
    val score: Float,
    val isBestTake: Boolean,
    val rejectionReason: RejectionReason = RejectionReason.NONE,
    val aiDescription: String = "",
    val breakdown: ScoreBreakdown? = null,
    val clusterId: String? = null,
    val mainFaceCount: Int = 0,
    val semanticContextJson: String? = null
)

internal object SemanticComparisonPolicy {
    private const val CONFIDENT_SUBJECT = 0.75f
    private val genericTypes = setOf(
        "animal", "animals", "wildlife", "bird", "mammal", "fish", "reptile",
        "insect", "person", "people", "human", "object", "scenery", "multiple", "unknown"
    )

    fun areSubjectsCompatible(first: ContextAssessment?, second: ContextAssessment?): Boolean {
        if (first == null || second == null) return true
        if (first.subjectConfidence < CONFIDENT_SUBJECT || second.subjectConfidence < CONFIDENT_SUBJECT) return true

        val firstCategory = normalize(first.subjectCategory)
        val secondCategory = normalize(second.subjectCategory)
        if (firstCategory.isNotBlank() && secondCategory.isNotBlank() &&
            firstCategory != "unknown" && secondCategory != "unknown" &&
            firstCategory != "multiple" && secondCategory != "multiple" &&
            firstCategory != secondCategory
        ) return false

        val firstType = normalize(first.subjectType.ifBlank { first.primarySubject })
        val secondType = normalize(second.subjectType.ifBlank { second.primarySubject })
        val firstSpecific = firstType.isNotBlank() && firstType !in genericTypes
        val secondSpecific = secondType.isNotBlank() && secondType !in genericTypes

        return !(firstSpecific && secondSpecific &&
            firstType != secondType &&
            !firstType.contains(secondType) &&
            !secondType.contains(firstType))
    }

    fun similarity(first: ContextAssessment, second: ContextAssessment): Float {
        if (!areSubjectsCompatible(first, second)) return 0f

        val firstType = normalize(first.subjectType.ifBlank { first.primarySubject })
        val secondType = normalize(second.subjectType.ifBlank { second.primarySubject })
        val subjectSimilarity = when {
            firstType.isBlank() || secondType.isBlank() ||
                firstType == "unknown" || secondType == "unknown" -> 0.5f
            firstType == secondType -> 1f
            firstType in genericTypes || secondType in genericTypes -> 0.75f
            firstType.contains(secondType) || secondType.contains(firstType) -> 0.85f
            else -> 0.35f
        }

        val compositionSimilarity = fieldSimilarity(first.composition, second.composition, 0.45f)
        val environmentSimilarity = fieldSimilarity(first.environment.ifBlank { first.scene }, second.environment.ifBlank { second.scene }, 0.25f)
        val activitySimilarity = fieldSimilarity(first.activity, second.activity, 0.3f)
        val momentSimilarity = fieldSimilarity(first.moment, second.moment, 0.3f)

        return (
            subjectSimilarity * 0.45f +
                compositionSimilarity * 0.15f +
                environmentSimilarity * 0.15f +
                activitySimilarity * 0.15f +
                momentSimilarity * 0.10f
            ).coerceIn(0f, 1f)
    }

    private fun fieldSimilarity(first: String, second: String, mismatchScore: Float): Float {
        val a = normalize(first)
        val b = normalize(second)
        if (a.isBlank() || b.isBlank() || a == "unknown" || b == "unknown") return 0.5f
        if (a == b) return 1f
        val aTokens = a.split(' ').filter { it.isNotBlank() }.toSet()
        val bTokens = b.split(' ').filter { it.isNotBlank() }.toSet()
        val union = (aTokens union bTokens).size.coerceAtLeast(1)
        val overlap = (aTokens intersect bTokens).size.toFloat() / union
        return if (overlap > 0f) 0.5f + overlap * 0.5f else mismatchScore
    }

    private fun normalize(value: String): String =
        value.lowercase().replace('_', ' ').replace(Regex("[^a-z0-9 ]"), " ")
            .trim().replace(Regex("\\s+"), " ")
}

/**
 * Shared policy for choosing one keeper from a similarity cluster.
 * A keeper must pass both the quality threshold and all existing rejection checks.
 */
internal object BestTakePolicy {
    fun selectBestTake(
        items: List<CuratedResult>,
        threshold: Float = 0.70f
    ): CuratedResult? = items
        .asSequence()
        .filter { it.rejectionReason == RejectionReason.NONE && it.score >= threshold }
        .maxByOrNull { it.score }
}

/**
 * ML Kit eye-open probabilities can be unreliable when the face is pitched down
 * or the eyes are partially occluded. Only classify a blink when both eyes are
 * confidently closed and the face is approximately frontal.
 */
internal object EyeStatePolicy {
    private const val CLOSED_EYE_MAX = 0.15f
    private const val MAX_NEUTRAL_PITCH_DEGREES = 15f

    fun isConfidentlyClosed(
        leftEyeOpenProbability: Float?,
        rightEyeOpenProbability: Float?,
        headEulerAngleX: Float
    ): Boolean {
        if (leftEyeOpenProbability == null || rightEyeOpenProbability == null) return false
        if (kotlin.math.abs(headEulerAngleX) > MAX_NEUTRAL_PITCH_DEGREES) return false
        return leftEyeOpenProbability <= CLOSED_EYE_MAX &&
            rightEyeOpenProbability <= CLOSED_EYE_MAX
    }

    fun expressionEyeScore(
        leftEyeOpenProbability: Float?,
        rightEyeOpenProbability: Float?,
        headEulerAngleX: Float
    ): Float {
        if (leftEyeOpenProbability == null || rightEyeOpenProbability == null) return 0.7f
        if (kotlin.math.abs(headEulerAngleX) > MAX_NEUTRAL_PITCH_DEGREES) return 0.7f
        return (leftEyeOpenProbability + rightEyeOpenProbability) / 2f
    }
}

interface ImageCurator {
    suspend fun analyzePhotos(context: Context, photos: List<MediaPhoto>, isDeepAnalysis: Boolean = false, onProgress: (Int, Int) -> Unit, onResult: (CuratedResult) -> Unit = {}): List<CuratedResult>
    fun close()
}

class ImageCuratorImpl : ImageCurator {
    private val TAG = "ImageCurator"

    private val engineInitMutex = Mutex()
    // Serialize bitmap-heavy work to cap peak memory on mid-range devices.
    private val aiSemaphore = Semaphore(1)

    private val faceDetectorDelegate = lazy { FaceDetection.getClient(FaceDetectorOptions.Builder()
        .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
        .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL).build()) }
    private val faceDetector by faceDetectorDelegate
    private val labelerDelegate = lazy { ImageLabeling.getClient(ImageLabelerOptions.DEFAULT_OPTIONS) }
    private val labeler by labelerDelegate
    private val objectDetectorDelegate = lazy { ObjectDetection.getClient(ObjectDetectorOptions.Builder()
        .setDetectorMode(ObjectDetectorOptions.SINGLE_IMAGE_MODE).enableMultipleObjects().enableClassification().build()) }
    private val objectDetector by objectDetectorDelegate

    private val aestheticScorer = AestheticScorer()
    private var embeddingEngine: EmbeddingEngine? = null
    private var nimaEngine: NIMAEngine? = null
    private var nanoEngine: GeminiNanoEngine? = null
    private var faceIdentityEngine: FaceIdentityEngine? = null

    private data class PhotoMetadata(
        val labels: Set<String>,
        val dateTaken: Long,
        val visualEmbedding: FloatArray,
        val faceEmbeddings: List<FloatArray>,
        val backgroundSig: FloatArray, // Disentangled Scene Signature
        val fullSig: FloatArray, // Full Image Palette Signature
        val isPortrait: Boolean,
        val semanticContext: ContextAssessment?
    )

    override suspend fun analyzePhotos(
        context: Context,
        photos: List<MediaPhoto>,
        isDeepAnalysis: Boolean,
        onProgress: (Int, Int) -> Unit,
        onResult: (CuratedResult) -> Unit
    ): List<CuratedResult> = withContext(Dispatchers.Default) {

        if (isDeepAnalysis) {
            engineInitMutex.withLock {
                if (embeddingEngine == null) embeddingEngine = EmbeddingEngine(context)
                if (nimaEngine == null) nimaEngine = NIMAEngine(context)
                if (nanoEngine == null) nanoEngine = GeminiNanoEngine(context)
                if (faceIdentityEngine == null) faceIdentityEngine = FaceIdentityEngine(context)
            }
        }

        val metadataCache = ConcurrentHashMap<Long, PhotoMetadata>()
        val progressCounter = AtomicInteger(0)

        // Pass 1: Analysis and Embedding Extraction
        val analyzedResults = photos.map { photo ->
            async {
                aiSemaphore.withPermit {
                    var orientedBitmap: Bitmap? = null
                    try {
                        orientedBitmap = loadOrientedBitmap(context, photo.contentUri, 1920, 1080)
                        val imgW = orientedBitmap.width; val imgH = orientedBitmap.height
                        val image = InputImage.fromBitmap(orientedBitmap, 0)

                        val allFaces = faceDetector.process(image).await()
                        val labels = labeler.process(image).await()
                        val detectedObjects = runCatching { objectDetector.process(image).await() }.getOrDefault(emptyList())

                        val mainFaces = allFaces.filter { 
                            val area = (it.boundingBox.width().toFloat() / imgW) * (it.boundingBox.height().toFloat() / imgH)
                            area > 0.015f 
                        }.sortedByDescending { it.boundingBox.width() }.take(4)

                        val subject = extractSubjectAnalysis(photo, labels, mainFaces, detectedObjects, imgW.toFloat(), imgH.toFloat())

                        // Stage A/B: establish scene and subject context before technical scoring.
                        // Gemini Nano is optional and on-device; unsupported devices fall back to
                        // the ML Kit labels, object detections, and face observations above.
                        val semanticContext = if (isDeepAnalysis) {
                            nanoEngine?.analyzeContext(orientedBitmap)
                        } else null

                        // Stage C: technical metrics are evaluated only after context extraction.
                        val tech = calculateTechnicalMetrics(orientedBitmap, subject)
                        
                        val clampedBounds = subject.bounds?.let { 
                            Rect(max(0, it.left), max(0, it.top), min(imgW, it.right), min(imgH, it.bottom)) 
                        }
                        
                        val colorLabels = extractColorLabels(orientedBitmap, clampedBounds)
                        val allLabels = (labels.map { it.text } + colorLabels).toSet()

                        // Feature Extraction
                        val backgroundSig = computeImageSignature(orientedBitmap, clampedBounds, excludeSubject = true)
                        val fullSig = computeImageSignature(orientedBitmap, clampedBounds, excludeSubject = false)
                        val visualEmb = if (isDeepAnalysis) embeddingEngine?.extractEmbedding(orientedBitmap) ?: FloatArray(0) else FloatArray(0)
                        val faceEmbs = if (isDeepAnalysis) mainFaces.map { 
                            val r = it.boundingBox
                            val c = Rect(max(0, r.left), max(0, r.top), min(imgW, r.right), min(imgH, r.bottom))
                            faceIdentityEngine?.extractFaceEmbedding(orientedBitmap, c) ?: FloatArray(0) 
                        } else emptyList()

                        metadataCache[photo.id] = PhotoMetadata(
                            allLabels, photo.dateTaken, visualEmb, faceEmbs,
                            backgroundSig, fullSig, mainFaces.isNotEmpty(), semanticContext
                        )

                        val aestheticResult = aestheticScorer.calculateAestheticScore(orientedBitmap, mainFaces, labels, clampedBounds, isDeepAnalysis, nimaEngine)
                        val eval = evaluateSubjectAwareQuality(
                            mainFaces,
                            tech,
                            aestheticResult.overallScore,
                            aestheticResult.isIntentionalClosedEyes || semanticContext?.supportsIntentionalClosedEyes == true
                        )

                        val result = CuratedResult(
                            photo = photo, score = eval.score,
                            // Best Take is assigned only after similarity clustering.
                            isBestTake = false,
                            rejectionReason = if (eval.score < KEEPER_SCORE_THRESHOLD && eval.reason == RejectionReason.NONE) RejectionReason.LOW_QUALITY else eval.reason,
                            aiDescription = semanticContext?.paragraphText()?.takeIf { it.isNotBlank() }
                                ?: buildDescription(subject, allLabels, isDeepAnalysis, nanoEngine, orientedBitmap),
                            breakdown = eval.breakdown,
                            mainFaceCount = mainFaces.size,
                            semanticContextJson = semanticContext?.toJsonString()
                        )
                        onResult(result); result
                    } catch (e: Exception) {
                        Log.e(TAG, "Fail ${photo.id}", e)
                        CuratedResult(photo, 0f, false, RejectionReason.LOW_QUALITY, "Failed")
                    } finally {
                        orientedBitmap?.recycle()
                        onProgress(progressCounter.incrementAndGet(), photos.size)
                    }
                }
            }
        }.awaitAll()

        // Pass 2: cluster first, then publish final keeper decisions. Publishing
        // preliminary per-photo winners would briefly mark several similar photos
        // as Best Take before the cluster has been evaluated.
        val finalResults = applyDisentangledClustering(analyzedResults, metadataCache, isDeepAnalysis)
        finalResults.forEach(onResult)
        finalResults
    }

    private fun applyDisentangledClustering(results: List<CuratedResult>, cache: Map<Long, PhotoMetadata>, isDeep: Boolean): List<CuratedResult> {
        if (results.isEmpty()) return results
        val sorted = results.sortedBy { it.photo.dateTaken }
        val dsu = IntArray(sorted.size) { it }

        fun find(i: Int): Int {
            var curr = i; while (dsu[curr] != curr) { dsu[curr] = dsu[dsu[curr]]; curr = dsu[curr] }; return curr
        }

        for (i in sorted.indices) {
            val m1 = cache[sorted[i].photo.id] ?: continue
            for (j in i + 1 until sorted.size) {
                val m2 = cache[sorted[j].photo.id] ?: continue
                val timeDiff = abs(m1.dateTaken - m2.dateTaken)

                /* FORMERLY: Temporal boundary truncation (10 minutes = 600_000ms).
                 * Commented out per user requirement to cluster purely on visual & background similarity
                 * across the session/day without time boundary cutoffs.
                 * if (timeDiff > 600_000L) break
                 */

                // Clustering Rule: High Affinity groups them
                if (calculateDisentangledAffinity(m1, m2, timeDiff, isDeep) >= 0.48f) {
                    val rI = find(i); val rJ = find(j)
                    if (rI != rJ) {
                        // Complete-link guard: weak similarity chains cannot merge dissimilar endpoints.
                        val left = sorted.indices.filter { find(it) == rI }
                        val right = sorted.indices.filter { find(it) == rJ }
                        val compatible = left.all { li ->
                            right.all { ri ->
                                val a = cache[sorted[li].photo.id]
                                val b = cache[sorted[ri].photo.id]
                                a != null && b != null &&
                                    calculateDisentangledAffinity(a, b, abs(a.dateTaken - b.dateTaken), isDeep) >= 0.48f
                            }
                        }
                        if (compatible) dsu[rI] = rJ
                    }
                }
            }
        }

        val clusters = mutableMapOf<Int, MutableList<CuratedResult>>()
        for (i in sorted.indices) clusters.getOrPut(find(i)) { mutableListOf() }.add(sorted[i])

        return clusters.values.flatMap { items ->
            if (items.size == 1) {
                val only = items.single()
                val best = BestTakePolicy.selectBestTake(items, KEEPER_SCORE_THRESHOLD)
                return@flatMap listOf(
                    only.copy(
                        clusterId = "cluster_${only.photo.id}",
                        isBestTake = best?.photo?.id == only.photo.id
                    )
                )
            }
            val eligible = items.filter { it.rejectionReason == RejectionReason.NONE }
            val topCandidate = eligible.maxByOrNull { it.score }
            val best = BestTakePolicy.selectBestTake(items, KEEPER_SCORE_THRESHOLD)
            val bestId = best?.photo?.id
            val topCandidateId = topCandidate?.photo?.id
            val cid = "cluster_${items.first().photo.id}"
            items.map { item ->
                val reason = when {
                    item.photo.id == bestId -> RejectionReason.NONE
                    item.photo.id == topCandidateId && best == null -> RejectionReason.LOW_QUALITY
                    item.rejectionReason == RejectionReason.NONE -> RejectionReason.DUPLICATE
                    else -> item.rejectionReason
                }
                item.copy(
                    clusterId = cid,
                    isBestTake = item.photo.id == bestId,
                    rejectionReason = reason
                )
            }
        }
    }

    private fun calculateDisentangledAffinity(m1: PhotoMetadata, m2: PhotoMetadata, timeDiffMs: Long, isDeep: Boolean): Float {
        // Confidently different subjects must never be merged because of a shared enclosure,
        // background, color palette, or generic ML Kit labels.
        if (!SemanticComparisonPolicy.areSubjectsCompatible(m1.semanticContext, m2.semanticContext)) return 0f

        val tempWeight = 1.0f
        val bgSim = calculateHistogramIntersection(m1.backgroundSig, m2.backgroundSig)
        val fullSim = calculateHistogramIntersection(m1.fullSig, m2.fullSig)

        // Label Jaccard similarity across semantic ML Kit scene labels
        val semantic1 = m1.labels.filterTo(HashSet()) { !it.startsWith("COLOR_") }
        val semantic2 = m2.labels.filterTo(HashSet()) { !it.startsWith("COLOR_") }
        val intersection = (semantic1 intersect semantic2).size.toFloat()
        val union = (semantic1 union semantic2).size.coerceAtLeast(1).toFloat()
        val labelSim = if (union > 0f) intersection / union else 0f

        val sceneSim = maxOf(bgSim, fullSim, (fullSim * 0.5f + labelSim * 0.5f))

        // Identity Signal
        var idSim = 0f
        if (isDeep && m1.faceEmbeddings.isNotEmpty() && m2.faceEmbeddings.isNotEmpty()) {
            for (f1 in m1.faceEmbeddings) for (f2 in m2.faceEmbeddings) {
                idSim = max(idSim, calculateCosineSimilarity(f1, f2))
            }
        }

        val visualAffinity = when {
            // Rule: Same place + same person = SAME CLUSTER
            m1.isPortrait && m2.isPortrait && idSim > 0.78f && sceneSim > 0.45f -> 0.85f * tempWeight
            // Rule: Same person + different place = NEW MOMENT
            m1.isPortrait && m2.isPortrait && idSim > 0.82f && sceneSim < 0.30f -> 0.15f
            else -> {
                val visSim = if (isDeep && m1.visualEmbedding.isNotEmpty()) calculateCosineSimilarity(m1.visualEmbedding, m2.visualEmbedding) else sceneSim
                ((visSim * 0.7f) + (sceneSim * 0.3f)) * tempWeight
            }
        }

        val context1 = m1.semanticContext
        val context2 = m2.semanticContext
        if (context1 == null || context2 == null) return visualAffinity

        // Structured subject, composition, environment, activity, and moment signals
        // contribute to affinity only when both photos have Nano assessments.
        val contextAffinity = SemanticComparisonPolicy.similarity(context1, context2)
        return (visualAffinity * 0.72f + contextAffinity * 0.28f).coerceIn(0f, 1f)
    }

    private fun evaluateSubjectAwareQuality(faces: List<Face>, tech: TechnicalMetrics, aesthetic: Float, intentionalClosedEyes: Boolean): AnalysisEvaluation {
        val techScore = (tech.sharpness * 0.7f) + (tech.exposureHealth * 0.3f)
        if (tech.sharpness < 0.12f) return AnalysisEvaluation(0.1f, RejectionReason.BLURRY, ScoreBreakdown(techScore, 0f, 0f, 0f))
        
        var exprScore = 0.8f; var eyesClosed = 0
        if (faces.isNotEmpty()) {
            var total = 0f
            for (f in faces) {
                val leftEye = f.leftEyeOpenProbability
                val rightEye = f.rightEyeOpenProbability
                val confidentlyClosed = EyeStatePolicy.isConfidentlyClosed(
                    leftEye, rightEye, f.headEulerAngleX
                )
                if (confidentlyClosed) eyesClosed++

                // A downward/tilted face is not evidence of a blink. Do not
                // penalize uncertain eye estimates for non-frontal faces.
                val eyes = EyeStatePolicy.expressionEyeScore(
                    leftEye, rightEye, f.headEulerAngleX
                )
                total += if (eyes > 0.5f) {
                    0.7f + (f.smilingProbability ?: 0f) * 0.3f
                } else {
                    eyes
                }
            }
            exprScore = total / faces.size
        }

        // Night / Astrophotography subject quality boost for sharp, well-defined night subjects
        val nightBoost = if (tech.isNightScene && tech.subjectLuminance >= 0.12f && tech.sharpness >= 0.35f) 0.18f else 0f
        val score = (((exprScore * 0.4f) + (techScore * 0.2f) + (aesthetic * 0.4f)) + nightBoost).coerceIn(0f, 1f)
        val reason = when {
            faces.isNotEmpty() && eyesClosed.toFloat() / faces.size >= 0.5f && !intentionalClosedEyes -> RejectionReason.EYES_CLOSED
            exprScore < 0.4f -> RejectionReason.BAD_EXPRESSION
            tech.exposureHealth < 0.3f && !(tech.isNightScene && tech.subjectLuminance >= 0.12f) -> RejectionReason.POOR_LIGHTING
            else -> RejectionReason.NONE
        }
        return AnalysisEvaluation(score, reason, ScoreBreakdown(techScore, exprScore, aesthetic, 0.5f))
    }

    private fun computeImageSignature(bitmap: Bitmap, subjectBounds: Rect?, excludeSubject: Boolean): FloatArray {
        val hsvHist = FloatArray(32); val w = bitmap.width; val h = bitmap.height; val skip = 10
        val hsv = FloatArray(3)
        var count = 0
        for (y in 0 until h step skip) for (x in 0 until w step skip) {
            if (excludeSubject && subjectBounds != null && subjectBounds.contains(x, y)) continue
            val p = bitmap.getPixel(x, y); Color.colorToHSV(p, hsv)
            hsvHist[(hsv[0]/360f*15).toInt().coerceIn(0,15)]++
            hsvHist[16+(hsv[1]*7).toInt().coerceIn(0,7)]++
            hsvHist[24+(hsv[2]*7).toInt().coerceIn(0,7)]++
            count++
        }
        if (count > 0) for (i in hsvHist.indices) hsvHist[i] /= count
        return hsvHist
    }

    private fun calculateTechnicalMetrics(bitmap: Bitmap, subject: SubjectAnalysis): TechnicalMetrics {
        val w = bitmap.width
        val h = bitmap.height
        val exposureStep = sqrt((w.toDouble() * h / 1000.0)).toInt().coerceAtLeast(1)

        val rawBounds = subject.bounds ?: Rect((w * 0.25f).toInt(), (h * 0.25f).toInt(), (w * 0.75f).toInt(), (h * 0.75f).toInt())
        val clampedBounds = Rect(max(0, rawBounds.left), max(0, rawBounds.top), min(w, rawBounds.right), min(h, rawBounds.bottom))

        var subjectSamples = 0
        var bgSamples = 0
        var subjectLumSum = 0.0
        var subjectCrushed = 0
        var subjectClipped = 0
        var bgCrushed = 0
        var totalClipped = 0
        var totalCrushed = 0
        var totalSamples = 0

        for (y in 0 until h step exposureStep) {
            for (x in 0 until w step exposureStep) {
                val p = bitmap.getPixel(x, y)
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                val lum = (0.299f * r + 0.587f * g + 0.114f * b) / 255.0f

                val isInsideSubject = clampedBounds.contains(x, y)
                if (isInsideSubject) {
                    subjectSamples++
                    subjectLumSum += lum
                    if (lum < 0.025f) subjectCrushed++
                    if (lum > 0.980f) subjectClipped++
                } else {
                    bgSamples++
                    if (lum < 0.025f) bgCrushed++
                }
                if (lum < 0.025f) totalCrushed++
                if (lum > 0.980f) totalClipped++
                totalSamples++
            }
        }

        val avgSubjectLum = if (subjectSamples > 0) (subjectLumSum / subjectSamples).toFloat() else 0.5f
        val bgCrushedRatio = if (bgSamples > 0) bgCrushed.toFloat() / bgSamples else 0f
        val subjectCrushedRatio = if (subjectSamples > 0) subjectCrushed.toFloat() / subjectSamples else 0f
        val subjectClippedRatio = if (subjectSamples > 0) subjectClipped.toFloat() / subjectSamples else 0f

        // Intentional Night/Astrophotography Scene Detection
        val isNightScene = bgCrushedRatio > 0.45f && (avgSubjectLum >= 0.15f || subjectClippedRatio < 0.15f)

        val exposureHealth = if (isNightScene) {
            // Night/Astro scene: dark background is intentional; score based on subject region health
            (1.0f - (subjectCrushedRatio * 1.2f + subjectClippedRatio * 1.5f)).coerceIn(0.35f, 1.0f)
        } else {
            val totalCrushedRatio = if (totalSamples > 0) totalCrushed.toFloat() / totalSamples else 0f
            val totalClippedRatio = if (totalSamples > 0) totalClipped.toFloat() / totalSamples else 0f
            (1.0f - (totalCrushedRatio * 1.2f + totalClippedRatio * 2.0f)).coerceIn(0f, 1f)
        }

        val left = max(1, clampedBounds.left)
        val top = max(1, clampedBounds.top)
        val right = min(w - 1, clampedBounds.right)
        val bottom = min(h - 1, clampedBounds.bottom)
        val sharpnessStep = max(4, sqrt((w.toDouble() * h / 30000.0)).toInt())
        var lapVar = 0.0
        var samples = 0

        if (right > left && bottom > top) {
            for (y in top until bottom step sharpnessStep) {
                for (x in left until right step sharpnessStep) {
                    val lum = getLuminance(bitmap.getPixel(x, y))
                    val laplacian =
                        getLuminance(bitmap.getPixel(x - 1, y)) +
                        getLuminance(bitmap.getPixel(x + 1, y)) +
                        getLuminance(bitmap.getPixel(x, y - 1)) +
                        getLuminance(bitmap.getPixel(x, y + 1)) - 4f * lum
                    lapVar += laplacian * laplacian
                    samples++
                }
            }
        }

        val sharpness = if (samples > 0) ((lapVar / samples) * 1000.0).toFloat().coerceIn(0f, 1f) else 0.5f
        val highlightRatio = if (totalSamples > 0) totalClipped.toFloat() / totalSamples else 0f
        val shadowRatio = if (totalSamples > 0) totalCrushed.toFloat() / totalSamples else 0f

        return TechnicalMetrics(sharpness, exposureHealth, highlightRatio, shadowRatio, isNightScene, avgSubjectLum)
    }

    private fun loadOrientedBitmap(context: Context, uri: Uri, maxW: Int, maxH: Int): Bitmap {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        var ss = 1; while ((opts.outWidth/ss) > maxW || (opts.outHeight/ss) > maxH) ss *= 2
        opts.inJustDecodeBounds = false; opts.inSampleSize = ss
        val bmp = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: throw Exception("Fail")
        val ori = context.contentResolver.openInputStream(uri)?.use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) } ?: 1
        val rot = when(ori) { 6 -> 90f; 3 -> 180f; 8 -> 270f; else -> 0f }
        return if (rot != 0f) {
            val mat = Matrix().apply { postRotate(rot) }
            Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, mat, true).also { if (it != bmp) bmp.recycle() }
        } else bmp
    }

    override fun close() {
        if (faceDetectorDelegate.isInitialized()) runCatching { faceDetector.close() }
        if (labelerDelegate.isInitialized()) runCatching { labeler.close() }
        if (objectDetectorDelegate.isInitialized()) runCatching { objectDetector.close() }
        runCatching {
            embeddingEngine?.close()
            nimaEngine?.close()
            nanoEngine?.close()
            faceIdentityEngine?.close()
        }
        embeddingEngine = null
        nimaEngine = null
        nanoEngine = null
        faceIdentityEngine = null
    }

    private fun calculateHistogramIntersection(h1: FloatArray, h2: FloatArray): Float {
        var intersect = 0f; for (i in h1.indices) intersect += min(h1[i], h2[i]); return intersect / 3f
    }

    private fun calculateCosineSimilarity(v1: FloatArray, v2: FloatArray): Float {
        if (v1.isEmpty() || v1.size != v2.size) return 0f
        var dot = 0f; var n1 = 0f; var n2 = 0f
        for (i in v1.indices) { dot += v1[i] * v2[i]; n1 += v1[i] * v1[i]; n2 += v2[i] * v2[i] }
        val den = sqrt(n1) * sqrt(n2); return if (den > 0) dot / den else 0f
    }

    private fun extractSubjectAnalysis(p: MediaPhoto, l: List<ImageLabel>, f: List<Face>, o: List<DetectedObject>, w: Float, h: Float): SubjectAnalysis {
        if (f.isNotEmpty()) {
            val b = Rect(f.minOf { it.boundingBox.left }, f.minOf { it.boundingBox.top }, f.maxOf { it.boundingBox.right }, f.maxOf { it.boundingBox.bottom })
            val n = normalizeRect(b, w, h); return SubjectAnalysis(SubjectCategory.PEOPLE, b, n, n.width() * n.height(), 0.9f, "People")
        }
        val obj = o.maxByOrNull { it.boundingBox.width() }
        if (obj != null) {
            val n = normalizeRect(obj.boundingBox, w, h); return SubjectAnalysis(SubjectCategory.OBJECTS, obj.boundingBox, n, n.width() * n.height(), 0.7f, obj.labels.firstOrNull()?.text ?: "Object")
        }
        return SubjectAnalysis(SubjectCategory.SCENERY, null, null, 1f, 0.5f, l.firstOrNull()?.text ?: "Scene")
    }

    private suspend fun buildDescription(s: SubjectAnalysis, l: Set<String>, deep: Boolean, nano: GeminiNanoEngine?, bmp: Bitmap): String {
        if (deep) nano?.generateDeepDescription(bmp)?.let { return it }
        return "${s.mainSubjectName} | ${l.filter { !it.startsWith("COLOR_") }.take(6).joinToString(", ")}"
    }

    private fun extractColorLabels(bitmap: Bitmap, bounds: Rect?): List<String> {
        val t = bounds ?: Rect(0, 0, bitmap.width, bitmap.height)
        val colors = mutableMapOf<String, Int>()
        for (iy in 0 until 5) for (ix in 0 until 5) {
            val p = bitmap.getPixel((t.left + ix * (t.width()/5)).coerceIn(0, bitmap.width - 1), (t.top + iy * (t.height()/5)).coerceIn(0, bitmap.height - 1))
            val hsv = FloatArray(3); Color.colorToHSV(p, hsv)
            val name = when { hsv[2] < 0.15f -> "Black"; hsv[1] < 0.15f -> "Gray"; hsv[0] < 20 || hsv[0] > 340 -> "Red"; hsv[0] < 50 -> "Orange"; hsv[0] < 70 -> "Yellow"; hsv[0] < 160 -> "Green"; hsv[0] < 260 -> "Blue"; else -> "Purple" }
            colors[name] = (colors[name] ?: 0) + 1
        }
        return colors.entries.sortedByDescending { it.value }.take(2).map { "COLOR_${it.key}" }
    }

    private fun getLuminance(p: Int) = (0.299f * ((p shr 16) and 0xFF) + 0.587f * ((p shr 8) and 0xFF) + 0.114f * (p and 0xFF)) / 255f
    private fun normalizeRect(r: Rect, w: Float, h: Float) = RectF(r.left / w, r.top / h, r.right / w, r.bottom / h)
    private data class AnalysisEvaluation(val score: Float, val reason: RejectionReason, val breakdown: ScoreBreakdown)
}
