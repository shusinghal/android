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
            ).supportsIntentionalExpression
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
            ).supportsIntentionalExpression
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
            confidence = 0.9f
        )

        assertTrue(assessment.summary() == "Concert | Singing | Live performance")
    }
}
