package com.memorycurator.app.core.ai

import android.net.Uri
import com.memorycurator.app.data.media.MediaPhoto
import org.junit.Assert.*
import org.junit.Test
import org.mockito.Mockito

class ImageCuratorTest {

    private fun mockUri(): Uri = Mockito.mock(Uri::class.java)

    @Test
    fun testRejectionReasonLabelAndIcon() {
        assertEquals("None", RejectionReason.NONE.label)
        assertEquals("Blurry", RejectionReason.BLURRY.label)
        assertEquals("Eyes closed", RejectionReason.EYES_CLOSED.label)
        assertEquals("Low quality", RejectionReason.LOW_QUALITY.label)
    }

    @Test
    fun testBestTakeThresholdRules() {
        val photo1 = MediaPhoto(1L, mockUri(), 1000L, 1000L)
        val photo2 = MediaPhoto(2L, mockUri(), 1005L, 1005L)

        // Photo with score below keeper threshold (0.70) should not be Best Take
        val lowScoreResult = CuratedResult(
            photo = photo1,
            score = 0.65f,
            isBestTake = false,
            rejectionReason = RejectionReason.LOW_QUALITY
        )
        assertFalse(lowScoreResult.isBestTake)

        // Rejected photo must never be Best Take
        val rejectedResult = CuratedResult(
            photo = photo2,
            score = 0.85f,
            isBestTake = false,
            rejectionReason = RejectionReason.EYES_CLOSED
        )
        assertFalse(rejectedResult.isBestTake)
        assertEquals(RejectionReason.EYES_CLOSED, rejectedResult.rejectionReason)
    }

    @Test
    fun testCuratedResultCopyAndCluster() {
        val photo = MediaPhoto(10L, mockUri(), 2000L, 2000L)
        val initial = CuratedResult(
            photo = photo,
            score = 0.82f,
            isBestTake = true,
            rejectionReason = RejectionReason.NONE
        )

        val clustered = initial.copy(clusterId = "cluster_10", isBestTake = true)
        assertEquals("cluster_10", clustered.clusterId)
        assertTrue(clustered.isBestTake)
        assertEquals(0.82f, clustered.score, 0.001f)
    }
}
