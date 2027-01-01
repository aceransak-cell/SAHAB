package com.sahab.assistant

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.os.Build
import android.util.DisplayMetrics
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Converts the live Android accessibility tree into a bounded, immutable screen map.
 * No framework node is retained and editable field values are never copied.
 */
internal object AccessibilityScreenSnapshotReader {
    private const val MAX_NODES = 2_500
    private const val MAX_DEPTH = 50
    private const val MAX_LABEL_LENGTH = 512

    fun capture(
        service: AccessibilityService,
        nowMillis: Long = System.currentTimeMillis()
    ): ScreenSemanticSnapshot {
        val metrics = service.resources.displayMetrics
        // The system IME and accessibility overlays can become the active
        // window while the user's app remains visible underneath. They are not
        // the screen content SAHAB is being asked to understand, so only collect
        // application windows and rank them by focus/visibility ownership.
        val availableWindows = runCatching { service.windows }.getOrNull()
        val windowSnapshots = availableWindows.orEmpty()
            .asSequence()
            .filter { isApplicationWindow(it.type) }
            .mapNotNull { window ->
                val root = runCatching { window.root }.getOrNull() ?: return@mapNotNull null
                val windowBounds = runCatching {
                    Rect().also { window.getBoundsInScreen(it) }
                }.getOrNull()
                val snapshot = capture(
                    root = root,
                    metrics = metrics,
                    nowMillis = nowMillis,
                    windowId = window.id,
                    windowBounds = windowBounds
                )
                val descriptor = ScreenWindowDescriptor(
                    id = window.id,
                    type = window.type,
                    layer = window.layer,
                    active = window.isActive,
                    focused = window.isFocused,
                    packageName = snapshot.packageName,
                    className = snapshot.windowClass,
                    elementCount = snapshot.elements.size,
                    truncated = snapshot.truncated
                )
                descriptor to snapshot.elements
            }
            .toList()

        if (windowSnapshots.isEmpty()) {
            // If Android returned a non-empty window list but none belongs to
            // an application, the active surface is likely an IME/system
            // overlay. Do not misreport keyboard controls as the app screen.
            if (!availableWindows.isNullOrEmpty()) {
                return emptySnapshot(metrics, nowMillis)
            }
            // Some OEM builds deny window enumeration even when the service
            // still exposes the active application root. Keep this fallback
            // only when window enumeration itself is unavailable/empty.
            val root = service.rootInActiveWindow ?: return emptySnapshot(metrics, nowMillis)
            return capture(root, metrics, nowMillis)
        }

        val ordered = windowSnapshots.sortedWith(
            compareByDescending<Pair<ScreenWindowDescriptor, List<ScreenElementSnapshot>>> { it.first.active }
                .thenByDescending { it.first.focused }
                .thenByDescending { it.first.layer }
        )
        val primary = ordered.first()
        return ScreenSemanticSnapshot(
            packageName = primary.first.packageName,
            windowClass = primary.first.className,
            capturedAtMillis = nowMillis,
            screenWidth = metrics.widthPixels.coerceAtLeast(1),
            screenHeight = metrics.heightPixels.coerceAtLeast(1),
            density = metrics.density.coerceAtLeast(0.1f),
            elements = ordered.flatMap { it.second },
            truncated = ordered.any { it.first.truncated },
            windows = ordered.map { it.first }
        )
    }

    internal fun isApplicationWindow(type: Int): Boolean =
        type == android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION

    private fun emptySnapshot(
        metrics: DisplayMetrics,
        nowMillis: Long
    ) = ScreenSemanticSnapshot(
        packageName = "",
        windowClass = "",
        capturedAtMillis = nowMillis,
        screenWidth = metrics.widthPixels.coerceAtLeast(1),
        screenHeight = metrics.heightPixels.coerceAtLeast(1),
        density = metrics.density.coerceAtLeast(0.1f),
        elements = emptyList(),
        truncated = false
    )

    fun capture(
        root: AccessibilityNodeInfo,
        metrics: DisplayMetrics,
        nowMillis: Long = System.currentTimeMillis(),
        windowId: Int = -1,
        windowBounds: Rect? = null
    ): ScreenSemanticSnapshot {
        val elements = ArrayList<ScreenElementSnapshot>()
        var visited = 0
        var truncated = false
        val screenWidth = metrics.widthPixels.coerceAtLeast(1)
        val screenHeight = metrics.heightPixels.coerceAtLeast(1)

        val windowClip = windowBounds?.toSnapshotBounds()
        fun visit(
            node: AccessibilityNodeInfo,
            parentId: String?,
            depth: Int,
            id: String,
            scrollableAncestorBounds: List<ScreenElementBounds>
        ) {
            if (depth > MAX_DEPTH || visited >= MAX_NODES) {
                truncated = true
                return
            }
            visited++
            if (depth > 0 && !node.isVisibleToUser) return

            val rawBounds = Rect().also(node::getBoundsInScreen).toSnapshotBounds()
            val clippedBounds = ScreenBoundsClipper.clip(
                bounds = rawBounds,
                screenWidth = screenWidth,
                screenHeight = screenHeight,
                windowBounds = windowClip,
                scrollableAncestorBounds = scrollableAncestorBounds
            )
            // A scroll container outside its viewport cannot expose visible descendants.
            if (node.isScrollable && clippedBounds == null) return

            if (node.isPassword) {
                if (clippedBounds == null) return
                elements.add(
                    ScreenElementSnapshot(
                        id = id, parentId = parentId, depth = depth,
                        className = node.className?.toString().orEmpty(),
                        role = "حقل محمي", label = "", hint = "", stateDescription = "",
                        resourceId = node.viewIdResourceName.orEmpty(),
                        bounds = clippedBounds ?: ScreenElementBounds(0, 0, 0, 0),
                        visible = node.isVisibleToUser && clippedBounds != null, enabled = node.isEnabled,
                        clickable = node.isClickable, longClickable = node.isLongClickable,
                        focusable = node.isFocusable, focused = node.isFocused,
                        accessibilityFocused = node.isAccessibilityFocused,
                        editable = node.isEditable, password = true,
                        checkable = node.isCheckable, checked = node.isChecked,
                        selected = node.isSelected, scrollable = node.isScrollable,
                        importantForAccessibility = node.isImportantForAccessibility,
                        actions = actionNames(node), customActions = customActionSnapshots(node), collectionInfo = null,
                        collectionItemInfo = null, rangeInfo = null,
                        windowId = windowId
                    )
                )
                return
            }

            val editable = node.isEditable
            val rawText = if (editable) "" else node.text?.toString().orEmpty()
            val contentDescription = node.contentDescription?.toString().orEmpty()
            val hint = node.hintText?.toString().orEmpty()
            val stateDescription = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                node.stateDescription?.toString().orEmpty()
            } else ""
            val tooltip = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                node.tooltipText?.toString().orEmpty()
            } else ""
            val label = combineLabels(rawText, contentDescription)
            val safeHint = combineLabels(hint, tooltip)
            val actions = actionNames(node)
            val customActions = customActionSnapshots(node)
            val role = roleFor(node.className?.toString().orEmpty(), editable)
            val isImage = role == "صورة" || role == "زر صورة"
            val hasUsefulBounds = clippedBounds?.isValid == true
            val relevant = label.isNotBlank() || safeHint.isNotBlank() ||
                stateDescription.isNotBlank() || node.isClickable || node.isLongClickable ||
                node.isFocusable || editable || node.isScrollable || node.isCheckable ||
                actions.any { action -> action in ACTIONABLE_ACTION_NAMES } ||
                customActions.isNotEmpty() ||
                (isImage && hasUsefulBounds)

            if (relevant && clippedBounds != null) {
                elements.add(
                    ScreenElementSnapshot(
                        id = id, parentId = parentId, depth = depth,
                        className = node.className?.toString().orEmpty(),
                        role = role, label = label, hint = safeHint,
                        stateDescription = stateDescription.take(MAX_LABEL_LENGTH),
                        resourceId = node.viewIdResourceName.orEmpty(),
                        bounds = clippedBounds,
                        visible = node.isVisibleToUser, enabled = node.isEnabled,
                        clickable = node.isClickable, longClickable = node.isLongClickable,
                        focusable = node.isFocusable, focused = node.isFocused,
                        accessibilityFocused = node.isAccessibilityFocused,
                        editable = editable, password = false,
                        checkable = node.isCheckable, checked = node.isChecked,
                        selected = node.isSelected, scrollable = node.isScrollable,
                        importantForAccessibility = node.isImportantForAccessibility,
                        actions = actions, customActions = customActions, collectionInfo = collectionInfo(node),
                        collectionItemInfo = collectionItemInfo(node),
                        rangeInfo = rangeInfo(node),
                        windowId = windowId
                    )
                )
            }

            for (index in 0 until node.childCount) {
                if (visited >= MAX_NODES) {
                    truncated = true
                    break
                }
                val child = node.getChild(index) ?: continue
                val childScrollClips = if (node.isScrollable) {
                    scrollableAncestorBounds + clippedBounds!!
                } else {
                    scrollableAncestorBounds
                }
                visit(child, id, depth + 1, "$id.$index", childScrollClips)
            }
        }

        visit(root, null, 0, "n0", emptyList())
        return ScreenSemanticSnapshot(
            packageName = root.packageName?.toString().orEmpty(),
            windowClass = root.className?.toString().orEmpty(),
            capturedAtMillis = nowMillis,
            screenWidth = screenWidth,
            screenHeight = screenHeight,
            density = metrics.density.coerceAtLeast(0.1f),
            elements = ScreenSemanticLabelFolder.apply(elements),
            truncated = truncated
        )
    }

    private fun Rect.toSnapshotBounds() =
        ScreenElementBounds(left, top, right, bottom)

    private fun combineLabels(first: String, second: String): String =
        listOf(first, second)
            .map { it.replace(Regex("\\s+"), " ").trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString("؛ ")
            .take(MAX_LABEL_LENGTH)

    private fun roleFor(className: String, editable: Boolean): String {
        val name = className.substringAfterLast('.').lowercase()
        if (editable) return "حقل إدخال"
        return when {
            name.contains("imagebutton") -> "زر صورة"
            name.contains("button") -> "زر"
            name.contains("edittext") -> "حقل إدخال"
            name.contains("checkbox") -> "مربع اختيار"
            name.contains("radiobutton") -> "زر اختيار"
            name.contains("switch") || name.contains("togglebutton") -> "مفتاح تبديل"
            name.contains("spinner") -> "قائمة منسدلة"
            name.contains("seekbar") -> "منزلق"
            name.contains("progressbar") -> "مؤشر تقدم"
            name.contains("recyclerview") || name.contains("listview") -> "قائمة"
            name.contains("scrollview") -> "منطقة تمرير"
            name.contains("webview") -> "محتوى ويب"
            name.contains("toolbar") -> "شريط أدوات"
            name == "tab" || name.contains("tabwidget") || name.endsWith("tabview") -> "تبويب"
            name.contains("imageview") -> "صورة"
            name.contains("textview") -> "نص"
            name.contains("surfaceview") || name.contains("textureview") -> "سطح رسومي"
            else -> "عنصر واجهة"
        }
    }

    private fun actionNames(node: AccessibilityNodeInfo): List<String> =
        node.actionList.mapNotNull { action ->
            when (action.id) {
                AccessibilityNodeInfo.ACTION_CLICK -> "نقر"
                AccessibilityNodeInfo.ACTION_LONG_CLICK -> "ضغط مطوّل"
                AccessibilityNodeInfo.ACTION_FOCUS -> "تركيز"
                AccessibilityNodeInfo.ACTION_CLEAR_FOCUS -> "إزالة التركيز"
                AccessibilityNodeInfo.ACTION_SELECT -> "تحديد"
                AccessibilityNodeInfo.ACTION_CLEAR_SELECTION -> "إلغاء التحديد"
                AccessibilityNodeInfo.ACTION_SCROLL_FORWARD -> "تمرير للأمام"
                AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD -> "تمرير للخلف"
                AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_UP.id -> "تمرير لأعلى"
                AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_DOWN.id -> "تمرير لأسفل"
                AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_LEFT.id -> "تمرير لليسار"
                AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_RIGHT.id -> "تمرير لليمين"
                AccessibilityNodeInfo.ACTION_SET_TEXT -> "إدخال نص"
                AccessibilityNodeInfo.ACTION_SET_SELECTION -> "تحديد نص"
                AccessibilityNodeInfo.ACTION_COPY -> "نسخ"
                AccessibilityNodeInfo.ACTION_PASTE -> "لصق"
                AccessibilityNodeInfo.ACTION_CUT -> "قص"
                AccessibilityNodeInfo.ACTION_EXPAND -> "توسيع"
                AccessibilityNodeInfo.ACTION_COLLAPSE -> "طي"
                AccessibilityNodeInfo.ACTION_DISMISS -> "إغلاق"
                AccessibilityNodeInfo.AccessibilityAction.ACTION_SHOW_ON_SCREEN.id -> "إظهار على الشاشة"
                else -> null
            }
        }.distinct()


    /**
     * Preserve the labels and IDs of app-defined accessibility actions.
     * IDs are valid only for a freshly resolved live node and are never stable identities.
     */
    private fun customActionSnapshots(node: AccessibilityNodeInfo): List<ScreenCustomActionSnapshot> =
        runCatching {
            node.actionList.asSequence()
                .filter { it.id >= 0x01000000 }
                .mapNotNull { action ->
                    val label = action.label?.toString()
                        ?.replace(Regex("\\s+"), " ")
                        ?.trim()
                        ?.take(MAX_LABEL_LENGTH)
                        ?.takeIf { it.isNotBlank() }
                        ?: return@mapNotNull null
                    ScreenCustomActionSnapshot(action.id, label)
                }
                .distinctBy { it.id }
                .take(12)
                .toList()
        }.getOrDefault(emptyList())

    private val ACTIONABLE_ACTION_NAMES = setOf(
        "نقر", "ضغط مطوّل", "تركيز", "تمرير للأمام", "تمرير للخلف",
        "تمرير لأعلى", "تمرير لأسفل", "تمرير لليسار", "تمرير لليمين",
        "إدخال نص", "توسيع", "طي", "إغلاق"
    )

    private fun collectionInfo(node: AccessibilityNodeInfo): String? {
        val info = node.collectionInfo ?: return null
        return "rows=$info.rowCount,columns=$info.columnCount,hierarchical=$info.isHierarchical"
    }

    private fun collectionItemInfo(node: AccessibilityNodeInfo): String? {
        val info = node.collectionItemInfo ?: return null
        return "row=$info.rowIndex,rowSpan=$info.rowSpan,column=$info.columnIndex,columnSpan=$info.columnSpan"
    }

    private fun rangeInfo(node: AccessibilityNodeInfo): String? {
        val info = node.rangeInfo ?: return null
        return "type=$info.type,current=$info.current,min=$info.min,max=$info.max"
    }
}
