package com.memorycurator.app.core.ai

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SemanticComparisonPolicyTest {

    private fun context(
        subject: String,
        confidence: Float = 0.95f,
        composition: String = "close_up",
        environment: String = "zoo enclosure",
        activity: String = "perching",
        moment: String = "wildlife observation"
    ) = ContextAssessment(
        scene = environment,
        primarySubject = subject,
        activity = activity,
        moment = moment,
        intentionalMoment = false,
        intentionalClosedEyes = false,
        confidence = confidence,
        subjectCategory = "animal",
        subjectType = subject,
        subjectConfidence = confidence,
        composition = composition,
        environment = environment
    )

    @Test
    fun confidentParrotAndBearAreNotSemanticallyCompatible() {
        assertFalse(
            SemanticComparisonPolicy.areSubjectsCompatible(
                context("parrot"),
                context("bear")
            )
        )
    }

    @Test
    fun sameAnimalWithDifferentFramingRemainsCompatible() {
        assertTrue(
            SemanticComparisonPolicy.areSubjectsCompatible(
                context("parrot", composition = "close_up"),
                context("parrot", composition = "full_body")
            )
        )
    }

    @Test
    fun specificPrimarySubjectIsUsedWhenNanoSubjectTypeIsGeneric() {
        val blackBear = context("black bear").copy(subjectType = "animal")
        val parrot = context("parrot").copy(subjectType = "animal")
        assertFalse(SemanticComparisonPolicy.areSubjectsCompatible(blackBear, parrot))
    }

    @Test
    fun uncertainSubjectDoesNotCreateAHardClusteringBarrier() {
        assertTrue(
            SemanticComparisonPolicy.areSubjectsCompatible(
                context("parrot", confidence = 0.60f),
                context("bear", confidence = 0.96f)
            )
        )
    }

    @Test
    fun matchingSubjectAndContextScoreHigherThanDifferentActivityAndEnvironment() {
        val reference = context("parrot")
        val matching = context("parrot")
        val differentMoment = context(
            "parrot",
            composition = "wide",
            environment = "open aviary",
            activity = "flying",
            moment = "flight"
        )

        assertTrue(
            SemanticComparisonPolicy.similarity(reference, matching) >
                SemanticComparisonPolicy.similarity(reference, differentMoment)
        )
    }
}
