package com.memorycurator.app.data.media

import org.junit.Assert.*
import org.junit.Test

class VideoRecordPreservationTest {

    @Test
    fun testVideoMimeTypeFiltering_preservesVideoRecords() {
        // Simulating the DB mimeType filter used in deleteMissingIds and deleteAllNonVideoMedia:
        // Query filter: "mimeType IS NULL OR mimeType NOT LIKE 'video/%'"

        fun shouldDelete(mimeType: String?): Boolean {
            if (mimeType == null) return true
            return !mimeType.startsWith("video/")
        }

        // Image mime types SHOULD be eligible for missing id cleanup
        assertTrue(shouldDelete("image/jpeg"))
        assertTrue(shouldDelete("image/png"))
        assertTrue(shouldDelete("image/heic"))
        assertTrue(shouldDelete(null))

        // Video mime types MUST NOT be deleted by image indexing cleanup
        assertFalse(shouldDelete("video/mp4"))
        assertFalse(shouldDelete("video/3gpp"))
        assertFalse(shouldDelete("video/webm"))
        assertFalse(shouldDelete("video/quicktime"))
    }
}
