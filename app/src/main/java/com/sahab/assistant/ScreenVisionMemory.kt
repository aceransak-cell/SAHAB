package com.sahab.assistant

/**
 * Short-lived semantic aliases grounded to one live Accessibility snapshot.
 * This is deliberately process-memory only: model guesses are not persisted
 * as permanent app knowledge without later verified user feedback.
 */
internal data class ScreenVisionControl(
    val purpose: String,
    val bounds: NormalizedScreenRect,
    val confidence: Float,
    val evidence: String = ""
)

internal object ScreenVisionMemory {
    data class LearnedTarget(
        val packageName: String,
        val screenSignature: String,
        val elementId: String,
        val windowId: Int,
        val className: String,
        val resourceId: String,
        val bounds: ScreenElementBounds,
        val aliases: Set<String>,
        val confidence: Float,
        val expiresAtMillis: Long
    )

    private data class ScreenKey(val packageName: String, val signature: String)
    private const val MIN_MODEL_CONFIDENCE = 0.88f
    private const val MIN_GEOMETRY_OVERLAP = 0.62f
    private const val MAX_AGE_MILLIS = 120_000L
    private const val MAX_TARGETS_PER_SCREEN = 40
    private val lock = Any()
    private val screens = LinkedHashMap<ScreenKey, List<LearnedTarget>>()

    fun remember(
        snapshot: ScreenSemanticSnapshot,
        screenSignature: String,
        controls: List<ScreenVisionControl>,
        imageWidth: Int,
        imageHeight: Int,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        val packageName = snapshot.packageName
        if (packageName.isBlank() || screenSignature.isBlank()) return

        val geometry = ScreenImageGeometry(
            imageWidth = imageWidth,
            imageHeight = imageHeight,
            displayWidth = snapshot.screenWidth,
            displayHeight = snapshot.screenHeight
        )
        if (!geometry.isValid) return
        val learned = controls.asSequence()
            .filter { it.confidence.isFinite() && it.confidence >= MIN_MODEL_CONFIDENCE }
            .filter { it.bounds.isValid && it.purpose.isNotBlank() }
            .mapNotNull { control ->
                val match = matchUniqueLiveCandidate(snapshot, control, geometry) ?: return@mapNotNull null
                val aliases = linkedSetOf(
                    normalize(control.purpose),
                    normalize("زر ${control.purpose}"),
                    normalize("أيقونة ${control.purpose}"),
                    normalize("زر ${control.purpose} في الشاشة")
                ).filter { it.isNotBlank() }.toSet()
                if (aliases.isEmpty()) return@mapNotNull null
                LearnedTarget(
                    packageName = packageName,
                    screenSignature = screenSignature,
                    elementId = match.id,
                    windowId = match.windowId,
                    className = match.className,
                    resourceId = match.resourceId,
                    bounds = match.bounds,
                    aliases = aliases,
                    confidence = control.confidence,
                    expiresAtMillis = nowMillis + MAX_AGE_MILLIS
                )
            }
            .distinctBy { it.elementId }
            .take(MAX_TARGETS_PER_SCREEN)
            .toList()

        synchronized(lock) {
            screens.entries.removeAll { it.value.none { target -> target.expiresAtMillis > nowMillis } }
            screens[ScreenKey(packageName, screenSignature)] = learned
            while (screens.size > 12) {
                val oldest = screens.entries.firstOrNull()?.key ?: break
                screens.remove(oldest)
            }
        }
    }

    fun resolve(
        packageName: String,
        screenSignature: String,
        spokenTarget: String,
        nowMillis: Long = System.currentTimeMillis()
    ): LearnedTarget? {
        val alias = normalize(spokenTarget)
        if (packageName.isBlank() || screenSignature.isBlank() || alias.isBlank()) return null
        return synchronized(lock) {
            val key = ScreenKey(packageName, screenSignature)
            val targets = screens[key].orEmpty().filter { it.expiresAtMillis > nowMillis }
            if (targets.isEmpty()) {
                screens.remove(key)
                return@synchronized null
            }
            val matches = targets.filter { alias in it.aliases }
            matches.singleOrNull()
        }
    }

    fun clear() = synchronized(lock) { screens.clear() }

    private fun matchUniqueLiveCandidate(
        snapshot: ScreenSemanticSnapshot,
        control: ScreenVisionControl,
        geometry: ScreenImageGeometry
    ): ScreenElementSnapshot? {
        val modelBounds = geometry.toDisplay(control.bounds) ?: return null
        val candidates = snapshot.elements.asSequence()
            .filter {
                it.visible && it.enabled && !it.password &&
                    it.clickable && it.bounds.isValid
            }
            .mapNotNull { element ->
                val bounds = element.bounds
                val intersectionWidth = (minOf(modelBounds.right, bounds.right) -
                    maxOf(modelBounds.left, bounds.left)).coerceAtLeast(0)
                val intersectionHeight = (minOf(modelBounds.bottom, bounds.bottom) -
                    maxOf(modelBounds.top, bounds.top)).coerceAtLeast(0)
                val intersection = intersectionWidth.toFloat() * intersectionHeight.toFloat()
                val smallerArea = minOf(modelBounds.area, bounds.area).toFloat()
                val coverage = if (smallerArea > 0f) {
                    (intersection / smallerArea).coerceIn(0f, 1f)
                } else 0f
                element to coverage
            }
            .filter { it.second >= MIN_GEOMETRY_OVERLAP }
            .sortedByDescending { it.second }
            .take(2)
            .toList()

        val best = candidates.firstOrNull() ?: return null
        val second = candidates.getOrNull(1)
        if (second != null && best.second - second.second < 0.12f) return null
        return best.first
    }

    private fun overlapCoverage(
        first: NormalizedScreenRect,
        second: NormalizedScreenRect
    ): Float {
        if (!first.isValid || !second.isValid) return 0f
        val left = maxOf(first.left, second.left)
        val top = maxOf(first.top, second.top)
        val right = minOf(first.right, second.right)
        val bottom = minOf(first.bottom, second.bottom)
        val intersection = (right - left).coerceAtLeast(0f) *
            (bottom - top).coerceAtLeast(0f)
        val smallerArea = minOf(first.area, second.area)
        return if (smallerArea > 0f) (intersection / smallerArea).coerceIn(0f, 1f) else 0f
    }

    private fun normalize(value: String): String =
        AccessibilityTargetResolver.normalizeLabel(value)
}
