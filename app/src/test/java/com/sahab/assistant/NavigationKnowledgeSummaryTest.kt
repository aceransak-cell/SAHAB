package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigationKnowledgeSummaryTest {

    @Test
    fun distinguishesSeedCatalogFromLiveInstalledApps() {
        val summary = NavigationKnowledgeSummary.render(
            NavigationKnowledgeStats(
                appPackageRecords = 145,
                voiceIntentTemplates = 15,
                actionSkillTemplates = 7,
                observedScreens = 0,
                learnedRecipes = 0,
                verifiedRecipes = 0
            )
        )

        assertTrue(summary.contains("حزم مرجعية: 145"))
        assertTrue(summary.contains("ليست دليلاً على أن التطبيقات مثبتة حالياً"))
        assertTrue(summary.contains("قوالب أوامر صوتية: 15"))
        assertTrue(summary.contains("مهارات تنفيذ عامة: 7"))
    }

    @Test
    fun reportsMissingRealScreenEvidenceWithoutCallingSeedRecipesVerified() {
        val summary = NavigationKnowledgeSummary.render(
            NavigationKnowledgeStats(
                appPackageRecords = 145,
                voiceIntentTemplates = 15,
                actionSkillTemplates = 7,
                observedScreens = 0,
                learnedRecipes = 0,
                verifiedRecipes = 0
            )
        )

        assertTrue(summary.contains("ملاحظات شاشات فعلية: 0"))
        assertTrue(summary.contains("وصفات تنقل متعلمة: 0"))
        assertTrue(summary.contains("وصفات موثقة: 0"))
        assertTrue(summary.contains("يجب تعلمها من الجهاز والتحقق منها"))
    }

    private val nowMillis = java.time.Instant.parse("2027-01-02T00:00:00Z").toEpochMilli()
    private val freshTimestamp = java.time.Instant.ofEpochMilli(nowMillis).toString()
    private val staleTimestamp = java.time.Instant.ofEpochMilli(nowMillis - 400L * 24 * 60 * 60 * 1000).toString()

    @Test
    fun recipePromotionRequiresRepeatedVerifiedSuccesses() {
        assertEquals("candidate", NavigationRecipePolicy.status(1, 0, freshTimestamp, nowMillis))
        assertEquals("candidate", NavigationRecipePolicy.status(3, 2, freshTimestamp, nowMillis))
        assertEquals("verified", NavigationRecipePolicy.status(5, 0, freshTimestamp, nowMillis))
        assertEquals("verified", NavigationRecipePolicy.status(4, 1, freshTimestamp, nowMillis))
    }

    @Test
    fun verifiedRecipeDemotesWhenEvidenceIsStale() {
        assertEquals("candidate", NavigationRecipePolicy.status(5, 0, staleTimestamp, nowMillis))
        assertEquals("candidate", NavigationRecipePolicy.status(5, 0, null, nowMillis))
    }

    @Test
    fun recipeIdentityIsScopedToPackageAndStructuralScreen() {
        val first = NavigationRecipePolicy.recipeId(
            "com.whatsapp",
            "search_app",
            "a".repeat(64)
        )
        val same = NavigationRecipePolicy.recipeId(
            "com.whatsapp",
            "search_app",
            "a".repeat(64)
        )
        val otherScreen = NavigationRecipePolicy.recipeId(
            "com.whatsapp",
            "search_app",
            "b".repeat(64)
        )
        val otherApp = NavigationRecipePolicy.recipeId(
            "org.telegram.messenger",
            "search_app",
            "a".repeat(64)
        )

        assertEquals(first, same)
        assertNotEquals(first, otherScreen)
        assertNotEquals(first, otherApp)
        assertTrue(first.matches(Regex("^[a-f0-9]{64}$")))
    }

    @Test
    fun reportsLiveFieldObservationCountSeparatelyFromNavigationRecipes() {
        val summary = NavigationKnowledgeSummary.render(
            NavigationKnowledgeStats(145, 15, 7, 2, 1, 0, observedFieldCandidates = 9)
        )
        assertTrue(summary.contains("حقول مرصودة فريدة: 9"))
    }

    @Test
    fun searchFieldDiscoveryUsesMetadataOrExactLearnedSearchRole() {
        assertTrue(SearchFieldDiscoveryPolicy.isSearchField("android:id/search", null))
        assertTrue(SearchFieldDiscoveryPolicy.isSearchField("حقل بحث", null))
        assertTrue(SearchFieldDiscoveryPolicy.isSearchField("", "search"))
        assertFalse(SearchFieldDiscoveryPolicy.isSearchField("message composer", "message"))
        assertFalse(SearchFieldDiscoveryPolicy.isSearchField("", "general"))
        // User-entered text is not part of this policy's input.
        assertFalse(SearchFieldDiscoveryPolicy.isSearchField("مرحبا كيف حالك", null))
    }

    @Test
    fun learnedFieldRoleRequiresRepeatedRecentObservationAndRejectsClockRollback() {
        val now = 1_800_000_000_000L
        assertTrue(FieldObservationHintPolicy.isUsable(2, now - 1_000L, now))
        assertFalse(FieldObservationHintPolicy.isUsable(1, now - 1_000L, now))
        assertFalse(FieldObservationHintPolicy.isUsable(2, now - FieldObservationHintPolicy.MAX_AGE_MILLIS - 1L, now))
        assertFalse(FieldObservationHintPolicy.isUsable(2, now + 1_000L, now))
        assertFalse(FieldObservationHintPolicy.isUsable(2, 0L, now))
    }

    @Test
    fun repeatedMessageRoleCanHelpIdentifyOnlyAnAlreadyFocusedComposerCandidate() {
        val learnedOnly = MessageComposerDiscoveryPolicy.score(
            phraseScore = 0,
            geometryScore = 0,
            hasRepeatedMessageRole = true
        )
        val unrecognized = MessageComposerDiscoveryPolicy.score(
            phraseScore = 0,
            geometryScore = 0,
            hasRepeatedMessageRole = false
        )
        val labelAndLearning = MessageComposerDiscoveryPolicy.score(
            phraseScore = 8,
            geometryScore = 0,
            hasRepeatedMessageRole = true
        )

        assertTrue(MessageComposerDiscoveryPolicy.isEligible(learnedOnly))
        assertFalse(MessageComposerDiscoveryPolicy.isEligible(unrecognized))
        assertTrue(MessageComposerDiscoveryPolicy.isEligible(labelAndLearning))
        assertTrue(MessageComposerDiscoveryPolicy.hasUniqueBest(listOf(learnedOnly, unrecognized)))
        assertFalse(MessageComposerDiscoveryPolicy.hasUniqueBest(listOf(learnedOnly, learnedOnly)))
        assertFalse(MessageComposerDiscoveryPolicy.hasUniqueBest(emptyList()))
    }

    @Test
    fun fieldObservationPolicyExcludesPasswordAndOtpAndClassifiesTransientHints() {
        val search = field(hint = "Search messages")
        val otp = field(hint = "رمز التحقق")
        val password = field(password = true)
        val disabled = field(enabled = false)
        val passwordHint = field(hint = "Password")
        val cardNumber = field(hint = "Card number")
        val pinCode = field(hint = "PIN code")
        val spinner = field(hint = "Spinner")
        val telephone = field(hint = "Telephone number")
        val hotel = field(hint = "Hotel details")

        assertTrue(FieldObservationPolicy.isSafeCandidate(search))
        assertEquals("search", FieldObservationPolicy.role(search))
        assertFalse(FieldObservationPolicy.isSafeCandidate(otp))
        assertFalse(FieldObservationPolicy.isSafeCandidate(password))
        assertFalse(FieldObservationPolicy.isSafeCandidate(disabled))
        assertFalse(FieldObservationPolicy.isSafeCandidate(passwordHint))
        assertFalse(FieldObservationPolicy.isSafeCandidate(cardNumber))
        assertFalse(FieldObservationPolicy.isSafeCandidate(pinCode))
        assertTrue(FieldObservationPolicy.isSafeCandidate(spinner))
        assertEquals("phone", FieldObservationPolicy.role(telephone))
        assertEquals("general", FieldObservationPolicy.role(hotel))
    }

    @Test
    fun persistedFieldAndScreenSignaturesDoNotDependOnLabelsOrHints() {
        val first = field(hint = "اكتب رسالة", label = "")
        val changedPrivateHint = first.copy(hint = "different transient hint", label = "private text")
        assertEquals(
            FieldObservationPolicy.fieldSignature(first),
            FieldObservationPolicy.fieldSignature(changedPrivateHint)
        )
        val base = ScreenSemanticSnapshot(
            packageName = "example.app", windowClass = "example.Main",
            capturedAtMillis = 1L, screenWidth = 400, screenHeight = 800,
            density = 1f, elements = listOf(first), truncated = false
        )
        assertEquals(
            FieldObservationPolicy.screenSignature(base),
            FieldObservationPolicy.screenSignature(base.copy(elements = listOf(changedPrivateHint)))
        )
        assertNotEquals(
            FieldObservationPolicy.screenSignature(base),
            FieldObservationPolicy.screenSignature(base.copy(screenWidth = 401))
        )
    }

    @Test
    fun appScopedRecipeRequiresEveryObservedStepToStayInStartingPackage() {
        assertTrue(
            NavigationRecipePolicy.isSingleAppSession(
                "com.whatsapp",
                listOf("com.whatsapp", "com.whatsapp"),
                "com.whatsapp"
            )
        )
    }

    @Test
    fun appScopedRecipeRejectsCrossAppDetourEvenWhenTaskReturnsToStartApp() {
        assertFalse(
            NavigationRecipePolicy.isSingleAppSession(
                "com.whatsapp",
                listOf("com.whatsapp", "org.telegram.messenger", "com.whatsapp"),
                "com.whatsapp"
            )
        )
    }

    @Test
    fun appScopedRecipeRejectsUnknownForegroundObservation() {
        assertFalse(
            NavigationRecipePolicy.isSingleAppSession(
                "com.whatsapp",
                listOf("com.whatsapp", ""),
                "com.whatsapp"
            )
        )
    }

    @Test
    fun appScopedRecipeRejectsDifferentFinalPackageAndMissingStartPackage() {
        assertFalse(
            NavigationRecipePolicy.isSingleAppSession(
                "com.whatsapp",
                listOf("com.whatsapp"),
                "org.telegram.messenger"
            )
        )
        assertFalse(
            NavigationRecipePolicy.isSingleAppSession(
                "",
                emptyList(),
                ""
            )
        )
    }

    private fun field(
        hint: String = "",
        label: String = "",
        password: Boolean = false,
        enabled: Boolean = true
    ) = ScreenElementSnapshot(
        id = "n0.1", parentId = "n0", depth = 1,
        className = "android.widget.EditText", role = "حقل إدخال",
        label = label, hint = hint, stateDescription = "",
        resourceId = "example:id/editor",
        bounds = ScreenElementBounds(10, 20, 300, 80),
        visible = true, enabled = enabled, clickable = false,
        longClickable = false, focusable = true, focused = true,
        accessibilityFocused = false, editable = true, password = password,
        checkable = false, checked = false, selected = false, scrollable = false,
        importantForAccessibility = true, actions = listOf("إدخال نص"),
        collectionInfo = null, collectionItemInfo = null, rangeInfo = null, windowId = 3
    )

    @Test
    fun fieldObservationsAreScopedToThePrimaryApplicationWindow() {
        val primary = field().copy(windowId = 3)
        val secondary = field().copy(id = "n0.2", windowId = 4)
        val snapshot = ScreenSemanticSnapshot(
            packageName = "example.app", windowClass = "example.Main",
            capturedAtMillis = 1L, screenWidth = 400, screenHeight = 800,
            density = 1f, elements = listOf(primary, secondary), truncated = false,
            windows = listOf(
                ScreenWindowDescriptor(3, 1, 0, true, true, "example.app", "example.Main", 1, false),
                ScreenWindowDescriptor(4, 1, 1, false, false, "other.app", "other.Main", 1, false)
            )
        )
        assertTrue(FieldObservationPolicy.belongsToPrimaryApp(snapshot, primary))
        assertFalse(FieldObservationPolicy.belongsToPrimaryApp(snapshot, secondary))
        assertEquals(
            FieldObservationPolicy.screenSignature(snapshot),
            FieldObservationPolicy.screenSignature(snapshot.copy(elements = listOf(primary)))
        )
    }
}
