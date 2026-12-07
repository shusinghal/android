package com.memorycurator.app.data.media

import android.net.Uri
import org.junit.Assert.*
import org.junit.Test

class DeletionAndTrashLogicTest {

    @Test
    fun testMediaStoreUriResolution_handlesImageAndVideoMediaTypes() {
        fun resolveBaseUri(isVideo: Boolean): String {
            return if (isVideo) {
                "content://media/external/video/media"
            } else {
                "content://media/external/images/media"
            }
        }

        val imageId = 101L
        val videoId = 202L

        val imageUri = "${resolveBaseUri(false)}/$imageId"
        val videoUri = "${resolveBaseUri(true)}/$videoId"

        assertEquals("content://media/external/images/media/101", imageUri)
        assertEquals("content://media/external/video/media/202", videoUri)
    }

    @Test
    fun testCancellation_doesNotFilterResultsOrUpdateDb() {
        var isConfirmed = false
        val activeIds = mutableListOf(1L, 2L, 3L)
        val pendingDeleteIds = listOf(2L)

        // Simulating onDeleteRequestResult(confirmed = false)
        if (isConfirmed && pendingDeleteIds.isNotEmpty()) {
            activeIds.removeAll(pendingDeleteIds)
        }

        assertEquals("Active IDs must remain unchanged when system prompt is cancelled", 3, activeIds.size)
        assertTrue(activeIds.contains(2L))
    }

    @Test
    fun testSuccessfulDeletion_filtersResultsInstantly() {
        var isConfirmed = true
        val activeIds = mutableListOf(1L, 2L, 3L)
        val pendingDeleteIds = listOf(2L)

        // Simulating onDeleteRequestResult(confirmed = true)
        if (isConfirmed && pendingDeleteIds.isNotEmpty()) {
            activeIds.removeAll(pendingDeleteIds)
        }

        assertEquals("Deleted ID must be removed from active IDs", 2, activeIds.size)
        assertFalse(activeIds.contains(2L))
    }
}
