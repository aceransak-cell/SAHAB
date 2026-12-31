package com.sahab.assistant

/**
 * Combines model regions, OCR word geometry and the live accessibility snapshot.
 *
 * OCR is attached to an Accessibility element only after text, geometry and
 * owning application-window identity agree. Visual/OCR-only evidence never
 * becomes an actionable target.
 */
internal object ScreenPerceptionFusion {
    private const val MAX_REGIONS = 500
    private const val MIN_ACCESSIBILITY_OVERLAP = 0.55f
    private const val MIN_OCR_OVERLAP = 0.35f
    private const val MIN_OCR_CONFIDENCE = 45f
    private const val CROSS_WINDOW_GEOMETRY_AMBIGUITY_MARGIN = 0.12f
    private const val SAME_WINDOW_GEOMETRY_AMBIGUITY_MARGIN = 0.025f

    fun fuse(
        snapshot: ScreenSemanticSnapshot,
        ocr: OcrResult?,
        visualCandidates: List<ScreenVisualCandidate>,
        geometry: ScreenImageGeometry
    ): List<ScreenPerceptionRegion> {
        if (!geometry.isValid) return emptyList()

        val trustedWindowIds = snapshot.windows.asSequence()
            .filter {
                it.id >= 0 && it.packageName == snapshot.packageName &&
                    (it.active || it.focused)
            }
            .map { it.id }
            .toSet()

        val accessibility = snapshot.elements.asSequence()
            .filter { it.visible && it.bounds.isValid }
            .filter { snapshot.windows.isEmpty() || it.windowId in trustedWindowIds }
            .mapNotNull { element ->
                val normalized = geometry.toNormalized(element.bounds) ?: return@mapNotNull null
                AccessibilityEvidence(element, normalized)
            }
            .toList()

        val ocrImage = ocr?.takeIf {
            it.failureMessage == null && it.imageWidth == geometry.imageWidth &&
                it.imageHeight == geometry.imageHeight
        }
        val ocrLines = ocrImage?.let { source ->
            val safeWords = source.words.asSequence()
                .take(OcrResult.MAX_WORDS)
                .filter { word ->
                    val bounds = word.bounds
                    word.hasUsableGeometry &&
                        bounds.left >= 0 && bounds.top >= 0 &&
                        bounds.right <= source.imageWidth &&
                        bounds.bottom <= source.imageHeight &&
                        word.confidence.isFinite() &&
                        word.confidence in 0f..100f
                }
                .toList()
            OcrLineGrouper.group(safeWords).mapNotNull { line ->
                if (!line.confidence.isFinite() || line.confidence < MIN_OCR_CONFIDENCE) {
                    return@mapNotNull null
                }
                val normalized = NormalizedScreenRect(
                    line.bounds.left.toFloat() / source.imageWidth,
                    line.bounds.top.toFloat() / source.imageHeight,
                    line.bounds.right.toFloat() / source.imageWidth,
                    line.bounds.bottom.toFloat() / source.imageHeight
                ).clamp() ?: return@mapNotNull null
                OcrEvidence(line, normalized)
            }.take(MAX_REGIONS)
        }.orEmpty()

        val ocrAccessibilityMatches = ocrLines.mapIndexedNotNull { index, item ->
            val match = OcrAccessibilityEvidenceMatcher.match(
                line = item.line,
                lineBounds = item.bounds,
                snapshot = snapshot,
                geometry = geometry
            ) ?: return@mapIndexedNotNull null
            index to match
        }.toMap()

        val usedAccessibilityIds = mutableSetOf<String>()
        val usedOcrIndices = mutableSetOf<Int>()
        val regions = mutableListOf<ScreenPerceptionRegion>()

        visualCandidates.asSequence()
            .filter { it.isUsable }
            .sortedByDescending { it.confidence }
            .take(MAX_REGIONS)
            .forEach { candidate ->
                val availableAccessibility = accessibility.filter {
                    accessibilityIdentity(it.element) !in usedAccessibilityIds
                }
                val accessibleMatch = uniqueAccessibilityMatch(candidate.bounds, availableAccessibility)

                val ocrMatch = ocrLines.mapIndexedNotNull { index, line ->
                    if (index in usedOcrIndices) return@mapIndexedNotNull null
                    val accessibilityMatch = ocrAccessibilityMatches[index]
                    if (accessibleMatch != null &&
                        !accessibilityMatch.matches(accessibleMatch.element)
                    ) return@mapIndexedNotNull null
                    if (accessibleMatch == null && accessibilityMatch != null) {
                        return@mapIndexedNotNull null
                    }
                    val coverage = overlapCoverage(candidate.bounds, line.bounds)
                    if (coverage >= MIN_OCR_OVERLAP) index to (line to coverage) else null
                }.maxByOrNull { it.second.second }

                val evidence = linkedSetOf(candidate.source)
                if (accessibleMatch != null) {
                    evidence.add(ScreenPerceptionSource.ACCESSIBILITY)
                    usedAccessibilityIds.add(accessibilityIdentity(accessibleMatch.element))
                }
                val ocrLine = ocrMatch?.let { match ->
                    usedOcrIndices.add(match.first)
                    evidence.add(ScreenPerceptionSource.OCR)
                    match.second.first.line
                }

                val accessibleElement = accessibleMatch?.element
                val caption = listOf(
                    candidate.caption,
                    ocrLine?.text.orEmpty(),
                    accessibleElement?.let(::bestLabel).orEmpty()
                ).firstOrNull { it.isNotBlank() }.orEmpty()

                regions.add(
                    ScreenPerceptionRegion(
                        bounds = candidate.bounds,
                        role = candidate.role.takeIf { it != ScreenVisualRole.UNKNOWN }
                            ?: accessibleElement?.let { roleFrom(it.role + " " + it.className) }
                            ?: ScreenVisualRole.UNKNOWN,
                        caption = caption.take(512),
                        confidence = candidate.confidence,
                        evidence = evidence,
                        accessibilityElementId = accessibleElement?.let(::accessibilityIdentity),
                        accessibilityActionable = accessibleElement?.actionable == true
                    )
                )
            }

        accessibility.forEach { item ->
            val elementIdentity = accessibilityIdentity(item.element)
            if (elementIdentity in usedAccessibilityIds || regions.size >= MAX_REGIONS) return@forEach
            val matchedOcr = ocrAccessibilityMatches.entries
                .asSequence()
                .filter { it.value.matches(item.element) && it.key !in usedOcrIndices }
                .maxByOrNull { it.value.score }
            val evidence = linkedSetOf(ScreenPerceptionSource.ACCESSIBILITY)
            val ocrLine = matchedOcr?.let { match ->
                usedOcrIndices.add(match.key)
                evidence.add(ScreenPerceptionSource.OCR)
                ocrLines[match.key].line.text
            }
            val label = bestLabel(item.element).ifBlank { ocrLine.orEmpty() }
            regions.add(
                ScreenPerceptionRegion(
                    bounds = item.bounds,
                    role = roleFrom(item.element.role + " " + item.element.className),
                    caption = label.take(512),
                    confidence = 1f,
                    evidence = evidence,
                    accessibilityElementId = elementIdentity,
                    accessibilityActionable = item.element.actionable
                )
            )
        }

        ocrLines.forEachIndexed { index, item ->
            if (index in usedOcrIndices || regions.size >= MAX_REGIONS) return@forEachIndexed
            val matchedElementId = ocrAccessibilityMatches[index]?.let {
                accessibilityIdentity(it.elementId, it.windowId)
            }
            val alreadyRepresented = matchedElementId == null && regions.any {
                it.accessibilityElementId == null &&
                    overlapCoverage(it.bounds, item.bounds) >= MIN_OCR_OVERLAP
            }
            if (!alreadyRepresented) {
                regions.add(
                    ScreenPerceptionRegion(
                        bounds = item.bounds,
                        role = ScreenVisualRole.TEXT,
                        caption = item.line.text.take(512),
                        confidence = (item.line.confidence / 100f).coerceIn(0f, 1f),
                        evidence = setOf(ScreenPerceptionSource.OCR)
                    )
                )
            }
        }

        return regions.take(MAX_REGIONS)
    }

    private fun uniqueAccessibilityMatch(
        bounds: NormalizedScreenRect,
        candidates: List<AccessibilityEvidence>
    ): AccessibilityEvidence? {
        val ranked = candidates.asSequence()
            .map { it to overlapCoverage(bounds, it.bounds) }
            .filter { it.second >= MIN_ACCESSIBILITY_OVERLAP }
            .sortedByDescending { it.second }
            .toList()
        val best = ranked.firstOrNull() ?: return null

        val sameWindowAlternative = ranked.drop(1).firstOrNull {
            it.first.element.windowId == best.first.element.windowId
        }
        if (sameWindowAlternative != null &&
            best.second - sameWindowAlternative.second < SAME_WINDOW_GEOMETRY_AMBIGUITY_MARGIN &&
            similarArea(best.first.element.bounds.area, sameWindowAlternative.first.element.bounds.area)
        ) return null

        val otherWindowAlternative = ranked.firstOrNull {
            it.first.element.windowId != best.first.element.windowId
        }
        if (otherWindowAlternative != null &&
            best.second - otherWindowAlternative.second < CROSS_WINDOW_GEOMETRY_AMBIGUITY_MARGIN
        ) return null

        return best.first
    }

    private fun similarArea(first: Long, second: Long): Boolean {
        if (first <= 0L || second <= 0L) return false
        return minOf(first, second).toDouble() / maxOf(first, second).toDouble() >= 0.85
    }

    private fun accessibilityIdentity(element: ScreenElementSnapshot): String =
        accessibilityIdentity(element.id, element.windowId)

    private fun accessibilityIdentity(elementId: String, windowId: Int): String =
        if (windowId >= 0) "$windowId/$elementId" else elementId

    private fun OcrAccessibilityEvidenceMatcher.Match?.matches(
        element: ScreenElementSnapshot
    ): Boolean = this != null &&
        elementId == element.id && windowId == element.windowId

    private fun overlapCoverage(
        first: NormalizedScreenRect,
        second: NormalizedScreenRect
    ): Float {
        if (!first.isValid || !second.isValid) return 0f
        val intersectionWidth =
            (minOf(first.right, second.right) - maxOf(first.left, second.left)).coerceAtLeast(0f)
        val intersectionHeight =
            (minOf(first.bottom, second.bottom) - maxOf(first.top, second.top)).coerceAtLeast(0f)
        val intersection = intersectionWidth * intersectionHeight
        val smallerArea = minOf(first.area, second.area)
        return if (smallerArea > 0f) (intersection / smallerArea).coerceIn(0f, 1f) else 0f
    }

    private fun bestLabel(element: ScreenElementSnapshot): String =
        listOf(element.label, element.hint, element.stateDescription)
            .firstOrNull { it.isNotBlank() }.orEmpty()

    private fun roleFrom(value: String): ScreenVisualRole {
        val role = value.lowercase()
        return when {
            "edittext" in role || "textfield" in role || "حقل" in role -> ScreenVisualRole.INPUT
            "button" in role || "زر" in role -> ScreenVisualRole.BUTTON
            "checkbox" in role || "مربع اختيار" in role -> ScreenVisualRole.CHECKBOX
            "switch" in role || "مفتاح" in role -> ScreenVisualRole.SWITCH
            "radio" in role -> ScreenVisualRole.RADIO
            "tab" in role || "علامة تبويب" in role -> ScreenVisualRole.TAB
            "toolbar" in role || "شريط الأدوات" in role -> ScreenVisualRole.TOOLBAR
            "navigation" in role || "تنقل" in role -> ScreenVisualRole.NAVIGATION
            "scroll" in role || "تمرير" in role -> ScreenVisualRole.SCROLL_REGION
            "image" in role || "صورة" in role -> ScreenVisualRole.IMAGE
            "dialog" in role || "حوار" in role -> ScreenVisualRole.DIALOG
            "menu" in role || "قائمة" in role -> ScreenVisualRole.MENU
            "text" in role || "نص" in role -> ScreenVisualRole.TEXT
            else -> ScreenVisualRole.UNKNOWN
        }
    }

    private data class AccessibilityEvidence(
        val element: ScreenElementSnapshot,
        val bounds: NormalizedScreenRect
    )

    private data class OcrEvidence(
        val line: OcrLine,
        val bounds: NormalizedScreenRect
    )
}
