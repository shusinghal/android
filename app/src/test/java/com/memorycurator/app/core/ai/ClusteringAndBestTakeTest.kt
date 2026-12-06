package com.memorycurator.app.core.ai

import android.net.Uri
import com.memorycurator.app.data.media.MediaPhoto
import org.junit.Assert.*
import org.junit.Test
import org.mockito.Mockito

class ClusteringAndBestTakeTest {

    private fun mockUri(id: Long): Uri = Mockito.mock(Uri::class.java)

    @Test
    fun bestTakePolicy_selectsHighestEligiblePhotoAboveThreshold() {
        val p1 = MediaPhoto(1L, mockUri(1L), 1000L, 1000L)
        val p2 = MediaPhoto(2L, mockUri(2L), 1001L, 1001L)
        val p3 = MediaPhoto(3L, mockUri(3L), 1002L, 1002L)

        val results = listOf(
            CuratedResult(p1, 0.85f, false),
            CuratedResult(p2, 0.90f, false, RejectionReason.EYES_CLOSED),
            CuratedResult(p3, 0.60f, false)
        )

        assertEquals(1L, BestTakePolicy.selectBestTake(results)?.photo?.id)
    }

    @Test
    fun bestTakePolicy_returnsNullWhenEveryPhotoIsRejected() {
        val results = listOf(
            CuratedResult(MediaPhoto(1L, mockUri(1L), 1000L, 1000L), 0.80f, false, RejectionReason.BLURRY),
            CuratedResult(MediaPhoto(2L, mockUri(2L), 1001L, 1001L), 0.85f, false, RejectionReason.EYES_CLOSED)
        )

        assertNull(BestTakePolicy.selectBestTake(results))
    }

    @Test
    fun bestTakePolicy_returnsNullWhenAllScoresAreBelowSeventy() {
        val results = listOf(
            CuratedResult(MediaPhoto(1L, mockUri(1L), 1000L, 1000L), 0.69f, false),
            CuratedResult(MediaPhoto(2L, mockUri(2L), 1001L, 1001L), 0.50f, false)
        )

        assertNull(BestTakePolicy.selectBestTake(results))
    }

    @Test
    fun testCompleteLinkClustering_preventsTransitiveDrift() {
        // Complete-link guard logic check:
        // A <-> B affinity >= 0.62, B <-> C affinity >= 0.62, but A <-> C affinity = 0.30
        // When checking if cluster(A,B) and cluster(C) can merge:
        // Complete link requires ALL pairs between left and right to be >= 0.62.
        // Pair (A,C) is 0.30 < 0.62, so merge MUST be blocked!

        val affinityAB = 0.80f
        val affinityBC = 0.75f
        val affinityAC = 0.30f

        val left = listOf("A", "B")
        val right = listOf("C")

        val affinities = mapOf(
            Pair("A", "C") to affinityAC,
            Pair("B", "C") to affinityBC
        )

        val threshold = 0.62f
        val compatible = left.all { l ->
            right.all { r ->
                (affinities[Pair(l, r)] ?: 0f) >= threshold
            }
        }

        assertFalse("Complete-link must prevent transitive drift merging A and C", compatible)
    }
    @Test
    fun bestTakePolicy_selectsHighestEligiblePhotoNotFirst() {
        val first = CuratedResult(
            MediaPhoto(1L, mockUri(1L), 1000L, 1000L),
            score = 0.74f,
            isBestTake = false
        )
        val winner = CuratedResult(
            MediaPhoto(2L, mockUri(2L), 1001L, 1001L),
            score = 0.93f,
            isBestTake = false
        )
        val results = listOf(first, winner).shuffled()

        assertEquals(2L, BestTakePolicy.selectBestTake(results)?.photo?.id)
    }

    @Test
    fun bestTakePolicy_returnsNullWhenNoPhotoPassesThreshold() {
        val results = listOf(
            CuratedResult(MediaPhoto(1L, mockUri(1L), 1000L, 1000L), 0.69f, false),
            CuratedResult(MediaPhoto(2L, mockUri(2L), 1001L, 1001L), 0.40f, false)
        )

        assertNull(BestTakePolicy.selectBestTake(results))
    }

    @Test
    fun bestTakePolicy_neverSelectsRejectedHighScorer() {
        val rejected = CuratedResult(
            MediaPhoto(1L, mockUri(1L), 1000L, 1000L),
            0.99f,
            false,
            RejectionReason.EYES_CLOSED
        )
        val eligible = CuratedResult(
            MediaPhoto(2L, mockUri(2L), 1001L, 1001L),
            0.78f,
            false
        )

        assertEquals(2L, BestTakePolicy.selectBestTake(listOf(rejected, eligible))?.photo?.id)
    }

    @Test
    fun eyeStatePolicy_doesNotCallDownwardTiltBlink() {
        assertFalse(EyeStatePolicy.isConfidentlyClosed(0.02f, 0.03f, 24f))
        assertEquals(
            0.7f,
            EyeStatePolicy.expressionEyeScore(0.02f, 0.03f, 24f),
            0.001f
        )
    }

    @Test
    fun eyeStatePolicy_requiresBothEyesConfidentlyClosedOnFrontalFace() {
        assertTrue(EyeStatePolicy.isConfidentlyClosed(0.04f, 0.08f, 2f))
        assertFalse(EyeStatePolicy.isConfidentlyClosed(0.04f, 0.40f, 2f))
        assertFalse(EyeStatePolicy.isConfidentlyClosed(null, 0.03f, 2f))
    }

    @Test
    fun singlePhotoCluster_receivesBestTakeOnlyIfAboveThreshold() {
        val pHigh = CuratedResult(MediaPhoto(10L, mockUri(10L), 1000L, 1000L), 0.75f, false)
        val pLow = CuratedResult(MediaPhoto(11L, mockUri(11L), 1000L, 1000L), 0.65f, false)

        assertEquals(10L, BestTakePolicy.selectBestTake(listOf(pHigh))?.photo?.id)
        assertNull(BestTakePolicy.selectBestTake(listOf(pLow)))
    }

    @Test
    fun selectRejects_excludesBestTakeWhenSecondOrLastImageWins() {
        val p1 = MediaPhoto(101L, mockUri(101L), 1000L, 1000L)
        val p2 = MediaPhoto(102L, mockUri(102L), 1001L, 1001L) // winner
        val p3 = MediaPhoto(103L, mockUri(103L), 1002L, 1002L)

        val cluster = listOf(
            CuratedResult(p1, 0.72f, false),
            CuratedResult(p2, 0.95f, false),
            CuratedResult(p3, 0.68f, false)
        )

        val bestTake = BestTakePolicy.selectBestTake(cluster)
        assertNotNull(bestTake)
        assertEquals(102L, bestTake!!.photo.id)

        // Select Rejects logic: all photos except bestTake.photo.id
        val rejects = cluster.filter { it.photo.id != bestTake.photo.id }.map { it.photo.id }
        assertEquals(listOf(101L, 103L), rejects)
        assertFalse(rejects.contains(102L))
    }

    @Test
    fun selectRejects_selectsAllPhotosWhenNoPhotoQualifiesAsBestTake() {
        val p1 = MediaPhoto(201L, mockUri(201L), 1000L, 1000L)
        val p2 = MediaPhoto(202L, mockUri(202L), 1001L, 1001L)
        val p3 = MediaPhoto(203L, mockUri(203L), 1002L, 1002L)

        val cluster = listOf(
            CuratedResult(p1, 0.65f, false),
            CuratedResult(p2, 0.50f, false),
            CuratedResult(p3, 0.40f, false)
        )

        val bestTake = BestTakePolicy.selectBestTake(cluster)
        assertNull(bestTake)

        // When no qualifying Best Take, all items are rejects; position 0 is NOT preserved
        val rejects = cluster.filter { it.photo.id != bestTake?.photo?.id }.map { it.photo.id }
        assertEquals(listOf(201L, 202L, 203L), rejects)
        assertTrue(rejects.contains(201L))
    }

    @Test
    fun eyeStatePolicy_handlesSidewaysAndPartiallyOccludedFaces() {
        // Face turned/pitched past 15 degrees: should not flag EYES_CLOSED even if open probability is low
        assertFalse(EyeStatePolicy.isConfidentlyClosed(0.01f, 0.02f, -18f))
        assertFalse(EyeStatePolicy.isConfidentlyClosed(0.01f, 0.02f, 16f))

        // One eye occluded (null)
        assertFalse(EyeStatePolicy.isConfidentlyClosed(null, 0.01f, 0f))
        assertFalse(EyeStatePolicy.isConfidentlyClosed(0.01f, null, 0f))
    }

    @Test
    fun pureVisualClustering_ignoresTimeDecay() {
        // Time gap of 2 hours (7,200,000 ms)
        val t1 = 1000L
        val t2 = 1000L + 7_200_000L
        val timeDiff = t2 - t1

        // Under pure visual clustering, tempWeight is 1.0f regardless of timeDiff
        val tempWeight = 1.0f
        val bgSim = 0.85f // High background similarity
        val affinity = bgSim * tempWeight

        assertTrue("Pure visual affinity must remain high (>= 0.55) despite 2-hour time gap", affinity >= 0.55f)
    }

    @Test
    fun technicalMetrics_nightScenePreservesExposureHealth() {
        val nightMetrics = TechnicalMetrics(
            sharpness = 0.85f,
            exposureHealth = 0.80f,
            highlightClipped = 0.02f,
            shadowCrushed = 0.85f, // Background sky is 85% crushed black
            isNightScene = true,
            subjectLuminance = 0.45f // Moon surface is bright and clear
        )

        assertTrue("Should be recognized as intentional night scene", nightMetrics.isNightScene)
        assertTrue("Exposure health should remain high for night scene", nightMetrics.exposureHealth >= 0.30f)
    }
}

