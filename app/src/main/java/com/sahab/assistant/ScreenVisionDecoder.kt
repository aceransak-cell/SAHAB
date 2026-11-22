package com.sahab.assistant

/** One decoded detection in model-input pixel coordinates. */
internal data class ScreenRawDetection(
    val bounds: ScreenElementBounds,
    val confidence: Float,
    val classIndex: Int,
    val classLogits: List<Float> = emptyList()
)

/**
 * Converts model detections back to screenshot coordinates, applies confidence
 * filtering and class-aware non-maximum suppression, and preserves model labels.
 */
internal object ScreenVisionDecoder {
    fun decode(
        detections: List<ScreenRawDetection>,
        transform: ScreenLetterboxTransform,
        classLabels: List<String>,
        confidenceThreshold: Float = 0.18f,
        nmsIouThreshold: Float = 0.45f,
        maxDetections: Int = 250,
        temperature: Float = 1f,
        calibrated: Boolean = false
    ): List<ScreenVisualCandidate> {
        if (!transform.isValid || classLabels.isEmpty() ||
            !confidenceThreshold.isFinite() || confidenceThreshold !in 0f..1f ||
            !nmsIouThreshold.isFinite() || nmsIouThreshold !in 0f..1f ||
            !temperature.isFinite() || temperature <= 0f ||
            maxDetections <= 0
        ) return emptyList()

        val mapped = detections.mapNotNull { detection ->
            if (!detection.confidence.isFinite() ||
                detection.confidence < confidenceThreshold ||
                detection.confidence > 1f ||
                detection.classIndex !in classLabels.indices
            ) return@mapNotNull null

            val sourceBounds = transform.modelRectToSource(detection.bounds)
                ?: return@mapNotNull null
            val label = classLabels[detection.classIndex].trim()
                .ifBlank { return@mapNotNull null }
            val hasCanonicalClassMap = classLabels.size == 300 &&
                classLabels.all { ScreenVisualClassCatalog.findById(it) != null }
            val interpretation = if (
                detection.classLogits.size == classLabels.size && hasCanonicalClassMap
            ) {
                val posterior = ScreenVisionInterpreter.interpret(
                    logits = classLabels.mapIndexed { index, classId ->
                        ScreenClassLogit(classId, detection.classLogits[index])
                    },
                    evidence = ScreenInterpretationEvidence(),
                    temperature = temperature,
                    calibrated = calibrated
                )
                if (posterior.confidenceBand == ScreenInterpretationDecision.INVALID_INPUT ||
                    posterior.hypotheses.firstOrNull()?.classId != label
                ) return@mapNotNull null
                posterior
            } else {
                null
            }
            val normalized = NormalizedScreenRect(
                sourceBounds.left.toFloat() / transform.sourceWidth,
                sourceBounds.top.toFloat() / transform.sourceHeight,
                sourceBounds.right.toFloat() / transform.sourceWidth,
                sourceBounds.bottom.toFloat() / transform.sourceHeight
            ).clamp() ?: return@mapNotNull null

            DecodedDetection(
                bounds = normalized,
                confidence = detection.confidence,
                classLabel = label,
                role = roleFromLabel(label),
                interpretation = interpretation
            )
        }.sortedByDescending { it.confidence }

        val accepted = ArrayList<DecodedDetection>()
        for (candidate in mapped) {
            val overlapsSameClass = accepted.any { previous ->
                previous.classLabel.equals(candidate.classLabel, ignoreCase = true) &&
                    previous.bounds.intersectionOverUnion(candidate.bounds) > nmsIouThreshold
            }
            if (!overlapsSameClass) {
                accepted.add(candidate)
                if (accepted.size >= maxDetections) break
            }
        }

        return accepted.mapIndexed { index, detection ->
            ScreenVisualCandidate(
                id = "screen-vision-$index",
                bounds = detection.bounds,
                role = detection.role,
                confidence = detection.confidence,
                source = ScreenPerceptionSource.VISUAL_MODEL,
                modelLabel = detection.classLabel,
                interpretation = detection.interpretation
            )
        }
    }

    private fun roleFromLabel(label: String): ScreenVisualRole {
        val normalized = label.lowercase().replace('_', ' ').replace('-', ' ')
        return when {
            "button" in normalized || "utility" in normalized -> ScreenVisualRole.BUTTON
            "icon" in normalized || "app" == normalized -> ScreenVisualRole.ICON
            "text input" in normalized || "search field" in normalized ||
                "search bar" in normalized || "input" in normalized -> ScreenVisualRole.INPUT
            "checkbox" in normalized -> ScreenVisualRole.CHECKBOX
            "switch" in normalized || "toggle" in normalized -> ScreenVisualRole.SWITCH
            "radio" in normalized -> ScreenVisualRole.RADIO
            "tab" in normalized -> ScreenVisualRole.TAB
            "toolbar" in normalized -> ScreenVisualRole.TOOLBAR
            "navigation" in normalized -> ScreenVisualRole.NAVIGATION
            "scroll" in normalized -> ScreenVisualRole.SCROLL_REGION
            "list item" in normalized -> ScreenVisualRole.LIST_ITEM
            "list" in normalized -> ScreenVisualRole.LIST_ITEM
            "card" in normalized -> ScreenVisualRole.CARD
            "dialog" in normalized || "alert" in normalized -> ScreenVisualRole.DIALOG
            "menu" in normalized -> ScreenVisualRole.MENU
            "image" in normalized || "avatar" in normalized || "logo" in normalized ->
                ScreenVisualRole.IMAGE
            "text" in normalized || "heading" in normalized || "link" in normalized ->
                ScreenVisualRole.TEXT
            else -> ScreenVisualRole.UNKNOWN
        }
    }

    private data class DecodedDetection(
        val bounds: NormalizedScreenRect,
        val confidence: Float,
        val classLabel: String,
        val role: ScreenVisualRole,
        val interpretation: ScreenVisualInterpretation?
    )
}
