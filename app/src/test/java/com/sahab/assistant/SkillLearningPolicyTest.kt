package com.sahab.assistant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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

    @Test
    fun appScopedRecipeCountersExpireStaleAndFutureEvidence() {
        val now = 100_000_000L
        val freshTimestamp = java.time.Instant.ofEpochMilli(now - 1_000L).toString()
        val staleTimestamp = java.time.Instant.ofEpochMilli(
            now - 90L * 24L * 60L * 60L * 1000L - 1L
        ).toString()
        val futureTimestamp = java.time.Instant.ofEpochMilli(now + 1_000L).toString()

        assertTrue(NavigationRecipePolicy.isEvidenceFresh(freshTimestamp, now))
        assertFalse(NavigationRecipePolicy.isEvidenceFresh(staleTimestamp, now))
        assertFalse(NavigationRecipePolicy.isEvidenceFresh(futureTimestamp, now))
        assertFalse(NavigationRecipePolicy.isEvidenceFresh("not-a-date", now))

        val reset = NavigationRecipePolicy.nextCounters(
            successes = 40,
            failures = 0,
            updatedAt = staleTimestamp,
            nowMillis = now,
            succeeded = false
        )
        assertEquals(0, reset.successes)
        assertEquals(1, reset.failures)

        val futureReset = NavigationRecipePolicy.nextCounters(
            successes = 40,
            failures = 0,
            updatedAt = futureTimestamp,
            nowMillis = now,
            succeeded = true
        )
        assertEquals(1, futureReset.successes)
        assertEquals(0, futureReset.failures)

        val malformedReset = NavigationRecipePolicy.nextCounters(
            successes = 40,
            failures = 0,
            updatedAt = "invalid",
            nowMillis = now,
            succeeded = true
        )
        assertEquals(1, malformedReset.successes)
        assertEquals(0, malformedReset.failures)
    }

    @Test
    fun appScopedRetryBudgetRequiresFreshEvidence() {
        val now = 200_000_000L
        val fresh = java.time.Instant.ofEpochMilli(now - 1L).toString()
        val stale = java.time.Instant.ofEpochMilli(
            now - 90L * 24L * 60L * 60L * 1000L - 1L
        ).toString()

        assertEquals(3, NavigationRecipePolicy.retryBudget(8, 1, fresh, now))
        assertNull(NavigationRecipePolicy.retryBudget(8, 1, stale, now))
        assertEquals("verified", NavigationRecipePolicy.status(8, 1, fresh, now))
        assertEquals("candidate", NavigationRecipePolicy.status(8, 1, stale, now))
    }

    @Test
    fun appScopedRecipeIdentitySeparatesPackageAndStartingScreen() {
        val fingerprintA = "a".repeat(64)
        val fingerprintB = "b".repeat(64)
        val base = NavigationRecipePolicy.recipeId("com.example.one", "search_app", fingerprintA)
        assertFalse(base == NavigationRecipePolicy.recipeId("com.example.two", "search_app", fingerprintA))
        assertFalse(base == NavigationRecipePolicy.recipeId("com.example.one", "search_app", fingerprintB))
        assertFalse(base == NavigationRecipePolicy.recipeId("com.example.one", "type_text", fingerprintA))
    }


    @Test
    fun appScopedRetryBudgetNeverBorrowsAnotherAppsAggregateHistory() {
        assertEquals(
            2,
            TaskRetryBudgetPolicy.select(
                hasAppScreenContext = true,
                appScopedRetryBudget = null,
                aggregateRetryBudget = 3
            )
        )
        assertEquals(
            1,
            TaskRetryBudgetPolicy.select(
                hasAppScreenContext = true,
                appScopedRetryBudget = 1,
                aggregateRetryBudget = 3
            )
        )
        assertEquals(
            3,
            TaskRetryBudgetPolicy.select(
                hasAppScreenContext = false,
                appScopedRetryBudget = null,
                aggregateRetryBudget = 3
            )
        )
    }
}
