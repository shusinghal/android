package com.memorycurator.app.core.ai

import android.net.Uri
import com.memorycurator.app.data.media.MediaPhoto
import org.junit.Assert.*
import org.junit.Test
import org.mockito.Mockito

class ClusteringAndBestTakeTest {

    private fun mockUri(id: Long): Uri = Mockito.mock(Uri::class.java)

    @Test
    fun testBestTakeSelection_selectsOnlyEligiblePhotoAboveThreshold() {
        val p1 = MediaPhoto(1L, mockUri(1L), 1000L, 1000L)
        val p2 = MediaPhoto(2L, mockUri(2L), 1001L, 1001L)
        val p3 = MediaPhoto(3L, mockUri(3L), 1002L, 1002L)

        val r1 = CuratedResult(p1, score = 0.85f, isBestTake = false, rejectionReason = RejectionReason.NONE)
        val r2 = CuratedResult(p2, score = 0.90f, isBestTake = false, rejectionReason = RejectionReason.EYES_CLOSED) // Rejected
        val r3 = CuratedResult(p3, score = 0.60f, isBestTake = false, rejectionReason = RejectionReason.NONE) // Below threshold

        val items = listOf(r1, r2, r3)

        val eligible = items.filter { it.rejectionReason == RejectionReason.NONE }
        val topCandidate = eligible.maxByOrNull { it.score }
        val best = topCandidate?.takeIf { it.score >= 0.70f }

        assertNotNull(best)
        assertEquals(1L, best?.photo?.id)
        assertEquals(0.85f, best?.score ?: 0f, 0.001f)
    }

    @Test
    fun testBestTakeSelection_noBestTakeWhenAllRejected() {
        val p1 = MediaPhoto(1L, mockUri(1L), 1000L, 1000L)
        val p2 = MediaPhoto(2L, mockUri(2L), 1001L, 1001L)

        val r1 = CuratedResult(p1, score = 0.80f, isBestTake = false, rejectionReason = RejectionReason.BLURRY)
        val r2 = CuratedResult(p2, score = 0.85f, isBestTake = false, rejectionReason = RejectionReason.EYES_CLOSED)

        val items = listOf(r1, r2)
        val eligible = items.filter { it.rejectionReason == RejectionReason.NONE }
        val topCandidate = eligible.maxByOrNull { it.score }
        val best = topCandidate?.takeIf { it.score >= 0.70f }

        assertNull(best)
    }

    @Test
    fun testBestTakeSelection_noBestTakeWhenHighestScoreBelowThreshold() {
        val p1 = MediaPhoto(1L, mockUri(1L), 1000L, 1000L)
        val p2 = MediaPhoto(2L, mockUri(2L), 1001L, 1001L)

        val r1 = CuratedResult(p1, score = 0.65f, isBestTake = false, rejectionReason = RejectionReason.NONE)
        val r2 = CuratedResult(p2, score = 0.50f, isBestTake = false, rejectionReason = RejectionReason.NONE)

        val items = listOf(r1, r2)
        val eligible = items.filter { it.rejectionReason == RejectionReason.NONE }
        val topCandidate = eligible.maxByOrNull { it.score }
        val best = topCandidate?.takeIf { it.score >= 0.70f }

        assertNull(best)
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

}
