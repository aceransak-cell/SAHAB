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
    val windowId: Int = -1,
    /** App-defined Android accessibility actions; IDs are short-lived action handles. */
    val customActions: List<ScreenCustomActionSnapshot> = emptyList()
) {
    val actionable: Boolean
        get() = visible && enabled &&
            (clickable || longClickable || editable || scrollable ||
                checkable || customActions.isNotEmpty() || actions.any {
                    it in setOf(
                        "نقر", "ضغط مطوّل", "تمرير للأمام", "تمرير للخلف",
                        "تمرير لأعلى", "تمرير لأسفل", "تمرير لليسار", "تمرير لليمين",
                        "إدخال نص", "توسيع", "طي", "إغلاق"
                    )
                })

    val hasLabel: Boolean
        get() = label.isNotBlank() || hint.isNotBlank() || stateDescription.isNotBlank()
}

internal data class ScreenCustomActionSnapshot(
    val id: Int,
    val label: String
)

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

private data class ScreenContextHint(
    val label: String,
    val evidence: List<String>,
    val sensitive: Boolean = false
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

        // Context is an explanatory hint only. It never authorizes an action.
        inferScreenContext()?.let { context ->
            output.add("سياق الشاشة (استدلال أولي غير تنفيذي): ${context.label}")
            output.add("مؤشرات التصنيف: ${context.evidence.joinToString("، ")}")
            if (context.sensitive) {
                output.add(
                    "تنبيه أمان: قد تتضمن الشاشة بيانات أو إجراءً حساساً؛ " +
                        "لا تنفّذ كتابة أو إرسالاً أو دفعاً اعتماداً على هذا التصنيف وحده."
                )
            }
        }

        val interactive = actionableElements
        val composerFields = elements.filter { isPossibleMessageComposer(it) }
        if (composerFields.isNotEmpty()) {
            output.add("تحليل منطقة الكتابة:")
            composerFields.take(3).forEach { field ->
                output.add(
                    "حقل كتابة محتمل للرسالة: ${field.bestLabel().ifBlank { "حقل نص سفلي" }}؛ " +
                        "الموضع ${field.bounds.left},${field.bounds.top} إلى " +
                        "${field.bounds.right},${field.bounds.bottom}"
                )
                nearbyComposerActions(field).take(5).forEach { action ->
                    output.add(
                        "عنصر مجاور لحقل الرسالة: ${action.bestLabel().ifBlank { symbolMeaning(action) ?: action.role }}؛ " +
                            "الدلالة المحتملة: ${inferFunction(action)}"
                    )
                }
            }
        }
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
                val actionsText = (element.actions + element.customActions.map { "إجراء مخصص #${it.id}: ${it.label}" })
                    .take(10).joinToString("، ")
                val semantic = inferFunction(element)
                val symbol = symbolMeaning(element)
                output.add(
                    "${index + 1}. ${element.role}: $label؛ $windowText$geometry" +
                        (if (semantic.isNotBlank()) "؛ الفهم الدلالي: $semantic" else "") +
                        (if (symbol != null) "؛ وصف الرمز: $symbol" else "") +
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

    /**
     * Provides a conservative, explainable screen-context hint for reading.
     * App text is untrusted evidence: this classification is descriptive only
     * and must never authorize clicks, typing, sending, purchases, or deletion.
     */
    private fun inferScreenContext(): ScreenContextHint? {
        val visible = elements.filter { it.visible }
        val publicText = visible.asSequence()
            .filterNot { it.password }
            .flatMap {
                sequenceOf(it.label, it.hint, it.stateDescription, it.resourceId, it.className)
            }
            .plus(sequenceOf(windowClass))
            .filter { it.isNotBlank() }
            .joinToString(" ")
            .lowercase()

        fun hasAny(vararg terms: String): Boolean =
            terms.any { publicText.contains(it.lowercase()) }

        val dialogLike = windowClass.contains("dialog", ignoreCase = true) ||
            visible.any {
                it.role.contains("حوار") || it.className.contains("dialog", ignoreCase = true)
            }

        if (dialogLike && hasAny(
                "permission", "allow", "deny", "السماح", "رفض الإذن",
                "أثناء استخدام التطبيق", "разрешить", "запретить"
            )
        ) {
            return ScreenContextHint(
                label = "حوار إذن أو صلاحية محتمل",
                evidence = listOf("بنية حوار", "نصوص سماح/رفض أو إذن")
            )
        }

        if (hasAny(
                "confirm payment", "payment method", "checkout", "pay now",
                "تأكيد الدفع", "إتمام الشراء", "طريقة الدفع", "بطاقة بنكية", "رقم البطاقة"
            )
        ) {
            return ScreenContextHint(
                label = "شاشة دفع أو شراء محتملة",
                evidence = listOf("مصطلحات دفع أو بيانات بطاقة"),
                sensitive = true
            )
        }

        val hasPasswordField = visible.any { it.password }
        if (hasPasswordField && hasAny(
                "sign in", "log in", "login", "تسجيل الدخول",
                "رمز التحقق", "verification code", "one-time code"
            )
        ) {
            return ScreenContextHint(
                label = "شاشة تسجيل دخول أو تحقق محتملة",
                evidence = listOf("وجود حقل محمي", "مصطلحات دخول أو تحقق"),
                sensitive = true
            )
        }

        val messageComposer = visible.filter { isPossibleMessageComposer(it) }
        val hasSendControl = visible.any {
            it.clickable && inferFunction(it).contains("إرسال")
        }
        if (messageComposer.isNotEmpty() &&
            (hasSendControl || hasAny("محادثة", "conversation", "chat", "رسالة", "message", "сообщение"))
        ) {
            return ScreenContextHint(
                label = "شاشة محادثة أو كتابة رسالة محتملة",
                evidence = buildList {
                    add("حقل كتابة مرشح")
                    if (hasSendControl) add("عنصر إرسال معلن")
                    if (hasAny("محادثة", "conversation", "chat", "رسالة", "message", "сообщение")) {
                        add("مصطلحات محادثة")
                    }
                }
            )
        }

        val hasSearchField = visible.any {
            it.editable && !it.password && inferFunction(it) == "حقل بحث"
        }
        if (hasSearchField || hasAny("نتائج البحث", "search results")) {
            return ScreenContextHint(
                label = "شاشة بحث أو نتائج بحث محتملة",
                evidence = listOf(if (hasSearchField) "حقل بحث" else "عنوان نتائج بحث")
            )
        }

        if (hasAny("الإعدادات", "settings") &&
            hasAny(
                "wifi", "wi-fi", "bluetooth", "الشبكة", "الشاشة",
                "display", "الصوت", "sound", "الخصوصية", "privacy"
            )
        ) {
            return ScreenContextHint(
                label = "شاشة إعدادات محتملة",
                evidence = listOf("عنوان إعدادات", "خيار نظام أو تفضيل")
            )
        }

        if (visible.any {
                it.role.contains("مؤشر تقدم") ||
                    it.className.contains("ProgressBar", ignoreCase = true)
            } || hasAny("جار التحميل", "جاري التحميل", "loading", "загрузка")
        ) {
            return ScreenContextHint(
                label = "شاشة تحميل أو انتظار محتملة",
                evidence = listOf("مؤشر تقدم أو عبارة تحميل")
            )
        }

        if (hasAny("حدث خطأ", "تعذر إكمال", "فشل", "something went wrong", "error occurred")) {
            return ScreenContextHint(
                label = "شاشة خطأ محتملة",
                evidence = listOf("عبارة خطأ أو فشل")
            )
        }

        return null
    }

    /**
     * Interprets controls from Android accessibility semantics, resource IDs,
     * Unicode symbol names, and relative geometry. Descriptions are not
     * authorization to act: execution must resolve a fresh unique node.
     */
    private fun inferFunction(element: ScreenElementSnapshot): String {
        val customActionText = element.customActions.joinToString(" ") { it.label }
        val raw = listOf(element.label, element.hint, element.stateDescription,
            element.resourceId, element.className, customActionText).joinToString(" ").lowercase()
        if (element.password) return "حقل محمي؛ لا تقرأ محتواه"
        if (element.editable) {
            return when {
                containsAny(raw, "search", "query", "بحث", "ابحث", "поиск") -> "حقل بحث"
                containsAny(raw, "message", "chat_input", "composer", "رسالة", "اكتب", "сообщение") ->
                    "حقل كتابة رسالة"
                isPossibleMessageComposer(element) ->
                    "حقل نص سفلي؛ مرشح لحقل كتابة رسالة بحسب العناصر المجاورة"
                else -> "حقل إدخال نص"
            }
        }
        if (containsAny(raw, "send", "message_send", "send_message", "ارسال", "إرسال",
                "بعث", "отправить")) return "زر إرسال مرجح من الاسم أو الوصف"
        if (containsAny(raw, "attach", "attachment", "paperclip", "ملف مرفق",
                "إرفاق", "مرفق", "скрепка")) return "زر إرفاق ملف أو وسائط"
        if (containsAny(raw, "emoji", "emoticon", "sticker", "ملصق", "رمز تعبيري",
                "смайл")) return "زر فتح الرموز التعبيرية أو الملصقات"
        if (containsAny(raw, "menu", "more_vert", "more_horiz", "overflow",
                "القائمة", "المزيد", "меню")) return "زر قائمة أو خيارات إضافية"
        if (containsAny(raw, "back", "navigate_up", "arrow_back", "رجوع", "عودة",
                "السابق", "назад")) return "زر رجوع أو انتقال للشاشة السابقة"
        if (containsAny(raw, "search", "بحث", "ابحث", "поиск")) return "زر أو عنصر بحث"
        if (element.customActions.isNotEmpty()) {
            val labels = element.customActions.map { it.label }.distinct().take(4)
            if (labels.isNotEmpty()) return "إجراءات مخصصة يعلنها التطبيق: ${labels.joinToString("، ")}"
        }
        val symbol = symbolMeaning(element).orEmpty()
        if (element.clickable && nearbyComposerField(element) != null &&
            (symbol.contains("سهم") || symbol.contains("رمز إرسال"))) {
            return "مرشح زر إرسال؛ رمز مجاور لحقل الرسالة في صف الكتابة"
        }
        if (element.clickable && nearbyComposerField(element) != null &&
            symbol.contains("وجه تعبيري")) {
            return "مرشح زر فتح لوحة الرموز التعبيرية"
        }
        if (element.clickable && symbol.contains("رمز قائمة")) {
            return "زر قائمة محتمل؛ تحقق من موضعه ووصفه"
        }
        if (element.clickable && isTopBar(element) &&
            symbol.contains("سهم")) {
            return "مرشح زر تنقل علوي؛ لا يُحسم أنه رجوع من شكل السهم وحده"
        }
        return symbolMeaning(element) ?: when {
            element.scrollable -> "منطقة قابلة للتمرير"
            element.checkable -> "عنصر اختيار أو تبديل"
            element.clickable -> "عنصر قابل للنقر؛ الوظيفة غير محسومة"
            else -> ""
        }
    }

    private fun isPossibleMessageComposer(element: ScreenElementSnapshot): Boolean {
        if (!element.editable || element.password || !element.visible) return false
        val raw = listOf(element.label, element.hint, element.resourceId).joinToString(" ").lowercase()
        if (containsAny(raw, "message", "composer", "chat_input", "رسالة", "сообщение")) return true
        return element.bounds.isValid &&
            element.bounds.bottom > screenHeight * 0.58f &&
            nearbyComposerActions(element).isNotEmpty()
    }

    private fun nearbyComposerField(element: ScreenElementSnapshot): ScreenElementSnapshot? =
        elements.asSequence()
            .filter { it !== element && it.editable && !it.password && it.visible && it.bounds.isValid }
            .filter { field ->
                val verticalDistance = kotlin.math.abs(field.bounds.centerY() - element.bounds.centerY())
                val allowed = maxOf(field.bounds.height, element.bounds.height, 1) * 2
                verticalDistance <= allowed &&
                    kotlin.math.abs(field.bounds.centerX() - element.bounds.centerX()) <= screenWidth * 0.45f &&
                    field.bounds.bottom > screenHeight * 0.5f
            }
            .firstOrNull()

    private fun nearbyComposerActions(field: ScreenElementSnapshot): List<ScreenElementSnapshot> =
        elements.asSequence()
            .filter { it !== field && it.visible && it.enabled && it.clickable && !it.editable && it.bounds.isValid }
            .filter { action ->
                val verticalDistance = kotlin.math.abs(action.bounds.centerY() - field.bounds.centerY())
                verticalDistance <= maxOf(field.bounds.height, action.bounds.height, 1) * 1.5f &&
                    kotlin.math.abs(action.bounds.centerX() - field.bounds.centerX()) <= screenWidth * 0.45f &&
                    action.bounds.bottom > screenHeight * 0.5f
            }
            .sortedBy { kotlin.math.abs(it.bounds.centerX() - field.bounds.centerX()) }
            .toList()

    private fun isTopBar(element: ScreenElementSnapshot): Boolean =
        element.bounds.isValid && element.bounds.top < screenHeight * 0.22f

    private fun containsAny(value: String, vararg terms: String): Boolean =
        terms.any { value.contains(it) }

    private fun symbolMeaning(element: ScreenElementSnapshot): String? {
        val text = listOf(element.label, element.hint, element.stateDescription,
            element.resourceId).joinToString(" ")
        var index = 0
        val unicodeParts = linkedSetOf<String>()
        while (index < text.length) {
            val codePoint = text.codePointAt(index)
            val glyph = String(Character.toChars(codePoint))
            val name = runCatching { Character.getName(codePoint) }.getOrNull().orEmpty()
            val type = Character.getType(codePoint)
            if (name.isNotBlank() &&
                (type == Character.OTHER_SYMBOL.toInt() || type == Character.MODIFIER_SYMBOL.toInt())
            ) {
                unicodeParts.add(name)
            }
            when {
                codePoint == 0x2630 || codePoint == 0x22EE ||
                    codePoint == 0x22EF || codePoint == 0x22F1 ->
                    return "رمز قائمة أو خيارات إضافية ($glyph)"
                name.contains("ARROW") -> {
                    val direction = when {
                        name.contains("LEFT") && name.contains("RIGHT") -> "يمين ويسار"
                        name.contains("UP") && name.contains("DOWN") -> "أعلى وأسفل"
                        name.contains("NORTH") && name.contains("EAST") -> "شمال شرقي"
                        name.contains("NORTH") && name.contains("WEST") -> "شمال غربي"
                        name.contains("SOUTH") && name.contains("EAST") -> "جنوب شرقي"
                        name.contains("SOUTH") && name.contains("WEST") -> "جنوب غربي"
                        name.contains("LEFT") -> "اليسار"
                        name.contains("RIGHT") -> "اليمين"
                        name.contains("UP") -> "الأعلى"
                        name.contains("DOWN") -> "الأسفل"
                        else -> "اتجاه مركب"
                    }
                    return "سهم Unicode باتجاه $direction ($glyph)"
                }
                name.contains("PAPER PLANE") || name.contains("ENVELOPE WITH DOWNWARDS ARROW") ->
                    return "رمز إرسال أو رسالة ($glyph)"
                name.contains("FACE") || name.contains("SMILE") || name.contains("GRIN") ->
                    return "وجه تعبيري Unicode ($glyph؛ $name)"
                name.contains("HEART") -> return "رمز قلب Unicode ($glyph)"
                name.contains("PAPERCLIP") || name.contains("CLIP") ->
                    return "رمز مشبك أو إرفاق ($glyph)"
            }
            index += Character.charCount(codePoint)
        }
        if (unicodeParts.isNotEmpty()) {
            val names = unicodeParts.take(4).joinToString("، ")
            return "رمز أو تسلسل Unicode؛ وصفه الاسمي: $names"
        }
        return null
    }

    private fun ScreenElementBounds.centerX(): Float = (left + right) / 2f
    private fun ScreenElementBounds.centerY(): Float = (top + bottom) / 2f

    private fun ScreenElementSnapshot.bestLabel(): String =
        listOf(label, hint, stateDescription)
            .map { it.replace(Regex("\\s+"), " ").trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString("؛ ")
}
