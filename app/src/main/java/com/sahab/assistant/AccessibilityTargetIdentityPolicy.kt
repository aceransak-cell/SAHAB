package com.sahab.assistant

/**
 * Builds a snapshot-local identity for a resolved actionable node.
 *
 * Bounds alone are not a safe identity: overlapping controls can occupy the
 * same rectangle. Include the owning app/window and semantic node identity so
 * descendants promoted to the same clickable ancestor still collapse, while
 * distinct controls with coincident bounds remain separate candidates.
 */
internal object AccessibilityTargetIdentityPolicy {
    fun create(
        packageName: String?,
        windowId: Int,
        className: String?,
        viewId: String?,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int
    ): String {
        val owner = packageName?.takeIf { it.isNotBlank() } ?: return ""
        val role = className?.takeIf { it.isNotBlank() } ?: return ""
        if (right <= left || bottom <= top) return ""
        return listOf(
            owner,
            windowId.toString(),
            role,
            viewId.orEmpty(),
            left.toString(),
            top.toString(),
            right.toString(),
            bottom.toString()
        ).joinToString("|")
    }
}
