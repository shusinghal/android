package com.memorycurator.app.core.ai

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContextAssessmentTest {

    @Test
    fun intentionalMomentRequiresConfidenceThreshold() {
        assertTrue(
            ContextAssessment(
                scene = "Wedding",
                primarySubject = "Two people",
                activity = "Dancing",
                moment = "Candid dance",
                intentionalMoment = true,
                intentionalClosedEyes = true,
                confidence = 0.75f
            ).supportsIntentionalClosedEyes
        )
        assertFalse(
            ContextAssessment(
                scene = "Wedding",
                primarySubject = "Two people",
                activity = "Dancing",
                moment = "Candid dance",
                intentionalMoment = true,
                intentionalClosedEyes = true,
                confidence = 0.74f
            ).supportsIntentionalClosedEyes
        )
    }

    @Test
    fun falseIntentionalFlagNeverOverridesExpressionRejection() {
        assertFalse(
            ContextAssessment(
                scene = "Street",
                primarySubject = "Person",
                activity = "Standing",
                moment = "Unknown",
                intentionalMoment = false,
                intentionalClosedEyes = false,
                confidence = 0.99f
            ).supportsIntentionalClosedEyes
        )
    }

    @Test
    fun summaryContainsOnlyNonBlankContextFields() {
        val assessment = ContextAssessment(
            scene = "Concert",
            primarySubject = "",
            activity = "Singing",
            moment = "Live performance",
            intentionalMoment = true,
            intentionalClosedEyes = false,
            confidence = 0.9f
        )

        assertTrue(assessment.summary() == "Concert | Singing | Live performance")
    }

    @Test
    fun semanticAssessmentSerializesStructuredJsonAndReadableParagraph() {
        val assessment = ContextAssessment(
            scene = "Zoo enclosure",
            primarySubject = "Parrot",
            activity = "Perching",
            moment = "Wildlife observation",
            intentionalMoment = false,
            intentionalClosedEyes = false,
            confidence = 0.93f,
            subjectCategory = "animal",
            subjectType = "parrot",
            subjectConfidence = 0.96f,
            composition = "close_up",
            framing = "head_and_body",
            subjectCount = 1,
            subjectPosition = "center",
            environment = "zoo enclosure",
            paragraph = "A parrot is perched in the center of a zoo enclosure."
        )

        val json = org.json.JSONObject(assessment.toJsonString())
        assertTrue(json.getString("subject_category") == "animal")
        assertTrue(json.getString("subject_type") == "parrot")
        assertTrue(json.getString("composition") == "close_up")
        assertTrue(json.getInt("subject_count") == 1)
        assertTrue(json.getString("paragraph") == assessment.paragraphText())
        assertTrue(assessment.paragraphText().contains("parrot"))
    }

    @Test
    fun paragraphFallsBackToStructuredFieldsWhenNanoParagraphIsBlank() {
        val assessment = ContextAssessment(
            scene = "Forest",
            primarySubject = "Bear",
            activity = "Walking",
            moment = "Unknown",
            intentionalMoment = false,
            intentionalClosedEyes = false,
            confidence = 0.82f,
            subjectCategory = "animal",
            subjectType = "bear"
        )

        assertTrue(assessment.paragraphText().contains("Main subject: Bear"))
        assertTrue(assessment.toJsonString().contains("bear"))
    }
}
