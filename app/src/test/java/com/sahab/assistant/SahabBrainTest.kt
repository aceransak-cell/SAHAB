package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SahabBrainTest {
    @Test
    fun googleSearchPlanningUsesJvmSafeUtf8QueryEncoding() {
        val plan = SahabTaskPlanner.plan("ابحث عن الطقس اليوم")
        assertEquals(
            SahabTaskAction.OpenUrl(
                "https://www.google.com/search?q=%D8%A7%D9%84%D8%B7%D9%82%D8%B3%20%D8%A7%D9%84%D9%8A%D9%88%D9%85",
                "نتائج البحث"
            ),
            plan?.actions?.single()
        )
    }

    @Test
    fun understandsCurrentAppSearchParaphrase() {
        val plan = SahabTaskPlanner.plan("فتش في التطبيق الحالي عن الطقس")
        assertTrue(plan?.actions?.single() is SahabTaskAction.SearchCurrentApp)
        assertEquals("الطقس", (plan!!.actions.single() as SahabTaskAction.SearchCurrentApp).query)
    }

    @Test
    fun understandsReverseAppSearchParaphrase() {
        val plan = SahabTaskPlanner.plan("فتش عن القنوات في تيليجرام")
        assertTrue(plan?.actions?.single() is SahabTaskAction.SearchInApp)
        assertEquals("القنوات", (plan!!.actions.single() as SahabTaskAction.SearchInApp).query)
    }

    @Test
    fun understandsWritingToChatAssistant() {
        val plan = SahabTaskPlanner.plan("افتح شات جي بي تي واكتب له عن الذكاء الاصطناعي")
        assertEquals(3, plan?.actions?.size)
        assertEquals(SahabTaskAction.OpenChatGPT, plan?.actions?.first())
    }

    @Test
    fun stripsEmojiFromChatAssistantQuestion() {
        val plan = SahabTaskPlanner.plan("افتح شات جي بي تي واسأله عن الطقس ❤️")
        assertEquals(SahabTaskAction.TypeText("الطقس", true), plan?.actions?.get(1))
    }

    @Test
    fun preservesOriginalArabicQuestionWhenConjunctionIsJoined() {
        val plan = SahabTaskPlanner.plan("افتح شات جي بي تي واسأله عن السَّلَامُ، كيف حالك؟ ❤️")
        assertEquals(
            SahabTaskAction.TypeText("السَّلَامُ، كيف حالك؟", true),
            plan?.actions?.get(1)
        )
    }

    @Test
    fun stripsEmojiFromCompoundWriteAndSend() {
        val plan = SahabTaskPlanner.plan("اكتب مرحباً ❤️ ثم ارسل")
        assertEquals(SahabTaskAction.TypeText("مرحباً"), plan?.actions?.first())
    }

    @Test
    fun keepsDemonstrativeOpenCommandOutOfAppLauncherPlanner() {
        assertEquals(null, SahabTaskPlanner.plan("افتح هذا"))
        assertEquals(null, SahabTaskPlanner.plan("افتح تلك"))
    }

    @Test
    fun preservesPunctuationAndDiacriticsInCompoundMessage() {
        val plan = SahabTaskPlanner.plan("اكتب السَّلَامُ، كيف حالك؟ ثم ارسل")
        assertEquals(
            SahabTaskAction.TypeText("السَّلَامُ، كيف حالك؟"),
            plan?.actions?.first()
        )
    }

    @Test
    fun keepsSystemNavigationOutOfAppLauncherPlanner() {
        assertEquals(null, SahabTaskPlanner.plan("انتقل إلى التطبيق السابق"))
        assertEquals(null, SahabTaskPlanner.plan("افتح التطبيق السابق"))
        assertEquals(null, SahabTaskPlanner.plan("اذهب للرئيسية"))
    }

    @Test
    fun stripsNormalizedAlefMaqsuraPrepositionBeforeAppName() {
        val plan = SahabTaskPlanner.plan("افتح إلى يوتيوب")
        assertEquals(SahabTaskAction.OpenInstalledApp("يوتيوب"), plan?.actions?.single())
    }

    @Test
    fun understandsAlaFormInSearchCommands() {
        val inApp = SahabTaskPlanner.plan("دور على القنوات في تيليجرام")
        assertEquals(SahabTaskAction.SearchInApp("تيليجرام", "القنوات"), inApp?.actions?.single())
        val current = SahabTaskPlanner.plan("دور هنا على الطقس")
        assertEquals(SahabTaskAction.SearchCurrentApp("الطقس"), current?.actions?.single())
    }

    @Test
    fun understandsEnglishAppLaunchPhrases() {
        assertEquals(
            SahabTaskAction.OpenInstalledApp("youtube"),
            SahabTaskPlanner.plan("open youtube")?.actions?.single()
        )
        assertEquals(
            SahabTaskAction.OpenInstalledApp("youtube"),
            SahabTaskPlanner.plan("open the youtube app")?.actions?.single()
        )
        assertEquals(
            SahabTaskAction.OpenInstalledApp("whatsapp"),
            SahabTaskPlanner.plan("launch whatsapp")?.actions?.single()
        )
    }

    @Test
    fun keepsFeminineOrdinalOpenOutOfAppLauncherPlanner() {
        assertEquals(null, SahabTaskPlanner.plan("افتح الأولى"))
        assertEquals(null, SahabTaskPlanner.plan("اضغط على الثانية"))
    }
    @Test
    fun buildsTypedGoalForCompoundMessageWithoutLosingPayload() {
        val analysis = SahabBrain.interpret("اكتب مرحباً بالعالم ثم ارسل")

        assertEquals(
            listOf(SahabGoalOperation.ENTER_TEXT, SahabGoalOperation.SEND),
            analysis.goal.operations
        )
        assertEquals("مرحباً بالعالم", analysis.goal.payload)
        assertTrue(analysis.goal.preservesVerbatimPayload)
        assertEquals(SahabGoalRisk.NON_IDEMPOTENT, analysis.goal.risk)
        assertTrue(SahabGoalConstraint.NO_AUTOMATIC_REPLAY in analysis.goal.constraints)
        assertTrue(analysis.goal.isComplete)
    }

    @Test
    fun resolvesCurrentAppSearchAsContextDependentGoal() {
        val analysis = SahabBrain.interpret("فتش في التطبيق الحالي عن الطقس")

        assertEquals(SahabGoalOperation.SEARCH, analysis.goal.primaryOperation)
        assertEquals("التطبيق الحالي", analysis.goal.target)
        assertEquals("الطقس", analysis.goal.payload)
        assertTrue(analysis.goal.requiresFreshContext)
        assertTrue(SahabGoalConstraint.REQUIRE_FRESH_CONTEXT in analysis.goal.constraints)
        assertEquals(SahabGoalRisk.CONTEXT_DEPENDENT, analysis.goal.risk)
    }

    @Test
    fun screenReadingRequiresFreshContext() {
        val analysis = SahabBrain.interpret("اقرأ الشاشة")

        assertEquals(SahabGoalOperation.READ, analysis.goal.primaryOperation)
        assertTrue(analysis.goal.requiresFreshContext)
        assertTrue(analysis.goal.isComplete)
    }

    @Test
    fun incompleteActionDoesNotBecomeACompleteGoal() {
        val analysis = SahabBrain.interpret("افتح")

        assertTrue(analysis.requiresClarification)
        assertTrue(SahabGoalConstraint.CLARIFICATION_REQUIRED in analysis.goal.constraints)
        assertEquals(SahabGoalOperation.UNKNOWN, analysis.goal.primaryOperation)
        assertTrue(!analysis.goal.isComplete)
    }

    @Test
    fun stopListeningHasExplicitStopGoal() {
        val analysis = SahabBrain.interpret("توقف عن الاستماع")

        assertEquals(listOf(SahabGoalOperation.STOP), analysis.goal.operations)
        assertTrue(analysis.goal.isComplete)
    }

    @Test
    fun blankInputHasNoGoalOperations() {
        val analysis = SahabBrain.interpret("   ")

        assertTrue(analysis.goal.operations.isEmpty())
        assertTrue(!analysis.goal.isComplete)
    }

    @Test
    fun articleReadingGoalPreservesReadThenSummarizeOrder() {
        val analysis = SahabBrain.interpret("اقرأ المقال الحالي ولخصه")

        assertEquals(
            listOf(SahabGoalOperation.READ, SahabGoalOperation.SUMMARIZE),
            analysis.goal.operations
        )
        assertTrue(analysis.goal.requiresFreshContext)
        assertTrue(analysis.goal.isComplete)
    }

    @Test
    fun directTextEntryRetainsExactPayloadInGoalFrame() {
        val analysis = SahabBrain.interpret("اكتب مرحباً، كيف حالك؟")

        assertEquals(SahabGoalOperation.ENTER_TEXT, analysis.goal.primaryOperation)
        assertEquals("مرحباً، كيف حالك؟", analysis.goal.payload)
        assertTrue(analysis.goal.preservesVerbatimPayload)
        assertTrue(SahabGoalConstraint.PRESERVE_VERBATIM_PAYLOAD in analysis.goal.constraints)
    }

    @Test
    fun appSearchRequiresFreshTargetContext() {
        val analysis = SahabBrain.interpret("فتش عن القنوات في تيليجرام")

        assertEquals(SahabGoalOperation.SEARCH, analysis.goal.primaryOperation)
        assertEquals("تيليجرام", analysis.goal.target)
        assertEquals("القنوات", analysis.goal.payload)
        assertTrue(analysis.goal.requiresFreshContext)
    }

    @Test
    fun contactActionIsMarkedNonIdempotent() {
        val analysis = SahabBrain.interpret("اتصل بأحمد")

        assertEquals(SahabGoalOperation.CONTACT_ACTION, analysis.goal.primaryOperation)
        assertEquals("احمد", analysis.goal.target)
        assertEquals(SahabGoalRisk.NON_IDEMPOTENT, analysis.goal.risk)
    }

    @Test
    fun linearPlanBuildsExplicitOrderedDependencies() {
        val plan = SahabTaskPlanner.plan("افتح شات جي بي تي واكتب له عن الذكاء الاصطناعي")!!

        val validation = plan.graph.validate(plan.actions)

        assertTrue(validation.isValid)
        assertEquals(plan.actions, validation.orderedSteps.map { it.action })
        assertTrue(validation.orderedSteps.first().dependencies.isEmpty())
        assertEquals(setOf(validation.orderedSteps[0].id), validation.orderedSteps[1].dependencies)
    }

    @Test
    fun dependencyGraphSupportsBranchesAndJoinsWithStableOrder() {
        val open = SahabTaskAction.OpenChatGPT
        val type = SahabTaskAction.TypeText("السؤال", true)
        val search = SahabTaskAction.SearchCurrentApp("الطقس")
        val send = SahabTaskAction.SendMessage
        val graph = SahabTaskGraph(
            listOf(
                SahabTaskStep("send", send, setOf("type", "search")),
                SahabTaskStep("search", search, setOf("open")),
                SahabTaskStep("open", open),
                SahabTaskStep("type", type, setOf("open"))
            )
        )

        val validation = graph.validate(listOf(open, type, search, send))

        assertTrue(validation.isValid)
        assertEquals(listOf(open, search, type, send), validation.orderedSteps.map { it.action })
    }

    @Test
    fun dependencyGraphRejectsMissingPrerequisites() {
        val graph = SahabTaskGraph(
            listOf(SahabTaskStep("send", SahabTaskAction.SendMessage, setOf("missing")))
        )

        val validation = graph.validate()

        assertTrue(!validation.isValid)
        assertTrue(SahabTaskGraphIssue.MISSING_DEPENDENCY in validation.issues)
    }

    @Test
    fun dependencyGraphRejectsCycles() {
        val graph = SahabTaskGraph(
            listOf(
                SahabTaskStep("first", SahabTaskAction.OpenChatGPT, setOf("second")),
                SahabTaskStep("second", SahabTaskAction.SendMessage, setOf("first"))
            )
        )

        val validation = graph.validate()

        assertTrue(!validation.isValid)
        assertTrue(SahabTaskGraphIssue.CYCLE in validation.issues)
        assertTrue(validation.orderedSteps.isEmpty())
    }

    @Test
    fun dependencyGraphRejectsDuplicateAndSelfReferencingStepIds() {
        val duplicate = SahabTaskGraph(
            listOf(
                SahabTaskStep("same", SahabTaskAction.OpenChatGPT),
                SahabTaskStep("same", SahabTaskAction.SendMessage)
            )
        )
        val selfReference = SahabTaskGraph(
            listOf(SahabTaskStep("loop", SahabTaskAction.OpenChatGPT, setOf("loop")))
        )

        assertTrue(SahabTaskGraphIssue.DUPLICATE_STEP_ID in duplicate.validate().issues)
        assertTrue(SahabTaskGraphIssue.SELF_DEPENDENCY in selfReference.validate().issues)
    }

    @Test
    fun taskPlanRejectsGraphThatDoesNotRepresentItsActions() {
        val plan = SahabTaskPlan(
            "خطة غير متطابقة",
            listOf(SahabTaskAction.OpenChatGPT),
            SahabTaskGraph(listOf(SahabTaskStep("send", SahabTaskAction.SendMessage)))
        )

        assertEquals(null, plan.orderedActionsOrNull())
        assertTrue(SahabTaskGraphIssue.ACTION_MISMATCH in plan.graph.validate(plan.actions).issues)
    }

    @Test
    fun taskPlanUsesTopologicalOrderInsteadOfDeclarationOrder() {
        val first = SahabTaskAction.OpenChatGPT
        val second = SahabTaskAction.TypeText("نص", true)
        val third = SahabTaskAction.SendMessage
        val plan = SahabTaskPlan(
            "خطة معتمدة على ترتيب الاعتماديات",
            listOf(first, second, third),
            SahabTaskGraph(
                listOf(
                    SahabTaskStep("third", third, setOf("second")),
                    SahabTaskStep("first", first),
                    SahabTaskStep("second", second, setOf("first"))
                )
            )
        )

        assertEquals(listOf(first, second, third), plan.orderedActionsOrNull())
    }


    @Test
    fun decomposesExplicitSequentialGoalIntoValidatedDependencies() {
        val plan = SahabTaskPlanner.plan(
            "افتح يوتيوب ثم ابحث عن القنوات في تيليجرام"
        )!!

        assertEquals(
            listOf(
                SahabTaskAction.OpenInstalledApp("يوتيوب"),
                SahabTaskAction.SearchInApp("تيليجرام", "القنوات")
            ),
            plan.orderedActionsOrNull()
        )
        val validation = plan.graph.validate(plan.actions)
        assertTrue(validation.isValid)
        assertEquals(2, validation.orderedSteps.size)
        assertEquals(
            setOf(validation.orderedSteps.first().id),
            validation.orderedSteps.last().dependencies
        )
    }

    @Test
    fun decomposesMultipleGoalClausesInSpokenOrder() {
        val plan = SahabTaskPlanner.plan(
            "افتح يوتيوب ثم افتح تيليجرام ثم ابحث عن القنوات في تيليجرام"
        )!!

        assertEquals(3, plan.actions.size)
        assertEquals(
            listOf(
                SahabTaskAction.OpenInstalledApp("يوتيوب"),
                SahabTaskAction.OpenInstalledApp("تيليجرام"),
                SahabTaskAction.SearchInApp("تيليجرام", "القنوات")
            ),
            plan.orderedActionsOrNull()
        )
        assertTrue(plan.graph.validate(plan.actions).isValid)
    }

    @Test
    fun compoundGoalIsRejectedWhenAnyClauseIsNotUnderstood() {
        assertEquals(
            null,
            SahabTaskPlanner.plan("افتح يوتيوب ثم نفذ شيئاً غير مدعوم")
        )
    }

    @Test
    fun explicitDecompositionDoesNotSplitVerbatimTextOnConjunction() {
        val plan = SahabTaskPlanner.plan("اكتب البحث والتطوير ثم ارسل")!!

        assertEquals(
            listOf(
                SahabTaskAction.TypeText("البحث والتطوير"),
                SahabTaskAction.SendMessage
            ),
            plan.actions
        )
    }


    @Test
    fun keepsSequenceWordInsideSingleWebSearchQueryWhenDecompositionIsNotValid() {
        val plan = SahabTaskPlanner.plan("ابحث عن العلم ثم العمل")!!

        val action = plan.actions.single() as SahabTaskAction.OpenUrl
        assertTrue(action.url.startsWith("https://www.google.com/search?q="))
    }


    @Test
    fun brainPublishesDecomposedGoalOperationsAndDependencyGraph() {
        val analysis = SahabBrain.interpret(
            "افتح يوتيوب ثم ابحث عن القنوات في تيليجرام"
        )

        assertEquals(
            listOf(SahabGoalOperation.OPEN_APPLICATION, SahabGoalOperation.SEARCH),
            analysis.goal.operations
        )
        assertEquals("يوتيوب", analysis.goal.target)
        assertEquals("القنوات", analysis.goal.payload)
        assertTrue(analysis.taskPlan?.graph?.validate(analysis.taskPlan.actions)?.isValid == true)
    }


    @Test
    fun infersAppLaunchPrerequisiteEvenWhenSearchWasMentionedFirst() {
        val plan = SahabTaskPlanner.plan(
            "ابحث عن القنوات في تيليجرام وافتح تيليجرام"
        )!!

        assertEquals(
            listOf(
                SahabTaskAction.SearchInApp("تيليجرام", "القنوات"),
                SahabTaskAction.OpenInstalledApp("تيليجرام")
            ),
            plan.actions
        )
        assertEquals(
            listOf(
                SahabTaskAction.OpenInstalledApp("تيليجرام"),
                SahabTaskAction.SearchInApp("تيليجرام", "القنوات")
            ),
            plan.orderedActionsOrNull()
        )
    }

    @Test
    fun brainReportsInferredPrerequisiteOrderInGoalFrame() {
        val analysis = SahabBrain.interpret(
            "ابحث عن القنوات في تيليجرام وافتح تيليجرام"
        )

        assertEquals(
            listOf(SahabGoalOperation.OPEN_APPLICATION, SahabGoalOperation.SEARCH),
            analysis.goal.operations
        )
        assertEquals("تيليجرام", analysis.goal.target)
        assertEquals("القنوات", analysis.goal.payload)
    }

    @Test
    fun foregroundChatGptDoesNotNeedAnotherLaunchRequest() {
        assertEquals(false, ForegroundAppLaunchPolicy.shouldLaunch(true))
        assertEquals(true, ForegroundAppLaunchPolicy.shouldLaunch(false))
    }


    @Test
    fun explicitThenKeepsSpokenOrderEvenWhenItDiffersFromInferredPrerequisites() {
        val plan = SahabTaskPlanner.plan(
            "ابحث عن القنوات في تيليجرام ثم افتح تيليجرام"
        )!!

        assertEquals(
            listOf(
                SahabTaskAction.SearchInApp("تيليجرام", "القنوات"),
                SahabTaskAction.OpenInstalledApp("تيليجرام")
            ),
            plan.orderedActionsOrNull()
        )
    }


    @Test
    fun expandsSearchAcrossMultipleKnownAppsIntoSeparateActions() {
        val plan = SahabTaskPlanner.plan(
            "ابحث عن الذكاء الاصطناعي في تيليجرام ويوتيوب"
        )!!

        assertEquals(
            listOf(
                SahabTaskAction.SearchInApp("تيليجرام", "الذكاء الاصطناعي"),
                SahabTaskAction.SearchInApp("يوتيوب", "الذكاء الاصطناعي")
            ),
            plan.orderedActionsOrNull()
        )
        assertTrue(plan.graph.validate(plan.actions).isValid)
    }

    @Test
    fun supportsMultiSourceSearchWithSourcesBeforeQuery() {
        val plan = SahabTaskPlanner.plan(
            "ابحث في تيليجرام ويوتيوب عن الذكاء الاصطناعي"
        )!!

        assertEquals(
            listOf(
                SahabTaskAction.SearchInApp("تيليجرام", "الذكاء الاصطناعي"),
                SahabTaskAction.SearchInApp("يوتيوب", "الذكاء الاصطناعي")
            ),
            plan.actions
        )
    }

    @Test
    fun refusesToGuessUnknownSourceInMultiSourceSearch() {
        assertEquals(
            null,
            SahabTaskPlanner.plan("ابحث عن الذكاء الاصطناعي في تيليجرام وتطبيق غير معروف")
        )
    }

    @Test
    fun goalFrameRetainsEachSourceAndItsRequiredSearchEvidence() {
        val analysis = SahabBrain.interpret(
            "ابحث عن الذكاء الاصطناعي في تيليجرام ويوتيوب"
        )

        assertTrue(analysis.goal.isComplete)
        assertEquals(
            listOf(SahabGoalOperation.SEARCH, SahabGoalOperation.SEARCH),
            analysis.goal.operations
        )
        assertEquals(
            listOf("تيليجرام", "يوتيوب"),
            analysis.goal.requirements.map { it.target }
        )
        assertEquals(
            listOf("الذكاء الاصطناعي", "الذكاء الاصطناعي"),
            analysis.goal.requirements.map { it.input }
        )
        assertTrue(
            analysis.goal.requirements.all {
                it.requiredEvidence == SahabRequiredEvidence.SEARCH_RESULTS_VISIBLE &&
                    it.preconditions == setOf(SahabRequiredEvidence.APP_IN_FOREGROUND)
            }
        )
        assertEquals(
            SahabRequiredEvidence.SEARCH_RESULTS_VISIBLE,
            analysis.goal.finalRequiredEvidence
        )
    }

    @Test
    fun goalRequirementsPreserveDependenciesAndIrreversibleFinalOutcome() {
        val analysis = SahabBrain.interpret(
            "افتح شات جي بي تي واكتب له عن الذكاء الاصطناعي ثم ارسل"
        )

        val requirements = analysis.goal.requirements
        assertEquals(3, requirements.size)
        assertEquals(SahabRequiredEvidence.APP_IN_FOREGROUND, requirements[0].requiredEvidence)
        assertEquals(SahabRequiredEvidence.TEXT_VISIBLE_IN_FIELD, requirements[1].requiredEvidence)
        assertEquals(
            setOf(requirements[1].stepId),
            requirements[2].dependsOn
        )
        assertEquals(
            setOf(SahabRequiredEvidence.TEXT_VISIBLE_IN_FIELD),
            requirements[2].preconditions
        )
        assertEquals(
            SahabRequiredEvidence.MESSAGE_VISIBLE_AFTER_SEND,
            analysis.goal.finalRequiredEvidence
        )
        assertEquals(SahabGoalRisk.NON_IDEMPOTENT, analysis.goal.risk)
    }


    @Test
    fun unresolvedMultiSourceSearchRequestsClarificationInsteadOfWebFallback() {
        val analysis = SahabBrain.interpret(
            "ابحث عن الذكاء الاصطناعي في تيليجرام وتطبيق غير معروف"
        )

        assertTrue(analysis.requiresClarification)
        assertEquals("UNRESOLVED_SEARCH_SOURCE", analysis.clarificationReason)
        assertEquals(SahabCommand.Unknown, analysis.command)
        assertTrue(!analysis.goal.isComplete)
    }


    @Test
    fun multiSourceSearchCanBeCombinedWithAnotherExplicitGoal() {
        val plan = SahabTaskPlanner.plan(
            "ابحث عن الذكاء الاصطناعي في تيليجرام ويوتيوب ثم افتح شات جي بي تي"
        )!!

        assertEquals(3, plan.actions.size)
        assertEquals(
            listOf(
                SahabTaskAction.SearchInApp("تيليجرام", "الذكاء الاصطناعي"),
                SahabTaskAction.SearchInApp("يوتيوب", "الذكاء الاصطناعي"),
                SahabTaskAction.OpenInstalledApp("شات جي بي تي")
            ),
            plan.orderedActionsOrNull()
        )
        assertTrue(plan.graph.validate(plan.actions).isValid)
    }


    @Test
    fun unresolvedMultiSourceClauseCannotFallBackToWebSearchInsideCompoundGoal() {
        val analysis = SahabBrain.interpret(
            "ابحث عن الذكاء الاصطناعي في تيليجرام وتطبيق غير معروف ثم افتح يوتيوب"
        )

        assertEquals(null, analysis.taskPlan)
        assertEquals(SahabCommand.Unknown, analysis.command)
        assertTrue(analysis.requiresClarification)
        assertEquals("UNRESOLVED_SEARCH_SOURCE", analysis.clarificationReason)
    }

}
