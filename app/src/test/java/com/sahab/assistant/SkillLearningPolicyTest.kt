package com.sahab.assistant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
class SkillLearningPolicyTest {
 @Test fun confidenceIsSmoothed() {
  assertEquals(0.5f,SkillLearningPolicy.confidence(0,0),0.001f)
  assertTrue(SkillLearningPolicy.confidence(8,1)>SkillLearningPolicy.confidence(1,8))
 }
 @Test fun retryBudgetAdaptsAfterObservations() {
  assertEquals(2,SkillLearningPolicy.retryBudget(0,0))
  assertEquals(3,SkillLearningPolicy.retryBudget(8,1))
  assertEquals(1,SkillLearningPolicy.retryBudget(1,8))
 }
 @Test fun reliabilityNeedsRepeatedSuccess() {
  assertFalse(SkillLearningPolicy.isReliable(2,0))
  assertFalse(SkillLearningPolicy.isReliable(4,0))
  assertTrue(SkillLearningPolicy.isReliable(4,1))
  assertFalse(SkillLearningPolicy.isReliable(4,2))
  assertTrue(SkillLearningPolicy.isReliable(6,2))
 }
 @Test fun negativeCountersCannotCreateReliability() {
  assertFalse(SkillLearningPolicy.isReliable(-10,20))
  assertFalse(SkillLearningPolicy.isReliable(20,-30))
 }
}
