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

    @Test
    fun staleEvidenceStartsFreshInsteadOfKeepingOldConfidence() {
        val stale = SkillLearningPolicy.nextCounters(
            successes = 100,
            failures = 0,
            updatedAt = 1_000L,
            nowMillis = 90L * 24L * 60L * 60L * 1000L + 1_001L,
            succeeded = false
        )
        assertEquals(0, stale.successes)
        assertEquals(1, stale.failures)
    }

    @Test
    fun learningCountersRejectOverflowAndFutureTimestamps() {
        val overflow = SkillLearningPolicy.nextCounters(
            Int.MAX_VALUE.toLong(),
            0,
            1_000L,
            2_000L,
            true
        )
        assertEquals(Int.MAX_VALUE, overflow.successes)
        val future = SkillLearningPolicy.nextCounters(8, 0, 3_000L, 2_000L, false)
        assertEquals(0, future.successes)
        assertEquals(1, future.failures)
    }

    @Test
    fun staleEvidenceCannotRemainReliable() {
        val now = 90L * 24L * 60L * 60L * 1000L + 10_000L
        assertTrue(SkillLearningPolicy.isReliable(6, 0))
        assertFalse(SkillLearningPolicy.isReliable(6, 0, 1_000L, now))
        assertTrue(SkillLearningPolicy.isReliable(6, 0, now - 1_000L, now))
    }
}
