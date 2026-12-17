package app.swingframe.domain.ai

import kotlinx.serialization.Serializable

/** The key checkpoints of a golf swing detected along the video timeline. */
@Serializable
enum class SwingPhaseType(val label: String) {
    ADDRESS("ADDRESS"),
    TAKEAWAY("TAKEAWAY"),
    TOP("TOP"),
    IMPACT("IMPACT"),
    FINISH("FINISH")
}

/** When a phase occurred, in milliseconds from the start of the clip. */
@Serializable
data class PhaseTiming(
    val phase: SwingPhaseType,
    val atMs: Long
)

/** Flaw severity, drives the color coding in the report UI. */
@Serializable
enum class FlawSeverity { INFO, WARNING, CRITICAL }

@Serializable
data class SwingFlaw(
    val name: String,
    val description: String,
    val severity: FlawSeverity
)

/** The four pillars the swing score is built from. */
@Serializable
enum class ScoreCategory { POSTURE, STABILITY, ROTATION, TEMPO }

@Serializable
data class CategoryScore(
    val category: ScoreCategory,
    val score: Int,
    val label: String,
    val detail: String
)

/**
 * All numeric metrics extracted from the pose timeline.
 * Everything is nullable — a metric is only present when enough
 * landmarks were detected to compute it reliably.
 *
 * Angle unit: degrees. Time unit: milliseconds.
 * Sway/head values are expressed in shoulder-widths (scale invariant).
 */
@Serializable
data class SwingMetrics(
    val spineAddressDeg: Float? = null,
    val spineImpactDeg: Float? = null,
    val spineChangeDeg: Float? = null,
    val shoulderTurnDeg: Float? = null,
    val hipTurnDeg: Float? = null,
    val xFactorDeg: Float? = null,
    val swayShoulderWidths: Float? = null,
    val headShiftShoulderWidths: Float? = null,
    val headDropShoulderWidths: Float? = null,
    val leadElbowTopDeg: Float? = null,
    val handPathAngleDeg: Float? = null,
    val tempoRatio: Float? = null,
    val backswingMs: Long? = null,
    val downswingMs: Long? = null
)

/**
 * The complete output of the analysis engine for one swing.
 *
 * @param score overall 0-100 score (average of available categories)
 * @param isValid false when not enough pose data was found to analyze
 */
@Serializable
data class SwingReport(
    val score: Int,
    val isValid: Boolean,
    val phaseTimings: List<PhaseTiming>,
    val metrics: SwingMetrics,
    val categoryScores: List<CategoryScore>,
    val flaws: List<SwingFlaw>
) {
    fun timingOf(phase: SwingPhaseType): PhaseTiming? =
        phaseTimings.firstOrNull { it.phase == phase }
}
