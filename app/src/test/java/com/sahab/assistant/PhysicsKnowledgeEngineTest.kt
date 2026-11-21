package com.sahab.assistant

import org.junit.Assert.assertTrue
import org.junit.Test

class PhysicsKnowledgeEngineTest {
    @Test fun explainsNewtonSecondLaw() {
        assertTrue(PhysicsKnowledgeEngine.answer("اشرح قانون نيوتن الثاني").orEmpty().contains("F = m × a"))
    }

    @Test fun calculatesForceFromMassAndAcceleration() {
        val answer = PhysicsKnowledgeEngine.answer("احسب القوة إذا كانت الكتلة 2 كغ والتسارع 3 م/ث²").orEmpty()
        assertTrue(answer.contains("6 نيوتن"))
    }

    @Test fun calculatesKineticEnergy() {
        val answer = PhysicsKnowledgeEngine.answer("احسب الطاقة الحركية لكتلة 2 كغ وسرعة 3 م/ث").orEmpty()
        assertTrue(answer.contains("9 جول"))
    }

    @Test fun doesNotClaimToUnderstandUnmatchedPhysicsQuestions() {
        assertTrue(PhysicsKnowledgeEngine.answer("اشرح ظاهرة غير معروفة") == null)
    }
    @Test fun calculatesMomentum() {
        val answer = PhysicsKnowledgeEngine.answer("احسب الزخم لكتلة 4 كغ وسرعة 3 م/ث").orEmpty()
        assertTrue(answer.contains("12 كغ·م/ث"))
    }

    @Test fun calculatesOhmsLawVoltage() {
        val answer = PhysicsKnowledgeEngine.answer("احسب الجهد إذا كان التيار 2 والمقاومة 5").orEmpty()
        assertTrue(answer.contains("10 فولت"))
    }
}
