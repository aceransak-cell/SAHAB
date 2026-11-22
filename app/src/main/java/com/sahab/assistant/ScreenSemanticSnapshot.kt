package com.sahab.assistant

/**
 * Immutable, process-local description of one visible application window.
 * Framework AccessibilityNodeInfo objects never escape the capture layer.
 */
internal data class ScreenElementSnapshot(
    val id: String,
    val parentId: String?,
    val depth: Int,
    val className: String,
    val role: String,
    val label: String,
    val hint: String,
    val stateDescription: String,
    val resourceId: String,
    val bounds: ScreenElementBounds,
    val visible: Boolean,
    val enabled: Boolean,
    val clickable: Boolean,
    val longClickable: Boolean,
    val focusable: Boolean,
    val focused: Boolean,
    val accessibilityFocused: Boolean,
    val editable: Boolean,
    val password: Boolean,
    val checkable: Boolean,
    val checked: Boolean,
    val selected: Boolean,
    val scrollable: Boolean,
    val importantForAccessibility: Boolean,
    val actions: List<String>,
    val collectionInfo: String?,
    val collectionItemInfo: String?,
    val rangeInfo: String?,
    val windowId: Int = -1
) {
    val actionable: Boolean
        get() = visible && enabled &&
            (clickable || longClickable || editable || scrollable ||
                checkable || actions.any {
                    it in setOf(
                        "نقر", "ضغط مطوّل", "تمرير للأمام", "تمرير للخلف",
                        "تمرير لأعلى", "تمرير لأسفل", "تمرير لليسار", "تمرير لليمين",
                        "إدخال نص", "توسيع", "طي", "إغلاق"
                    )
                })

    val hasLabel: Boolean
        get() = label.isNotBlank() || hint.isNotBlank() || stateDescription.isNotBlank()
}

internal data class ScreenElementBounds(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    val width: Int get() = (right - left).coerceAtLeast(0)
    val height: Int get() = (bottom - top).coerceAtLeast(0)
    val area: Long get() = width.toLong() * height.toLong()
    val isValid: Boolean get() = width > 0 && height > 0

    fun intersects(screenWidth: Int, screenHeight: Int): Boolean =
        right > 0 && bottom > 0 && left < screenWidth && top < screenHeight
}

/**
 * Fresh in-memory screen description. Persistence is deliberately left to a
 * separate, privacy-reviewed learning component.
 */
internal data class ScreenWindowDescriptor(
    val id: Int,
    val type: Int,
    val layer: Int,
    val active: Boolean,
    val focused: Boolean,
    val packageName: String,
    val className: String,
    val elementCount: Int,
    val truncated: Boolean
)

internal data class ScreenSemanticSnapshot(
    val packageName: String,
    val windowClass: String,
    val capturedAtMillis: Long,
    val screenWidth: Int,
    val screenHeight: Int,
    val density: Float,
    val elements: List<ScreenElementSnapshot>,
    val truncated: Boolean,
    val windows: List<ScreenWindowDescriptor> = emptyList()
) {
    val actionableElements: List<ScreenElementSnapshot>
        get() = elements.filter { it.actionable }

    val textElements: List<ScreenElementSnapshot>
        get() = elements.filter { it.hasLabel }

    fun toReadableText(maxElements: Int = 140): String {
        val output = ArrayList<String>()
        if (packageName.isNotBlank()) output.add("التطبيق: $packageName")
        if (windowClass.isNotBlank()) output.add("نوع النافذة: $windowClass")
        output.add(
            "خريطة الشاشة: ${screenWidth}×${screenHeight}، " +
                "العناصر المرئية ${elements.size}، العناصر التفاعلية ${actionableElements.size}"
        )
        if (windows.isNotEmpty()) {
            output.add("النوافذ المرصودة: ${windows.size}")
        }

        val interactive = actionableElements
        if (interactive.isNotEmpty()) {
            output.add("العناصر التي يمكن التفاعل معها:")
            interactive.take(maxElements).forEachIndexed { index, element ->
                val label = element.bestLabel().ifBlank { "عنصر بلا تسمية ظاهرة" }
                val bounds = element.bounds
                val state = buildList {
                    if (!element.enabled) add("معطّل")
                    if (element.selected) add("محدد")
                    if (element.checked) add("مفعّل")
                    if (element.focused) add("في التركيز")
                    if (element.scrollable) add("قابل للتمرير")
                    if (element.editable) add("حقل إدخال")
                }.joinToString("، ")
                val windowText = if (element.windowId >= 0) "النافذة ${element.windowId}؛ " else ""
                val geometry = if (bounds.isValid) {
                    "الموضع ${bounds.left},${bounds.top} إلى ${bounds.right},${bounds.bottom}"
                } else {
                    "الموضع غير متاح"
                }
                val actionsText = element.actions.take(6).joinToString("، ")
                output.add(
                    "${index + 1}. ${element.role}: $label؛ $windowText$geometry" +
                        (if (state.isNotBlank()) "؛ $state" else "") +
                        (if (actionsText.isNotBlank()) "؛ الإجراءات: $actionsText" else "")
                )
            }
        }

        val nonInteractiveText = textElements
            .filterNot { it.actionable }
            .map { it.bestLabel() }
            .filter { it.isNotBlank() }
            .distinct()
        if (nonInteractiveText.isNotEmpty()) {
            output.add("النصوص والمحتوى الظاهر:")
            nonInteractiveText.take((maxElements - output.size).coerceAtLeast(0))
                .forEach(output::add)
        }

        // Preserve the existence and semantic role of secure fields without
        // exposing their value, hint, resource text, or any entered content.
        val protectedFieldRoles = elements
            .filter { it.visible && it.password }
            .map { it.role.ifBlank { "حقل محمي" } }
            .distinct()
        if (protectedFieldRoles.isNotEmpty()) {
            output.add("حقول محمية (من دون قراءة محتواها):")
            protectedFieldRoles.take((maxElements - output.size).coerceAtLeast(0))
                .forEach(output::add)
        }

        if (truncated) output.add("تنبيه: تم بلوغ حد أمان جمع العناصر؛ قد توجد عناصر إضافية.")
        return output.joinToString("\n")
    }

    private fun ScreenElementSnapshot.bestLabel(): String =
        listOf(label, hint, stateDescription)
            .map { it.replace(Regex("\\s+"), " ").trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString("؛ ")
}
