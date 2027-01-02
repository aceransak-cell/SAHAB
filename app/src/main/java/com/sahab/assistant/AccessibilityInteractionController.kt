package com.sahab.assistant

import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Owns direct interaction with the active app's accessibility tree.
 *
 * This controller deliberately requires unambiguous targets and uses OCR only
 * as a guarded fallback through AccessibilityOcrTargetMapper.
 */
internal class AccessibilityInteractionController(
    private val service: SahabAccessibilityService,
    private val screenFingerprint: () -> String
) {
    /** Reports actual Android gesture completion for ordinal targets. */
    fun clickOrdinalAsync(
        index: Int,
        expectedPackage: String?,
        expectedScreenSignature: String,
        callback: (Boolean) -> Unit
    ) {
        val rootBefore = service.currentApplicationRoot()
        val packageBefore = rootBefore?.packageName?.toString().orEmpty()
        val signatureBefore = screenFingerprint()
        if (rootBefore == null || packageBefore.isBlank() || signatureBefore.isBlank() ||
            packageBefore != expectedPackage || signatureBefore != expectedScreenSignature
        ) {
            callback(false)
            return
        }
        val selectedBefore = AccessibilityOrdinalTargetResolver.resolve(
            rootBefore, index, service.resources.displayMetrics.density, signatureBefore
        )
        val expected = selectedBefore?.let { controlSnapshot(it, boundsOf(it)) }
        if (selectedBefore == null || expected == null ||
            selectedBefore.packageName?.toString() != packageBefore
        ) {
            callback(false)
            return
        }
        val rootCurrent = service.currentApplicationRoot() ?: run {
            callback(false)
            return
        }
        if (rootCurrent.packageName?.toString() != packageBefore ||
            screenFingerprint() != signatureBefore
        ) {
            callback(false)
            return
        }
        val selected = AccessibilityOrdinalTargetResolver.resolve(
            rootCurrent, index, service.resources.displayMetrics.density, signatureBefore
        )
        if (selected == null || !refreshAndValidateTarget(selected, expected, packageBefore, signatureBefore)) {
            callback(false)
            return
        }
        if (selected.isClickable && try {
                selected.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            } catch (_: Exception) { false }
        ) {
            callback(true)
            return
        }
        val bounds = Rect().also(selected::getBoundsInScreen)
        if (bounds.width() <= 0 || bounds.height() <= 0) {
            callback(false)
            return
        }
        dispatchTapAsync(bounds, callback)
    }

    fun clickOrdinal(index: Int): Boolean {
        val rootBefore = service.currentApplicationRoot() ?: return false
        val packageBefore = rootBefore.packageName?.toString().orEmpty()
        val signatureBefore = screenFingerprint()
        if (packageBefore.isBlank() || signatureBefore.isBlank()) return false
        val selectedBefore = AccessibilityOrdinalTargetResolver.resolve(
            rootBefore, index, service.resources.displayMetrics.density, signatureBefore
        ) ?: return false
        val expected = controlSnapshot(selectedBefore, boundsOf(selectedBefore)) ?: return false

        val rootCurrent = service.currentApplicationRoot() ?: return false
        if (rootCurrent.packageName?.toString() != packageBefore ||
            rootCurrent.windowId != expected.windowId || screenFingerprint() != signatureBefore
        ) return false
        val selected = AccessibilityOrdinalTargetResolver.resolve(
            rootCurrent, index, service.resources.displayMetrics.density, signatureBefore
        ) ?: return false
        if (!refreshAndValidateTarget(selected, expected, packageBefore, signatureBefore)) return false

        val clicked = selected.isClickable && try {
            selected.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        } catch (_: Exception) { false }
        if (clicked) return true
        val bounds = boundsOf(selected)
        if (bounds.width() <= 0 || bounds.height() <= 0) return false
        return dispatchTap(Path().apply { moveTo(bounds.exactCenterX(), bounds.exactCenterY()) })
    }

    fun submitSearch(
        expectedText: String,
        expectedPackage: String,
        expectedTarget: InteractionTargetSnapshot
    ): Boolean {
        val root = service.currentApplicationRoot() ?: return false
        val packageName = root.packageName?.toString().orEmpty()
        if (packageName.isBlank() || packageName != expectedPackage) return false
        val cleanExpected = VoiceCommandParser.removeEmoji(expectedText).trim()
        if (cleanExpected.isBlank()) return false

        val field = AccessibilityNodeQueries.findUniqueFocusedEditable(root) ?: return false
        if (field.packageName?.toString() != packageName ||
            !field.isFocused || !field.isVisibleToUser || !field.isEnabled ||
            field.isPassword || field.text?.toString().orEmpty().trim() != cleanExpected
        ) return false
        val currentTarget = service.focusedInteractionTargetSnapshotForPackage(packageName)
            ?: return false
        if (!expectedTarget.identifiesSameTarget(currentTarget)) return false

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            field.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
        ) return true

        // IME Enter was rejected. Re-resolve the exact query editor and its
        // target snapshot before considering a visible Search control.
        val rootBeforeButton = service.currentApplicationRoot() ?: return false
        if (rootBeforeButton.packageName?.toString() != expectedPackage) return false
        val fieldBeforeButton = AccessibilityNodeQueries.findUniqueFocusedEditable(rootBeforeButton)
            ?: return false
        if (fieldBeforeButton.packageName?.toString() != expectedPackage ||
            !fieldBeforeButton.isFocused || !fieldBeforeButton.isVisibleToUser ||
            !fieldBeforeButton.isEnabled || fieldBeforeButton.isPassword ||
            fieldBeforeButton.text?.toString().orEmpty().trim() != cleanExpected
        ) return false
        val targetBeforeButton =
            service.focusedInteractionTargetSnapshotForPackage(expectedPackage) ?: return false
        if (!expectedTarget.identifiesSameTarget(targetBeforeButton)) return false
        return clickAnyLabel(listOf("بحث", "Search", "Go", "ابحث"))
    }

    fun typeIntoSearchFieldTransaction(
        value: String,
        expectedPackage: String
    ): UniversalInteractionResult {
        fun result(
            outcome: ActionOutcome,
            target: InteractionTargetSnapshot?,
            evidence: ActionEvidenceSource,
            reason: String
        ) = UniversalInteractionResult(
            action = UniversalInteractionAction.SEARCH,
            outcome = outcome,
            route = UniversalInputRoute.ACCESSIBILITY,
            target = target,
            evidenceSource = evidence,
            reasonCode = reason
        )

        val cleanValue = VoiceCommandParser.removeEmoji(value)
        if (cleanValue.isBlank() || cleanValue.length > 10_000) {
            return result(ActionOutcome.VERIFIED_FAILURE, null, ActionEvidenceSource.NONE, "INVALID_SEARCH_TEXT")
        }
        val rootBefore = service.currentApplicationRoot()
            ?: return result(ActionOutcome.VERIFIED_FAILURE, null, ActionEvidenceSource.NONE, "NO_ACTIVE_WINDOW")
        if (expectedPackage.isBlank() ||
            rootBefore.packageName?.toString() != expectedPackage
        ) {
            return result(ActionOutcome.VERIFIED_FAILURE, null, ActionEvidenceSource.NONE, "SEARCH_PACKAGE_MISMATCH")
        }
        val rootPackage = rootBefore.packageName?.toString().orEmpty()
        if (rootPackage.isBlank()) {
            return result(ActionOutcome.VERIFIED_FAILURE, null, ActionEvidenceSource.NONE, "SEARCH_PACKAGE_UNAVAILABLE")
        }
        val candidates = mutableListOf<AccessibilityNodeInfo>()
        AccessibilityNodeQueries.collectEditableCandidates(rootBefore, candidates, 0)

        fun label(node: AccessibilityNodeInfo): String = listOf(
            node.hintText?.toString().orEmpty(),
            node.contentDescription?.toString().orEmpty(),
            node.viewIdResourceName.orEmpty()
        ).joinToString(" ").lowercase()

        // A prior role is considered only when it maps uniquely to the exact
        // live field in the same package/version/screen. It never bypasses the
        // normal focus, visibility, sensitivity, or target-generation checks.
        val screenSnapshot = AccessibilityScreenSnapshotReader.capture(service)
        val knownSearchFieldCache = mutableMapOf<String, Boolean>()
        fun hasObservedSearchRole(node: AccessibilityNodeInfo): Boolean {
            if (screenSnapshot.packageName != rootBefore.packageName?.toString()) return false
            val bounds = Rect().also(node::getBoundsInScreen)
            val matchingElements = screenSnapshot.elements.filter { element ->
                element.editable && !element.password && element.visible && element.enabled &&
                    element.className == node.className?.toString().orEmpty() &&
                    element.resourceId == node.viewIdResourceName.orEmpty() &&
                    element.windowId == node.windowId &&
                    element.bounds.left == bounds.left && element.bounds.top == bounds.top &&
                    element.bounds.right == bounds.right && element.bounds.bottom == bounds.bottom
            }
            val element = matchingElements.singleOrNull() ?: return false
            val signature = FieldObservationPolicy.fieldSignature(element)
            return knownSearchFieldCache.getOrPut(signature) {
                NavigationKnowledgeStore.observedFieldRole(service, screenSnapshot, element) == "search"
            }
        }
        fun isSearchField(node: AccessibilityNodeInfo): Boolean =
            SearchFieldDiscoveryPolicy.isSearchField(label(node), null) ||
                hasObservedSearchRole(node)
        val ranked = candidates.filter { node ->
            node.packageName?.toString() == rootPackage &&
                node.isEditable && node.isEnabled && node.isVisibleToUser && !node.isPassword
        }.map { node ->
            val score = when {
                isSearchField(node) -> 20
                node.isFocused -> 8
                else -> 0
            }
            node to score
        }.filter { it.second >= 20 }.sortedByDescending { it.second }

        val selected = ranked.singleOrNull()?.first
            ?: return result(
                ActionOutcome.VERIFIED_FAILURE,
                null,
                ActionEvidenceSource.NONE,
                if (ranked.isEmpty()) "SEARCH_FIELD_NOT_IDENTIFIED" else "SEARCH_FIELD_AMBIGUOUS"
            )

        val beforeFocus = service.currentInteractionGeneration()
        val focusAccepted = selected.isFocused ||
            selected.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        if (!focusAccepted) {
            return result(ActionOutcome.VERIFIED_FAILURE, null, ActionEvidenceSource.NONE, "SEARCH_FOCUS_REJECTED")
        }

        val focusedRoot = service.currentApplicationRoot()
            ?: return result(ActionOutcome.AMBIGUOUS, null, ActionEvidenceSource.NONE, "WINDOW_UNAVAILABLE_AFTER_FOCUS")
        if (focusedRoot.packageName?.toString() != rootBefore.packageName?.toString()) {
            return result(ActionOutcome.AMBIGUOUS, null, ActionEvidenceSource.NONE, "PACKAGE_CHANGED_AFTER_FOCUS")
        }
        val focusedCandidates = mutableListOf<AccessibilityNodeInfo>()
        AccessibilityNodeQueries.collectEditableCandidates(focusedRoot, focusedCandidates, 0)
        val focusedMatches = focusedCandidates.filter { node ->
            node.packageName?.toString() == rootPackage &&
                node.isEditable && node.isEnabled && node.isVisibleToUser &&
                !node.isPassword && node.isFocused &&
                isSearchField(node)
        }
        if (focusedMatches.size != 1) {
            return result(ActionOutcome.AMBIGUOUS, null, ActionEvidenceSource.NONE, "SEARCH_TARGET_NOT_UNIQUE_AFTER_FOCUS")
        }

        fun snapshot(node: AccessibilityNodeInfo, root: AccessibilityNodeInfo): InteractionTargetSnapshot? {
            val bounds = Rect().also(node::getBoundsInScreen)
            val target = InteractionTargetSnapshot(
                packageName = node.packageName?.toString()?.takeIf(String::isNotBlank)
                    ?: root.packageName?.toString().orEmpty(),
                windowId = node.windowId,
                viewIdResourceName = node.viewIdResourceName,
                className = node.className?.toString().orEmpty(),
                bounds = bounds.takeIf { it.width() > 0 && it.height() > 0 }?.let {
                    InteractionBounds(it.left, it.top, it.right, it.bottom)
                },
                generation = service.currentInteractionGeneration()
            )
            return target.takeIf { it.isIdentifiable }
        }

        val targetBefore = snapshot(focusedMatches.single(), focusedRoot)
            ?: return result(ActionOutcome.VERIFIED_FAILURE, null, ActionEvidenceSource.NONE, "SEARCH_TARGET_NOT_IDENTIFIABLE")
        if (targetBefore.generation < beforeFocus || targetBefore.generation != service.currentInteractionGeneration()) {
            return result(ActionOutcome.AMBIGUOUS, targetBefore, ActionEvidenceSource.NONE, "STALE_SEARCH_TARGET")
        }

        return InteractionSessionCoordinator.withLease(
            targetBefore,
            UniversalInputRoute.ACCESSIBILITY,
            onBusy = {
                result(ActionOutcome.VERIFIED_FAILURE, targetBefore, ActionEvidenceSource.NONE, "INTERACTION_SESSION_BUSY")
            }
        ) {
            val rootCurrent = service.currentApplicationRoot()
                ?: return@withLease result(ActionOutcome.VERIFIED_FAILURE, targetBefore, ActionEvidenceSource.NONE, "SEARCH_WINDOW_LOST_BEFORE_WRITE")
            val currentCandidates = mutableListOf<AccessibilityNodeInfo>()
            AccessibilityNodeQueries.collectEditableCandidates(rootCurrent, currentCandidates, 0)
            val currentMatches = currentCandidates.filter { node ->
                node.packageName?.toString() == rootPackage &&
                    node.isEditable && node.isEnabled && node.isVisibleToUser &&
                    !node.isPassword && node.isFocused && isSearchField(node)
            }
            val currentField = currentMatches.singleOrNull()
                ?: return@withLease result(ActionOutcome.VERIFIED_FAILURE, targetBefore, ActionEvidenceSource.NONE, "SEARCH_TARGET_NOT_UNIQUE_BEFORE_WRITE")
            val currentTarget = snapshot(currentField, rootCurrent)
                ?: return@withLease result(ActionOutcome.VERIFIED_FAILURE, targetBefore, ActionEvidenceSource.NONE, "SEARCH_TARGET_NOT_IDENTIFIABLE_BEFORE_WRITE")
            if (!targetBefore.identifiesSameTarget(currentTarget) ||
                service.currentInteractionGeneration() != targetBefore.generation
            ) {
                return@withLease result(ActionOutcome.VERIFIED_FAILURE, targetBefore, ActionEvidenceSource.NONE, "SEARCH_TARGET_CHANGED_BEFORE_WRITE")
            }

            val accepted = currentField.performAction(
                AccessibilityNodeInfo.ACTION_SET_TEXT,
                Bundle().apply {
                    putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, cleanValue)
                }
            )
            if (!accepted) {
                return@withLease result(ActionOutcome.VERIFIED_FAILURE, targetBefore, ActionEvidenceSource.NONE, "SEARCH_SET_TEXT_REJECTED")
            }
            val rootAfter = service.currentApplicationRoot()
                ?: return@withLease result(ActionOutcome.AMBIGUOUS, targetBefore, ActionEvidenceSource.NONE, "WINDOW_UNAVAILABLE_AFTER_SEARCH_WRITE")
            val afterCandidates = mutableListOf<AccessibilityNodeInfo>()
            AccessibilityNodeQueries.collectEditableCandidates(rootAfter, afterCandidates, 0)
            val matchesAfter = afterCandidates.filter { node ->
                node.packageName?.toString() == rootPackage &&
                    node.isEditable && node.isEnabled && node.isVisibleToUser &&
                    !node.isPassword && node.isFocused && node.text?.toString() == cleanValue &&
                    isSearchField(node)
            }
            if (matchesAfter.size != 1) {
                return@withLease result(ActionOutcome.AMBIGUOUS, targetBefore, ActionEvidenceSource.NONE, "SEARCH_POSTCONDITION_NOT_UNIQUE")
            }
            val targetAfter = snapshot(matchesAfter.single(), rootAfter)
                ?: return@withLease result(ActionOutcome.AMBIGUOUS, targetBefore, ActionEvidenceSource.NONE, "SEARCH_TARGET_UNAVAILABLE_AFTER_WRITE")
            if (!targetBefore.identifiesSameTarget(targetAfter)) {
                return@withLease result(ActionOutcome.AMBIGUOUS, targetBefore, ActionEvidenceSource.NONE, "SEARCH_TARGET_CHANGED_AFTER_WRITE")
            }
            result(ActionOutcome.VERIFIED_SUCCESS, targetBefore, ActionEvidenceSource.FOCUSED_TEXT, "SEARCH_TEXT_MATCHED_ON_SAME_TARGET")
        }
    }

    fun typeIntoSearchField(value: String): Boolean =
        typeIntoSearchFieldTransaction(
            value,
            service.currentApplicationRoot()?.packageName?.toString().orEmpty()
        ).isVerifiedSuccess

    fun dragBetweenLabels(source: String, destination: String): Boolean {
        val root = service.currentApplicationRoot() ?: return false
        val start = resolveUniqueScreenTarget(root, normalizeLabel(source))?.bounds ?: return false
        val end = resolveUniqueScreenTarget(root, normalizeLabel(destination))?.bounds ?: return false
        if (start == end || start.contains(end.exactCenterX().toInt(), end.exactCenterY().toInt())) return false
        val path = Path().apply {
            moveTo(start.exactCenterX(), start.exactCenterY())
            lineTo(end.exactCenterX(), end.exactCenterY())
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 700L))
            .build()
        return AccessibilityGestureCoordinator.dispatch(service, gesture)
    }

    /** Reports actual Android drag completion, not only queue acceptance. */
    fun dragBetweenLabelsAsync(
        source: String,
        destination: String,
        expectedPackage: String?,
        expectedScreenSignature: String,
        callback: (Boolean) -> Unit
    ) {
        val sourceLabel = normalizeLabel(source)
        val destinationLabel = normalizeLabel(destination)
        val rootBefore = service.currentApplicationRoot()
        val packageBefore = rootBefore?.packageName?.toString().orEmpty()
        val signatureBefore = screenFingerprint()
        val startBefore = rootBefore?.let { resolveUniqueScreenTarget(it, sourceLabel) }
        val endBefore = rootBefore?.let { resolveUniqueScreenTarget(it, destinationLabel) }
        val startIdentity = startBefore?.let { controlSnapshot(it.node, it.bounds) }
        val endIdentity = endBefore?.let { controlSnapshot(it.node, it.bounds) }
        if (packageBefore.isBlank() || signatureBefore.isBlank() ||
            packageBefore != expectedPackage || signatureBefore != expectedScreenSignature ||
            startBefore == null || endBefore == null ||
            startBefore.node.packageName?.toString() != packageBefore ||
            endBefore.node.packageName?.toString() != packageBefore ||
            startIdentity == null || endIdentity == null ||
            startBefore.bounds == endBefore.bounds ||
            startBefore.bounds.contains(
                endBefore.bounds.exactCenterX().toInt(),
                endBefore.bounds.exactCenterY().toInt()
            )
        ) {
            callback(false)
            return
        }

        val rootCurrent = service.currentApplicationRoot() ?: run {
            callback(false)
            return
        }
        if (rootCurrent.packageName?.toString() != packageBefore ||
            screenFingerprint() != signatureBefore
        ) {
            callback(false)
            return
        }
        val start = resolveUniqueScreenTarget(rootCurrent, sourceLabel)
        val end = resolveUniqueScreenTarget(rootCurrent, destinationLabel)
        if (start == null || end == null ||
            start.node.packageName?.toString() != packageBefore ||
            end.node.packageName?.toString() != packageBefore ||
            controlSnapshot(start.node, start.bounds) != startIdentity ||
            controlSnapshot(end.node, end.bounds) != endIdentity ||
            !start.node.isVisibleToUser || !start.node.isEnabled || start.node.isPassword ||
            !end.node.isVisibleToUser || !end.node.isEnabled || end.node.isPassword
        ) {
            callback(false)
            return
        }

        val path = Path().apply {
            moveTo(start.bounds.exactCenterX(), start.bounds.exactCenterY())
            lineTo(end.bounds.exactCenterX(), end.bounds.exactCenterY())
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 700L))
            .build()
        AccessibilityGestureCoordinator.dispatch(service, gesture, callback = callback)
    }

    fun longPressByLabel(target: String): Boolean {
        val root = service.currentApplicationRoot() ?: return false
        val selected = resolveUniqueScreenTarget(root, normalizeLabel(target)) ?: return false
        if (selected.node.isClickable &&
            selected.node.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK)) return true
        val path = Path().apply {
            moveTo(selected.bounds.exactCenterX(), selected.bounds.exactCenterY())
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 850L))
            .build()
        return AccessibilityGestureCoordinator.dispatch(service, gesture)
    }

    /** Reports actual Android gesture completion, not only queue acceptance. */
    fun longPressByLabelAsync(
        target: String,
        expectedPackage: String?,
        expectedScreenSignature: String,
        callback: (Boolean) -> Unit
    ) {
        val wanted = normalizeLabel(target)
        val rootBefore = service.currentApplicationRoot()
        val packageBefore = rootBefore?.packageName?.toString().orEmpty()
        val signatureBefore = screenFingerprint()
        val selectedBefore = rootBefore?.let { resolveUniqueScreenTarget(it, wanted) }
        val expected = selectedBefore?.let { controlSnapshot(it.node, it.bounds) }
        if (packageBefore.isBlank() || signatureBefore.isBlank() ||
            packageBefore != expectedPackage || signatureBefore != expectedScreenSignature ||
            selectedBefore == null ||
            expected == null || selectedBefore.node.packageName?.toString() != packageBefore ||
            !selectedBefore.node.isVisibleToUser ||
            !selectedBefore.node.isEnabled || selectedBefore.node.isPassword
        ) {
            callback(false)
            return
        }

        val rootCurrent = service.currentApplicationRoot() ?: run {
            callback(false)
            return
        }
        if (rootCurrent.packageName?.toString() != packageBefore ||
            screenFingerprint() != signatureBefore
        ) {
            callback(false)
            return
        }
        val selected = resolveUniqueScreenTarget(rootCurrent, wanted)
        if (selected == null || selected.node.packageName?.toString() != packageBefore ||
            controlSnapshot(selected.node, selected.bounds) != expected ||
            !selected.node.isVisibleToUser || !selected.node.isEnabled || selected.node.isPassword
        ) {
            callback(false)
            return
        }
        if (selected.node.isClickable &&
            selected.node.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK)
        ) {
            callback(true)
            return
        }
        val path = Path().apply {
            moveTo(selected.bounds.exactCenterX(), selected.bounds.exactCenterY())
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 850L))
            .build()
        AccessibilityGestureCoordinator.dispatch(service, gesture, callback = callback)
    }


    /**
     * Executes only when exactly one fresh clickable accessibility node has the
     * exact bounds returned by visual grounding. Visual coordinates alone never tap.
     */
    fun clickByBounds(expected: ScreenElementBounds): Boolean {
        if (!expected.isValid) return false
        val rootBefore = service.currentApplicationRoot() ?: return false
        val packageBefore = rootBefore.packageName?.toString().orEmpty()
        if (packageBefore.isBlank()) return false
        val windowBefore = rootBefore.windowId

        fun findUnique(root: AccessibilityNodeInfo): Pair<AccessibilityNodeInfo?, Boolean> {
            val matches = ArrayList<AccessibilityNodeInfo>(2)
            var visitedNodes = 0
            var traversalTruncated = false

            fun collect(node: AccessibilityNodeInfo, depth: Int) {
                if (AccessibilityTargetTraversalPolicy.requiresAbort(
                        depth = depth,
                        visitedNodes = visitedNodes,
                        candidateCount = matches.size
                    )
                ) {
                    traversalTruncated = true
                    return
                }
                visitedNodes++
                if (!node.isVisibleToUser || !node.isEnabled || node.isPassword) return

                if (node.packageName?.toString() == packageBefore && node.isClickable) {
                    val bounds = Rect()
                    node.getBoundsInScreen(bounds)
                    if (bounds.left == expected.left && bounds.top == expected.top &&
                        bounds.right == expected.right && bounds.bottom == expected.bottom
                    ) {
                        matches.add(node)
                    }
                }

                for (index in 0 until node.childCount) {
                    val child = node.getChild(index) ?: continue
                    collect(child, depth + 1)
                    if (traversalTruncated || matches.size > 1) return
                }
            }

            collect(root, 0)
            return (matches.singleOrNull() to traversalTruncated)
        }

        val (selectedBefore, truncatedBefore) = findUnique(rootBefore)
        if (truncatedBefore || selectedBefore == null) return false
        val expectedIdentity = controlSnapshot(selectedBefore, boundsOf(selectedBefore))
            ?: return false
        val expectedWindow = selectedBefore.windowId

        // Reacquire from the current application root. The first node is only
        // a discovery result and must not survive a screen/window transition.
        val rootCurrent = service.currentApplicationRoot() ?: return false
        if (rootCurrent.packageName?.toString() != packageBefore ||
            rootCurrent.windowId != windowBefore
        ) return false
        val (selectedCurrent, truncatedCurrent) = findUnique(rootCurrent)
        if (truncatedCurrent || selectedCurrent == null ||
            selectedCurrent.windowId != expectedWindow ||
            controlSnapshot(selectedCurrent, boundsOf(selectedCurrent)) != expectedIdentity
        ) return false

        val refreshed = try {
            selectedCurrent.refresh()
        } catch (_: Exception) {
            false
        }
        if (!refreshed || selectedCurrent.packageName?.toString() != packageBefore ||
            selectedCurrent.windowId != expectedWindow ||
            !selectedCurrent.isVisibleToUser || !selectedCurrent.isEnabled ||
            !selectedCurrent.isClickable || selectedCurrent.isPassword ||
            controlSnapshot(selectedCurrent, boundsOf(selectedCurrent)) != expectedIdentity
        ) return false

        val finalRoot = service.currentApplicationRoot() ?: return false
        if (finalRoot.packageName?.toString() != packageBefore ||
            finalRoot.windowId != windowBefore
        ) return false
        return try {
            selectedCurrent.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        } catch (_: Exception) {
            false
        }
    }

    /** Completion-aware click by Android view ID with same-screen node re-resolution. */
    fun clickByViewIdAsync(
        viewId: String,
        expectedPackage: String?,
        expectedScreenSignature: String,
        callback: (Boolean) -> Unit
    ) {
        val rootBefore = service.currentApplicationRoot()
        val packageBefore = rootBefore?.packageName?.toString().orEmpty()
        val signatureBefore = screenFingerprint()
        if (rootBefore == null || packageBefore.isBlank() || signatureBefore.isBlank() ||
            packageBefore != expectedPackage || signatureBefore != expectedScreenSignature
        ) {
            callback(false)
            return
        }
        val selectedBefore = resolveUniqueViewIdTarget(rootBefore, viewId)
        val expected = selectedBefore?.let { controlSnapshot(it, boundsOf(it)) }
        if (selectedBefore == null || expected == null) {
            callback(false)
            return
        }
        val rootCurrent = service.currentApplicationRoot() ?: run {
            callback(false)
            return
        }
        if (rootCurrent.packageName?.toString() != packageBefore ||
            screenFingerprint() != signatureBefore
        ) {
            callback(false)
            return
        }
        val selected = resolveUniqueViewIdTarget(rootCurrent, viewId)
        if (selected == null || !refreshAndValidateTarget(selected, expected, packageBefore, signatureBefore)) {
            callback(false)
            return
        }
        val clicked = if (selected.isClickable) try {
            selected.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        } catch (_: Exception) { false } else false
        if (clicked) callback(true) else dispatchTapAsync(boundsOf(selected), callback)
    }

    /** Completion-aware click from fresh visual bounds; coordinates alone never authorize a tap. */
    fun clickByBoundsAsync(
        expected: ScreenElementBounds,
        expectedPackage: String?,
        expectedScreenSignature: String,
        callback: (Boolean) -> Unit
    ) {
        if (!expected.isValid) {
            callback(false)
            return
        }
        val rootBefore = service.currentApplicationRoot()
        val packageBefore = rootBefore?.packageName?.toString().orEmpty()
        val signatureBefore = screenFingerprint()
        if (rootBefore == null || packageBefore.isBlank() || signatureBefore.isBlank() ||
            packageBefore != expectedPackage || signatureBefore != expectedScreenSignature
        ) {
            callback(false)
            return
        }
        fun resolve(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
            val matches = ArrayList<AccessibilityNodeInfo>(2)
            var visitedNodes = 0
            var traversalTruncated = false
            fun collect(node: AccessibilityNodeInfo, depth: Int) {
                if (matches.size > 1 || !node.isVisibleToUser ||
                    !node.isEnabled || node.isPassword
                ) return
                if (AccessibilityTargetTraversalPolicy.requiresAbort(
                        depth = depth,
                        visitedNodes = visitedNodes,
                        candidateCount = 0
                    )
                ) {
                    traversalTruncated = true
                    return
                }
                visitedNodes++
                if (node.packageName?.toString() == packageBefore && node.isClickable) {
                    val bounds = Rect()
                    node.getBoundsInScreen(bounds)
                    if (bounds.left == expected.left && bounds.top == expected.top &&
                        bounds.right == expected.right && bounds.bottom == expected.bottom
                    ) matches.add(node)
                }
                for (index in 0 until node.childCount) {
                    val child = node.getChild(index) ?: continue
                    collect(child, depth + 1)
                    if (traversalTruncated || matches.size > 1) return
                }
            }
            collect(root, 0)
            if (traversalTruncated) return null
            return matches.singleOrNull()
        }
        val selectedBefore = resolve(rootBefore)
        val identityBefore = selectedBefore?.let { controlSnapshot(it, boundsOf(it)) }
        if (selectedBefore == null || identityBefore == null) {
            callback(false)
            return
        }
        val rootCurrent = service.currentApplicationRoot() ?: run {
            callback(false)
            return
        }
        if (rootCurrent.packageName?.toString() != packageBefore ||
            screenFingerprint() != signatureBefore
        ) {
            callback(false)
            return
        }
        val selected = resolve(rootCurrent)
        if (selected == null ||
            !refreshAndValidateTarget(selected, identityBefore, packageBefore, signatureBefore)
        ) {
            callback(false)
            return
        }
        if (selected.performAction(AccessibilityNodeInfo.ACTION_CLICK)) callback(true)
        else dispatchTapAsync(boundsOf(selected), callback)
    }

    private fun resolveUniqueViewIdTarget(
        root: AccessibilityNodeInfo,
        viewId: String
    ): AccessibilityNodeInfo? {
        val requestedId = viewId.trim().removePrefix("@id/").removePrefix("id/")
        if (requestedId.isBlank()) return null
        val qualifiedId = if (requestedId.contains(":id/")) {
            requestedId
        } else {
            "${root.packageName}:id/$requestedId"
        }
        val matches = try {
            root.findAccessibilityNodeInfosByViewId(qualifiedId)
        } catch (_: Exception) {
            emptyList()
        }.filter {
            it.packageName?.toString() == root.packageName?.toString() &&
                it.isVisibleToUser && it.isEnabled && !it.isPassword
        }
        if (matches.size != 1) return null
        var target: AccessibilityNodeInfo? = matches.single()
        var depth = 0
        while (target != null && depth < 8 &&
            !(target.isClickable && target.isEnabled && target.isVisibleToUser)
        ) {
            target = target.parent
            depth++
        }
        val clickable = target ?: matches.single()
        return clickable.takeIf {
            it.packageName?.toString() == root.packageName?.toString() &&
                it.isVisibleToUser && it.isEnabled && !it.isPassword
        }
    }

    fun clickByViewId(viewId: String): Boolean {
        val rootBefore = service.currentApplicationRoot() ?: return false
        val packageBefore = rootBefore.packageName?.toString().orEmpty()
        val signatureBefore = screenFingerprint()
        if (packageBefore.isBlank() || signatureBefore.isBlank()) return false
        val requestedId = viewId.trim().removePrefix("@id/").removePrefix("id/")
        if (requestedId.isBlank()) return false
        val qualifiedId = if (requestedId.contains(":id/")) requestedId else "$packageBefore:id/$requestedId"

        fun resolveClickable(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
            if (root.packageName?.toString() != packageBefore) return null
            val matches = try { root.findAccessibilityNodeInfosByViewId(qualifiedId) }
            catch (_: Exception) { emptyList() }
                .filter { it.packageName?.toString() == packageBefore &&
                    it.isVisibleToUser && it.isEnabled && !it.isPassword }
            if (matches.size != 1) return null
            var candidate: AccessibilityNodeInfo? = matches.single()
            var depth = 0
            while (candidate != null && depth < 8 &&
                !(candidate.isClickable && candidate.isEnabled && candidate.isVisibleToUser)
            ) {
                candidate = candidate.parent
                depth++
            }
            return candidate?.takeIf {
                it.packageName?.toString() == packageBefore &&
                    it.isClickable && it.isVisibleToUser && it.isEnabled && !it.isPassword
            }
        }

        val before = resolveClickable(rootBefore) ?: return false
        val expected = controlSnapshot(before, boundsOf(before)) ?: return false
        val rootCurrent = service.currentApplicationRoot() ?: return false
        if (rootCurrent.packageName?.toString() != packageBefore ||
            rootCurrent.windowId != expected.windowId || screenFingerprint() != signatureBefore
        ) return false
        val current = resolveClickable(rootCurrent) ?: return false
        if (!refreshAndValidateTarget(current, expected, packageBefore, signatureBefore) ||
            !current.isClickable
        ) return false
        return try { current.performAction(AccessibilityNodeInfo.ACTION_CLICK) }
        catch (_: Exception) { false }
    }

    /** Completion-aware variant used by direct voice tap commands. */
    fun clickByLabelAsync(
        target: String,
        expectedPackage: String?,
        expectedScreenSignature: String,
        callback: (Boolean) -> Unit
    ) {
        val wanted = normalizeLabel(target)
        val rootBefore = service.currentApplicationRoot()
        val packageBefore = rootBefore?.packageName?.toString().orEmpty()
        val signatureBefore = screenFingerprint()
        if (rootBefore == null || packageBefore.isBlank() || wanted.isBlank() ||
            signatureBefore.isBlank() || packageBefore != expectedPackage ||
            signatureBefore != expectedScreenSignature
        ) {
            callback(false)
            return
        }

        val selectedBefore = resolveUniqueScreenTarget(rootBefore, wanted)
        if (selectedBefore != null) {
            val expected = controlSnapshot(selectedBefore.node, selectedBefore.bounds)
            if (expected == null) {
                callback(false)
                return
            }
            val rootCurrent = service.currentApplicationRoot() ?: run {
                callback(false)
                return
            }
            if (rootCurrent.packageName?.toString() != packageBefore ||
                screenFingerprint() != signatureBefore
            ) {
                callback(false)
                return
            }
            val selected = resolveUniqueScreenTarget(rootCurrent, wanted)
            if (selected == null || !refreshAndValidateTarget(selected.node, expected, packageBefore, signatureBefore)) {
                callback(false)
                return
            }
            val clicked = if (selected.node.isClickable) try {
                selected.node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            } catch (_: Exception) { false } else false
            if (clicked) callback(true) else dispatchTapAsync(boundsOf(selected.node), callback)
            return
        }

        // A learned visual alias is usable only when its fresh screen binding
        // still resolves to the same live Accessibility node.
        if (clickLearnedVisualTarget(target, expectedPackage, expectedScreenSignature)) {
            callback(true)
            return
        }

        val rootCurrent = service.currentApplicationRoot() ?: run {
            callback(false)
            return
        }
        if (rootCurrent.packageName?.toString() != packageBefore ||
            screenFingerprint() != signatureBefore
        ) {
            callback(false)
            return
        }
        AccessibilityOcrTargetMapper.clickAsync(
            root = rootCurrent,
            target = target,
            screenSignature = signatureBefore,
            metrics = service.resources.displayMetrics,
            dispatchClick = ::dispatchTapAsync,
            callback = callback,
            isStillCurrent = {
                service.currentApplicationRoot()?.packageName?.toString() == packageBefore &&
                    screenFingerprint() == signatureBefore
            }
        )
    }

    fun clickByLabel(target: String): Boolean {
        val root = service.currentApplicationRoot() ?: return false
        val accessibilityResult = clickUniqueMatchingNode(root, normalizeLabel(target))
        if (accessibilityResult != null) return accessibilityResult
        if (clickLearnedVisualTarget(target)) return true
        return clickOcrMappedTarget(root, target)
    }

    /**
     * Uses a short-lived Gemini visual alias only when it was grounded to one
     * Accessibility element in this exact screen snapshot. No model coordinate
     * is ever dispatched; the node path, package, window, class and bounds are
     * rechecked before Android receives ACTION_CLICK.
     */
    private fun clickLearnedVisualTarget(
        spokenTarget: String,
        expectedPackage: String? = null,
        expectedScreenSignature: String? = null
    ): Boolean {
        val root = service.currentApplicationRoot() ?: return false
        val packageName = root.packageName?.toString().orEmpty()
        val signature = screenFingerprint()
        if ((!expectedPackage.isNullOrBlank() && packageName != expectedPackage) ||
            (!expectedScreenSignature.isNullOrBlank() && signature != expectedScreenSignature)
        ) return false
        val learned = ScreenVisionMemory.resolve(packageName, signature, spokenTarget) ?: return false
        val currentRoot = service.currentApplicationRoot() ?: return false
        if (currentRoot.packageName?.toString() != packageName) return false
        val node = AccessibilityNodeQueries.findBySnapshotId(currentRoot, learned.elementId) ?: return false
        if (node.packageName?.toString() != packageName ||
            node.windowId != learned.windowId ||
            node.className?.toString().orEmpty() != learned.className ||
            node.viewIdResourceName.orEmpty() != learned.resourceId ||
            !node.isVisibleToUser || !node.isEnabled || !node.isClickable || node.isPassword
        ) return false

        val bounds = Rect()
        node.getBoundsInScreen(bounds)
        val currentBounds = ScreenElementBounds(bounds.left, bounds.top, bounds.right, bounds.bottom)
        if (currentBounds != learned.bounds || screenFingerprint() != signature) return false
        val expected = controlSnapshot(node, bounds) ?: return false
        if (!refreshAndValidateTarget(node, expected, packageName, signature) ||
            !node.isClickable
        ) return false
        return try { node.performAction(AccessibilityNodeInfo.ACTION_CLICK) }
        catch (_: Exception) { false }
    }

    /**
     * Invokes one app-defined Android accessibility action on one freshly
     * resolved target. The app-provided action label is matched exactly after
     * conservative normalization; visual/OCR coordinates are never used here.
     * A fresh root and unchanged node identity/bounds are required immediately
     * before performAction because custom action IDs are ephemeral.
     */
    fun performCustomAccessibilityAction(target: String, actionLabel: String): Boolean {
        val wantedTarget = normalizeLabel(target)
        val wantedAction = normalizeLabel(actionLabel)
        if (wantedTarget.isBlank() || wantedAction.isBlank()) return false

        val rootBefore = service.currentApplicationRoot() ?: return false
        val packageBefore = rootBefore.packageName?.toString().orEmpty()
        if (packageBefore.isBlank()) return false
        val selectedBefore = resolveUniqueScreenTarget(rootBefore, wantedTarget) ?: return false
        val nodeBefore = selectedBefore.node
        if (!nodeBefore.isVisibleToUser || !nodeBefore.isEnabled || nodeBefore.isPassword) return false

        val matchingActions = nodeBefore.actionList.filter { action ->
            action.id >= 0x01000000 &&
                normalizeLabel(action.label?.toString().orEmpty()) == wantedAction
        }
        val selectedAction = matchingActions.singleOrNull() ?: return false
        val expectedBounds = Rect(selectedBefore.bounds)
        val expectedWindow = nodeBefore.windowId
        val expectedClass = nodeBefore.className?.toString().orEmpty()
        val expectedViewId = nodeBefore.viewIdResourceName.orEmpty()
        val expectedActionId = selectedAction.id

        val rootCurrent = service.currentApplicationRoot() ?: return false
        if (rootCurrent.packageName?.toString() != packageBefore) return false
        val selectedCurrent = resolveUniqueScreenTarget(rootCurrent, wantedTarget) ?: return false
        val currentNode = selectedCurrent.node
        if (!currentNode.isVisibleToUser || !currentNode.isEnabled || currentNode.isPassword ||
            selectedCurrent.bounds != expectedBounds ||
            currentNode.windowId != expectedWindow ||
            currentNode.className?.toString().orEmpty() != expectedClass ||
            currentNode.viewIdResourceName.orEmpty() != expectedViewId
        ) return false

        val currentAction = currentNode.actionList.singleOrNull { action ->
            action.id == expectedActionId &&
                normalizeLabel(action.label?.toString().orEmpty()) == wantedAction
        } ?: return false
        return currentNode.performAction(currentAction.id)
    }

    fun clickAnyLabel(labels: List<String>): Boolean = labels.any { clickByLabel(it) }

    private fun clickOcrMappedTarget(root: AccessibilityNodeInfo, target: String): Boolean =
        AccessibilityOcrTargetMapper.click(
            root,
            target,
            screenFingerprint(),
            service.resources.displayMetrics
        ) { bounds ->
            val path = Path().apply {
                moveTo(bounds.exactCenterX(), bounds.exactCenterY())
            }
            dispatchTap(path)
        }

    private fun refreshAndValidateTarget(
        node: AccessibilityNodeInfo,
        expectedIdentity: InteractionControlSnapshot,
        expectedPackage: String,
        expectedScreenSignature: String
    ): Boolean {
        if (expectedPackage.isBlank() || expectedScreenSignature.isBlank()) return false
        val expectedWindow = expectedIdentity.windowId
        val refreshed = try { node.refresh() } catch (_: Exception) { false }
        if (!AccessibilityTargetFreshnessPolicy.canDispatch(
                refreshSucceeded = refreshed,
                expectedPackage = expectedPackage,
                currentPackage = node.packageName?.toString(),
                expectedWindow = expectedWindow,
                currentWindow = node.windowId,
                expectedScreenSignature = expectedScreenSignature,
                currentScreenSignature = screenFingerprint(),
                visible = node.isVisibleToUser,
                enabled = node.isEnabled,
                password = node.isPassword,
                identityMatches = controlSnapshot(node, boundsOf(node)) == expectedIdentity
            )
        ) return false
        val currentRoot = service.currentApplicationRoot() ?: return false
        return currentRoot.packageName?.toString() == expectedPackage &&
            currentRoot.windowId == expectedWindow &&
            screenFingerprint() == expectedScreenSignature
    }

    private fun controlSnapshot(
        node: AccessibilityNodeInfo,
        bounds: Rect
    ): InteractionControlSnapshot? {
        if (bounds.width() <= 0 || bounds.height() <= 0) return null
        return InteractionControlSnapshot(
            packageName = node.packageName?.toString().orEmpty(),
            windowId = node.windowId,
            viewIdResourceName = node.viewIdResourceName,
            className = node.className?.toString().orEmpty(),
            bounds = InteractionBounds(bounds.left, bounds.top, bounds.right, bounds.bottom)
        ).takeIf { it.isIdentifiable }
    }

    private fun resolveUniqueScreenTarget(
        root: AccessibilityNodeInfo,
        wanted: String
    ): ResolvedAccessibilityTarget? = AccessibilityTargetResolver.resolveUnique(
        root,
        wanted,
        service.resources.displayMetrics.density
    )

    private fun clickUniqueMatchingNode(root: AccessibilityNodeInfo, wanted: String): Boolean? {
        val packageBefore = root.packageName?.toString().orEmpty()
        val signatureBefore = screenFingerprint()
        if (packageBefore.isBlank() || signatureBefore.isBlank()) return false
        val selectedBefore = resolveUniqueScreenTarget(root, wanted) ?: return null
        val expected = controlSnapshot(selectedBefore.node, selectedBefore.bounds) ?: return false
        val rootCurrent = service.currentApplicationRoot() ?: return false
        if (rootCurrent.packageName?.toString() != packageBefore ||
            rootCurrent.windowId != expected.windowId || screenFingerprint() != signatureBefore
        ) return false
        val selected = resolveUniqueScreenTarget(rootCurrent, wanted) ?: return false
        if (!refreshAndValidateTarget(selected.node, expected, packageBefore, signatureBefore)) return false
        val clicked = selected.node.isClickable && try {
            selected.node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        } catch (_: Exception) { false }
        if (clicked) return true
        val bounds = boundsOf(selected.node)
        if (bounds.width() <= 0 || bounds.height() <= 0) return false
        return dispatchTap(Path().apply { moveTo(bounds.exactCenterX(), bounds.exactCenterY()) })
    }

    private fun boundsOf(node: AccessibilityNodeInfo): Rect =
        Rect().also(node::getBoundsInScreen)

    private fun dispatchTapAsync(bounds: Rect, callback: (Boolean) -> Unit) {
        if (bounds.width() <= 0 || bounds.height() <= 0) {
            callback(false)
            return
        }
        val path = Path().apply {
            moveTo(bounds.exactCenterX(), bounds.exactCenterY())
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 80L))
            .build()
        AccessibilityGestureCoordinator.dispatch(service, gesture, callback = callback)
    }

    private fun dispatchTap(path: Path): Boolean = AccessibilityGestureCoordinator.dispatch(
        service,
        GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 80L))
            .build()
    )

    private fun normalizeLabel(value: String): String =
        AccessibilityTargetResolver.normalizeLabel(value)
}
