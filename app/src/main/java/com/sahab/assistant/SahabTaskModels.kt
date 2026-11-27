package com.sahab.assistant

sealed class SahabTaskAction {
    data object OpenChatGPT : SahabTaskAction()
    data class TypeText(val text: String, val chatComposerOnly: Boolean = false) : SahabTaskAction()
    data object SendMessage : SahabTaskAction()
    data class OpenInstalledApp(val spokenName: String) : SahabTaskAction()
    data class ClickScreenElement(val target: String) : SahabTaskAction()
    data class SearchInApp(val spokenName: String, val query: String) : SahabTaskAction()
    data class SearchCurrentApp(val query: String) : SahabTaskAction()
    data class OpenUrl(val url: String, val label: String) : SahabTaskAction()
}

/**
 * One node in a task dependency graph. Dependencies name prerequisite steps;
 * independent nodes may share the same prerequisites.
 */
data class SahabTaskStep(
    val id: String,
    val action: SahabTaskAction,
    val dependencies: Set<String> = emptySet()
)

enum class SahabTaskGraphIssue {
    EMPTY_GRAPH,
    DUPLICATE_STEP_ID,
    MISSING_DEPENDENCY,
    SELF_DEPENDENCY,
    CYCLE,
    ACTION_MISMATCH,
    TERMINAL_ACTION_NOT_LAST
}

data class SahabTaskGraphValidation(
    val orderedSteps: List<SahabTaskStep>,
    val issues: Set<SahabTaskGraphIssue>
) {
    val isValid: Boolean get() = issues.isEmpty()
}

/**
 * Directed acyclic task graph. Topological ordering is deterministic: among
 * currently-ready nodes, original declaration order wins. This does not imply
 * parallel execution; Android UI actions remain serialized by the executor.
 */
data class SahabTaskGraph(val steps: List<SahabTaskStep>) {
    fun validate(expectedActions: List<SahabTaskAction>? = null): SahabTaskGraphValidation {
        val issues = linkedSetOf<SahabTaskGraphIssue>()
        if (steps.isEmpty()) issues += SahabTaskGraphIssue.EMPTY_GRAPH

        val indexById = LinkedHashMap<String, Int>()
        steps.forEachIndexed { index, step ->
            if (step.id.isBlank() || indexById.put(step.id, index) != null) {
                issues += SahabTaskGraphIssue.DUPLICATE_STEP_ID
            }
        }

        val outgoing = List(steps.size) { mutableListOf<Int>() }
        val indegree = IntArray(steps.size)
        steps.forEachIndexed { index, step ->
            step.dependencies.forEach { dependency ->
                val dependencyIndex = indexById[dependency]
                when {
                    dependency == step.id -> issues += SahabTaskGraphIssue.SELF_DEPENDENCY
                    dependencyIndex == null -> issues += SahabTaskGraphIssue.MISSING_DEPENDENCY
                    else -> {
                        outgoing[dependencyIndex].add(index)
                        indegree[index]++
                    }
                }
            }
        }

        if (expectedActions != null && !hasSameActions(expectedActions)) {
            issues += SahabTaskGraphIssue.ACTION_MISMATCH
        }
        if (issues.isNotEmpty()) return SahabTaskGraphValidation(emptyList(), issues)

        val ready = java.util.PriorityQueue<Int>()
        indegree.forEachIndexed { index, count -> if (count == 0) ready.add(index) }
        val ordered = ArrayList<SahabTaskStep>(steps.size)
        while (ready.isNotEmpty()) {
            val index = ready.remove()
            ordered += steps[index]
            outgoing[index].forEach { dependent ->
                indegree[dependent]--
                if (indegree[dependent] == 0) ready.add(dependent)
            }
        }

        if (ordered.size != steps.size) {
            issues += SahabTaskGraphIssue.CYCLE
            return SahabTaskGraphValidation(emptyList(), issues)
        }

        // SendMessage is terminal in the current executor: its handler owns
        // task completion and cannot safely dispatch dependent steps afterward.
        val sendIndex = ordered.indexOfFirst { it.action == SahabTaskAction.SendMessage }
        if (sendIndex >= 0 && sendIndex != ordered.lastIndex) {
            issues += SahabTaskGraphIssue.TERMINAL_ACTION_NOT_LAST
            return SahabTaskGraphValidation(emptyList(), issues)
        }
        return SahabTaskGraphValidation(ordered, emptySet())
    }

    private fun hasSameActions(expectedActions: List<SahabTaskAction>): Boolean {
        if (expectedActions.size != steps.size) return false
        val expectedCounts = expectedActions.groupingBy { it }.eachCount()
        val graphCounts = steps.map { it.action }.groupingBy { it }.eachCount()
        return expectedCounts == graphCounts
    }

    companion object {
        fun linear(actions: List<SahabTaskAction>): SahabTaskGraph =
            SahabTaskGraph(actions.mapIndexed { index, action ->
                SahabTaskStep(
                    id = "step-${index + 1}",
                    action = action,
                    dependencies = if (index == 0) emptySet() else setOf("step-$index")
                )
            })
    }
}

data class SahabTaskPlan(
    val description: String,
    val actions: List<SahabTaskAction>,
    val graph: SahabTaskGraph = SahabTaskGraph.linear(actions)
) {
    /** Returns a safe deterministic execution order, or null for an invalid graph. */
    fun orderedActionsOrNull(): List<SahabTaskAction>? {
        val validation = graph.validate(actions)
        return validation.orderedSteps.takeIf { validation.isValid }?.map { it.action }
    }
}
