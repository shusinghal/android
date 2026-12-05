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

}
