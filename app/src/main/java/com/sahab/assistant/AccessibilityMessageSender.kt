package com.sahab.assistant

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Sends only through one explicit, uniquely resolved Send control in an external app.
 * It refuses ambiguous controls and never falls back to OCR for irreversible actions.
 */
internal class AccessibilityMessageSender(
    private val service: SahabAccessibilityService
) {
    private val sendLabels = setOf(
        "ارسال", "ارسل", "ارسال الرسالة", "ارسال رسالة",
        "send", "send message", "send a message"
    )

    private fun hasExplicitSendSemantics(node: AccessibilityNodeInfo): Boolean {
        val labels = listOf(
            node.text?.toString().orEmpty(),
            node.contentDescription?.toString().orEmpty(),
            node.viewIdResourceName.orEmpty()
        )
        val exactLabelMatch = labels.any {
            AccessibilityTargetResolver.normalizeLabel(it) in sendLabels
        }
        val resourceIdTail = node.viewIdResourceName
            ?.substringAfterLast('/')?.lowercase().orEmpty()
        return exactLabelMatch || resourceIdTail == "send"
    }

    private fun findUniqueSendControl(
        root: AccessibilityNodeInfo,
        expectedPackage: String
    ): AccessibilityNodeInfo? {
        val candidates = linkedMapOf<InteractionControlSnapshot, AccessibilityNodeInfo>()
        var visitedNodes = 0
        var traversalTruncated = false

        fun collect(node: AccessibilityNodeInfo, depth: Int) {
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
            if (candidates.size > 20 ||
                node.packageName?.toString() != expectedPackage ||
                !node.isVisibleToUser || !node.isEnabled || node.isPassword
            ) return

            if (hasExplicitSendSemantics(node)) {
                var clickable: AccessibilityNodeInfo? = node
                var parentDepth = 0
                while (clickable != null && parentDepth < 8 &&
                    !(clickable.isClickable && clickable.isEnabled &&
                        clickable.isVisibleToUser)
                ) {
                    clickable = clickable.parent
                    parentDepth++
                }

                if (clickable != null && clickable.packageName?.toString() == expectedPackage &&
                    clickable.isClickable && clickable.isEnabled &&
                    clickable.isVisibleToUser && !clickable.isPassword
                ) {
                    val bounds = Rect()
                    clickable.getBoundsInScreen(bounds)
                    if (bounds.width() > 0 && bounds.height() > 0) {
                        val identity = InteractionControlSnapshot(
                            packageName = expectedPackage,
                            windowId = clickable.windowId,
                            viewIdResourceName = clickable.viewIdResourceName,
                            className = clickable.className?.toString().orEmpty(),
                            bounds = InteractionBounds(
                                bounds.left, bounds.top, bounds.right, bounds.bottom
                            )
                        )
                        candidates.putIfAbsent(identity, clickable)
                    }
                }
            }

            for (index in 0 until node.childCount) {
                val child = node.getChild(index) ?: continue
                collect(child, depth + 1)
                if (traversalTruncated) return
            }
        }

        collect(root, 0)
        if (traversalTruncated) return null
        return candidates.values.singleOrNull()
    }

    private fun identityOf(node: AccessibilityNodeInfo): InteractionControlSnapshot? {
        val bounds = Rect()
        node.getBoundsInScreen(bounds)
        if (bounds.width() <= 0 || bounds.height() <= 0) return null
        return InteractionControlSnapshot(
            packageName = node.packageName?.toString().orEmpty(),
            windowId = node.windowId,
            viewIdResourceName = node.viewIdResourceName,
            className = node.className?.toString().orEmpty(),
            bounds = InteractionBounds(bounds.left, bounds.top, bounds.right, bounds.bottom)
        ).takeIf { it.isIdentifiable }
    }

    /**
     * Typed counterpart to the legacy Boolean API. A true dispatch result is
     * intentionally AMBIGUOUS until the caller observes a fresh send
     * postcondition; it never means the remote message was delivered.
     */
    fun sendCurrentMessageResult(
        expectedPackage: String,
        expectedText: String
    ): ActionVerificationResult =
        VoiceTaskActionVerifier.messageSendDispatchResult(
            sendCurrentMessage(expectedPackage, expectedText)
        )

    fun sendCurrentMessage(
        expectedPackage: String,
        expectedText: String
    ): Boolean {
        if (expectedPackage.isBlank() || expectedText.isBlank()) return false

        // Resolve only the external application window, never the active IME
        // or an unrelated overlay. Capture the focused editor identity first.
        val rootBefore = service.currentApplicationRoot() ?: return false
        if (rootBefore.packageName?.toString() != expectedPackage ||
            expectedPackage == service.applicationContext.packageName
        ) return false
        val fieldBefore = AccessibilityNodeQueries.findUniqueFocusedEditable(rootBefore)
            ?: return false
        if (fieldBefore.packageName?.toString() != expectedPackage ||
            !fieldBefore.isEnabled || !fieldBefore.isVisibleToUser || fieldBefore.isPassword ||
            fieldBefore.text?.toString().orEmpty() != expectedText
        ) return false
        val targetBefore = service.focusedInteractionTargetSnapshotForPackage(expectedPackage)
            ?: return false
        val sendBefore = findUniqueSendControl(rootBefore, expectedPackage) ?: return false
        val sendIdentityBefore = identityOf(sendBefore) ?: return false

        // Hold the shared mutation lease across the final revalidation and the
        // irreversible click. Typing, paste, dictation and Send cannot race focus.
        return InteractionSessionCoordinator.withLease(
            targetBefore,
            UniversalInputRoute.ACCESSIBILITY,
            onBusy = { false }
        ) {
            val rootCurrent = service.currentApplicationRoot() ?: return@withLease false
            if (rootCurrent.packageName?.toString() != expectedPackage) return@withLease false
            val fieldCurrent = AccessibilityNodeQueries.findUniqueFocusedEditable(rootCurrent)
                ?: return@withLease false
            if (fieldCurrent.packageName?.toString() != expectedPackage ||
                !fieldCurrent.isEnabled || !fieldCurrent.isVisibleToUser ||
                fieldCurrent.isPassword || fieldCurrent.text?.toString().orEmpty() != expectedText
            ) return@withLease false

            val targetCurrent = service.focusedInteractionTargetSnapshotForPackage(expectedPackage)
                ?: return@withLease false
            if (!targetBefore.identifiesSameTarget(targetCurrent) ||
                service.currentInteractionGeneration() != targetBefore.generation
            ) return@withLease false

            val sendCurrent = findUniqueSendControl(rootCurrent, expectedPackage) ?: return@withLease false
            val currentControl = identityOf(sendCurrent) ?: return@withLease false
            val livePackage = service.currentApplicationRoot()?.packageName?.toString().orEmpty()
            if (!SendDispatchPolicy.canDispatch(
                    expectedPackage = expectedPackage,
                    currentPackage = livePackage,
                    expectedText = expectedText,
                    currentText = fieldCurrent.text?.toString().orEmpty(),
                    expectedTarget = targetBefore,
                    currentTarget = targetCurrent,
                    expectedControl = sendIdentityBefore,
                    currentControl = currentControl,
                    currentGeneration = service.currentInteractionGeneration()
                )
            ) return@withLease false

            // Refresh the selected node itself immediately before the irreversible
            // click. A node may become obsolete even while the surrounding window
            // and editor remain valid.
            val refreshed = try {
                sendCurrent.refresh()
            } catch (_: Exception) {
                false
            }
            val refreshedIdentity = identityOf(sendCurrent)
            val freshPackage = service.currentApplicationRoot()?.packageName?.toString().orEmpty()
            if (!SendControlFreshnessPolicy.canDispatch(
                    refreshSucceeded = refreshed,
                    expectedPackage = expectedPackage,
                    currentPackage = freshPackage,
                    expectedControl = sendIdentityBefore,
                    currentControl = refreshedIdentity,
                    visible = sendCurrent.isVisibleToUser,
                    enabled = sendCurrent.isEnabled,
                    clickable = sendCurrent.isClickable,
                    explicitSendSemantics = hasExplicitSendSemantics(sendCurrent)
                )
            ) return@withLease false

            // A true return means the click action was dispatched, not that the
            // message was delivered. The caller must verify the postcondition.
            try {
                sendCurrent.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            } catch (_: Exception) {
                false
            }
        }
    }
}
