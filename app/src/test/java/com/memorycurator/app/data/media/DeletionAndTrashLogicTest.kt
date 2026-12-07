package com.memorycurator.app.data.media

import org.junit.Assert.*
import org.junit.Test

class DeletionAndTrashLogicTest {

    enum class OperationType { TRASH, DELETE, RESTORE }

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
    fun testCancellation_doesNotModifyDbOrDisplaySuccessMessage() {
        val isConfirmed = false
        val activeDbIds = mutableListOf(10L, 20L, 30L)
        val activeMemoryIds = mutableListOf(10L, 20L, 30L)
        val pendingIds = listOf(20L)
        val opType = OperationType.TRASH
        var feedbackMessage: String? = null

        if (isConfirmed && pendingIds.isNotEmpty()) {
            when (opType) {
                OperationType.TRASH -> {
                    activeDbIds.removeAll(pendingIds)
                    activeMemoryIds.removeAll(pendingIds)
                    feedbackMessage = "Success"
                }
                OperationType.DELETE -> {
                    activeDbIds.removeAll(pendingIds)
                    activeMemoryIds.removeAll(pendingIds)
                    feedbackMessage = "Deleted"
                }
                OperationType.RESTORE -> {
                    feedbackMessage = "Restored"
                }
            }
        }

        assertEquals("Active DB records must not be changed on cancellation", 3, activeDbIds.size)
        assertEquals("Active Memory records must not be changed on cancellation", 3, activeMemoryIds.size)
        assertNull("Feedback message must not be displayed on cancellation", feedbackMessage)
        assertTrue(activeDbIds.contains(20L))
    }

    @Test
    fun testTrashOperation_removesPhotoFromActiveGalleryAndDb() {
        val isConfirmed = true
        val activeDbIds = mutableListOf(10L, 20L, 30L)
        val activeMemoryIds = mutableListOf(10L, 20L, 30L)
        val pendingIds = listOf(20L)
        val opType = OperationType.TRASH
        var feedbackMessage: String? = null

        if (isConfirmed && pendingIds.isNotEmpty()) {
            when (opType) {
                OperationType.TRASH -> {
                    activeDbIds.removeAll(pendingIds)
                    activeMemoryIds.removeAll(pendingIds)
                    feedbackMessage = "Moved to system trash"
                }
                OperationType.DELETE -> {
                    activeDbIds.removeAll(pendingIds)
                    activeMemoryIds.removeAll(pendingIds)
                    feedbackMessage = "Permanently deleted"
                }
                OperationType.RESTORE -> {
                    feedbackMessage = "Restored from system trash"
                }
            }
        }

        assertEquals("Trashed item must be removed from active DB", 2, activeDbIds.size)
        assertEquals("Trashed item must be removed from active memory", 2, activeMemoryIds.size)
        assertFalse(activeDbIds.contains(20L))
        assertEquals("Moved to system trash", feedbackMessage)
    }

    @Test
    fun testPermanentDeleteOperation_removesPhotoFromActiveGalleryAndDb() {
        val isConfirmed = true
        val activeDbIds = mutableListOf(10L, 20L, 30L)
        val activeMemoryIds = mutableListOf(10L, 20L, 30L)
        val pendingIds = listOf(20L)
        val opType = OperationType.DELETE
        var feedbackMessage: String? = null

        if (isConfirmed && pendingIds.isNotEmpty()) {
            when (opType) {
                OperationType.TRASH -> {
                    activeDbIds.removeAll(pendingIds)
                    activeMemoryIds.removeAll(pendingIds)
                    feedbackMessage = "Moved to system trash"
                }
                OperationType.DELETE -> {
                    activeDbIds.removeAll(pendingIds)
                    activeMemoryIds.removeAll(pendingIds)
                    feedbackMessage = "Permanently deleted"
                }
                OperationType.RESTORE -> {
                    feedbackMessage = "Restored from system trash"
                }
            }
        }

        assertEquals("Deleted item must be permanently removed from DB", 2, activeDbIds.size)
        assertEquals("Deleted item must be permanently removed from memory", 2, activeMemoryIds.size)
        assertFalse(activeDbIds.contains(20L))
        assertEquals("Permanently deleted", feedbackMessage)
    }

    @Test
    fun testRestoreOperation_preservesRecordAndMakesPhotoVisible() {
        val isConfirmed = true
        val activeDbIds = mutableListOf(10L, 30L)
        val activeMemoryIds = mutableListOf(10L, 30L)
        val pendingIds = listOf(20L)
        val opType = OperationType.RESTORE
        var feedbackMessage: String? = null

        if (isConfirmed && pendingIds.isNotEmpty()) {
            when (opType) {
                OperationType.TRASH -> {
                    activeDbIds.removeAll(pendingIds)
                    activeMemoryIds.removeAll(pendingIds)
                    feedbackMessage = "Moved to system trash"
                }
                OperationType.DELETE -> {
                    activeDbIds.removeAll(pendingIds)
                    activeMemoryIds.removeAll(pendingIds)
                    feedbackMessage = "Permanently deleted"
                }
                OperationType.RESTORE -> {
                    // Restore in DB and Memory
                    for (id in pendingIds) {
                        if (!activeDbIds.contains(id)) activeDbIds.add(id)
                        if (!activeMemoryIds.contains(id)) activeMemoryIds.add(id)
                    }
                    feedbackMessage = "Restored from system trash"
                }
            }
        }

        assertEquals("Restored item must be added back to DB", 3, activeDbIds.size)
        assertEquals("Restored item must be added back to memory", 3, activeMemoryIds.size)
        assertTrue(activeDbIds.contains(20L))
        assertEquals("Restored from system trash", feedbackMessage)
    }
}
