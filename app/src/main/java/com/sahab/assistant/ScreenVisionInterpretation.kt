package com.sahab.assistant

import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max

/**
 * Evidence used to interpret one visual region.
 *
 * Detector scores are not silently treated as calibrated probabilities.
 * The class logits must come from the detector's classification head; modality
 * evidence is retained separately so the explanation remains auditable.
 */
internal data class ScreenClassLogit(
    val classId: String,
    val logit: Float
)

internal data class ScreenInterpretationEvidence(
    val accessibilityRole: String? = null,
    val accessibilityLabel: String? = null,
    val ocrText: String? = null,
    val visualDescription: String? = null,
    val geometryPrior: String? = null,
    val sameWindow: Boolean = false,
    val screenUnchanged: Boolean = false
)

internal data class ScreenClassHypothesis(
    val classId: String,
    val probability: Float
)

internal enum class ScreenInterpretationDecision {
    STRONG_MATCH,
    AMBIGUOUS,
    LOW_EVIDENCE,
    INVALID_INPUT
}

/**
 * A transparent, bounded interpretation of a detector's class distribution.
 *
 * Temperature is learned on a held-out calibration split. The default of 1.0
 * means uncalibrated model logits; callers must not label them calibrated.
 */
internal data class ScreenVisualInterpretation(
    val hypotheses: List<ScreenClassHypothesis>,
    val normalizedEntropy: Float,
    val topTwoMargin: Float,
    val confidenceBand: ScreenInterpretationDecision,
    val supportingEvidence: List<String>,
    val contradictingEvidence: List<String>,
    val calibrated: Boolean
)

internal object ScreenVisionInterpreter {
    private const val EPSILON = 1e-7f

    fun interpret(
        logits: List<ScreenClassLogit>,
        evidence: ScreenInterpretationEvidence,
        temperature: Float = 1f,
        calibrated: Boolean = false,
        maxHypotheses: Int = 5,
        strongProbability: Float = 0.82f,
        strongMargin: Float = 0.25f
    ): ScreenVisualInterpretation {
        if (logits.isEmpty() ||
            logits.any { it.classId.isBlank() || !it.logit.isFinite() } ||
            logits.map { it.classId }.toSet().size != logits.size ||
            !temperature.isFinite() || temperature <= 0f ||
            maxHypotheses <= 0 ||
            !strongProbability.isFinite() || strongProbability !in 0f..1f ||
            !strongMargin.isFinite() || strongMargin !in 0f..1f
        ) return invalid()

        val scaled = logits.map { it.logit / temperature }
        val maxLogit = scaled.maxOrNull() ?: return invalid()
        val exponentials = scaled.map { exp((it - maxLogit).coerceAtLeast(-80f)) }
        val sum = exponentials.sum()
        if (!sum.isFinite() || sum <= 0f) return invalid()

        val ranked = logits.indices.map { index ->
            ScreenClassHypothesis(logits[index].classId, exponentials[index] / sum)
        }.sortedByDescending { it.probability }

        val entropy = -ranked.sumOf { hypothesis ->
            val probability = hypothesis.probability.coerceAtLeast(EPSILON)
            (probability * ln(probability)).toDouble()
        }.toFloat()
        val normalizedEntropy = if (ranked.size <= 1) 0f
            else (entropy / ln(ranked.size.toFloat())).coerceIn(0f, 1f)
        val top = ranked.first()
        val second = ranked.getOrNull(1)?.probability ?: 0f
        val margin = (top.probability - second).coerceIn(0f, 1f)

        val supporting = mutableListOf<String>()
        val contradicting = mutableListOf<String>()
        val label = evidence.accessibilityLabel?.takeIf { it.isNotBlank() }
        val role = evidence.accessibilityRole?.takeIf { it.isNotBlank() }
        val ocr = evidence.ocrText?.takeIf { it.isNotBlank() }
        val visual = evidence.visualDescription?.takeIf { it.isNotBlank() }
        val geometry = evidence.geometryPrior?.takeIf { it.isNotBlank() }

        if (label != null) {
            supporting += "Accessibility label present: $label"
            recordExactSemanticEvidence("Accessibility label", label, top.classId, supporting, contradicting)
        }
        if (role != null) supporting += "Accessibility role present: $role"
        if (ocr != null) {
            supporting += "OCR text present: $ocr"
            recordExactSemanticEvidence("OCR text", ocr, top.classId, supporting, contradicting)
        }
        if (visual != null) {
            supporting += "Visual description present: $visual"
            recordExactSemanticEvidence("Visual description", visual, top.classId, supporting, contradicting)
        }
        if (geometry != null) supporting += "Geometry context present: $geometry"
        if (evidence.sameWindow) supporting += "Target belongs to the active window"
        else contradicting += "Target window has not been verified as active"
        if (evidence.screenUnchanged) supporting += "Screen fingerprint is unchanged"
        else contradicting += "Screen fingerprint is not confirmed unchanged"

        val decision = when {
            top.probability >= strongProbability &&
                margin >= strongMargin &&
                normalizedEntropy <= 0.55f &&
                evidence.sameWindow &&
                evidence.screenUnchanged -> ScreenInterpretationDecision.STRONG_MATCH
            top.probability >= 0.45f -> ScreenInterpretationDecision.AMBIGUOUS
            else -> ScreenInterpretationDecision.LOW_EVIDENCE
        }

        return ScreenVisualInterpretation(
            hypotheses = ranked.take(maxHypotheses),
            normalizedEntropy = normalizedEntropy,
            topTwoMargin = margin,
            confidenceBand = decision,
            supportingEvidence = supporting,
            contradictingEvidence = contradicting,
            calibrated = calibrated
        )
    }

    private fun recordExactSemanticEvidence(
        source: String,
        value: String,
        predictedClassId: String,
        supporting: MutableList<String>,
        contradicting: MutableList<String>
    ) {
        val exactMatches = ScreenVisualClassCatalog.findExactAlias(value)
        if (exactMatches.any { it.id == predictedClassId }) {
            supporting += "$source exactly matches catalog class $predictedClassId"
        } else if (exactMatches.isNotEmpty()) {
            contradicting += "$source exactly matches a different class: ${exactMatches.joinToString { it.id }}"
        }
    }

    private fun invalid() = ScreenVisualInterpretation(
        hypotheses = emptyList(),
        normalizedEntropy = 1f,
        topTwoMargin = 0f,
        confidenceBand = ScreenInterpretationDecision.INVALID_INPUT,
        supportingEvidence = emptyList(),
        contradictingEvidence = listOf("Invalid or incomplete model evidence"),
        calibrated = false
    )
}
