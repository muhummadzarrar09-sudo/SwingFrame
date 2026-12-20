package app.swingframe.domain.ai

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.PI

/** Degrees conversion — kotlin.math has no toDegrees() in common code. */
private fun Double.toDegrees(): Double = this * 180.0 / PI

/**
 * Biomechanical analysis engine.
 *
 * Takes the cached pose timeline and produces:
 *  - 5 swing phases (address, takeaway, top, impact, finish)
 *  - A full metrics set (posture, rotation, stability, tempo numbers)
 *  - 4 category sub-scores rolled up into one 0-100 swing score
 *  - Actionable flaw diagnostics with the measured values embedded
 *
 * All angles are computed in aspect-corrected space (x scaled by video
 * width/height) so they are not distorted by the frame's aspect ratio.
 */
class SwingAnalyzer {

    fun analyzeSwing(timeline: Map<Long, SwingSkeleton>, videoAspect: Float = 1f): SwingReport {
        val sorted = timeline.entries.sortedBy { it.key }
        val signal = buildSignal(sorted) ?: return incompleteReport()
        val phases = detectPhases(signal) ?: return incompleteReport()

        val aspect = if (videoAspect > 0f) videoAspect else 1f
        val addressSk = sorted[phases.address].value
        val topSk = sorted[phases.top].value
        val impactSk = sorted[phases.impact].value

        // ---------- Phase timings ----------
        val phaseTimings = listOf(
            PhaseTiming(SwingPhaseType.ADDRESS, signal.times[phases.address]),
            PhaseTiming(SwingPhaseType.TAKEAWAY, signal.times[phases.takeaway]),
            PhaseTiming(SwingPhaseType.TOP, signal.times[phases.top]),
            PhaseTiming(SwingPhaseType.IMPACT, signal.times[phases.impact]),
            PhaseTiming(SwingPhaseType.FINISH, signal.times[phases.finish])
        )

        // ---------- Tempo ----------
        val backswingMs = (signal.times[phases.top] - signal.times[phases.address]).coerceAtLeast(0L)
        val downswingMs = (signal.times[phases.impact] - signal.times[phases.top]).coerceAtLeast(0L)
        val tempo = if (downswingMs > 0) backswingMs.toFloat() / downswingMs.toFloat() else null

        // ---------- Posture ----------
        val spineAddress = addressSk.spineAngleDeg(aspect)
        val spineImpact = impactSk.spineAngleDeg(aspect)
        val spineChange =
            if (spineAddress != null && spineImpact != null) spineImpact - spineAddress else null

        // ---------- Rotation (foreshortening estimate) ----------
        val shoulderTurn = turnEstimate(addressSk.shoulderWidth(aspect), topSk.shoulderWidth(aspect))
        val hipTurn = turnEstimate(addressSk.hipWidth(aspect), topSk.hipWidth(aspect))
        val xFactor =
            if (shoulderTurn != null && hipTurn != null) shoulderTurn - hipTurn else null

        // ---------- Stability (normalized by shoulder width) ----------
        val addrWidth = addressSk.shoulderWidth(aspect)
        val sway = if (addrWidth != null && addrWidth > 1e-5f) {
            val a = addressSk.midShoulderX(aspect)
            val b = topSk.midShoulderX(aspect)
            if (a != null && b != null) abs(b - a) / addrWidth else null
        } else null

        val headAddr = addressSk.headJoint()
        val headTop = topSk.headJoint()
        val headImpact = impactSk.headJoint()
        val headShift =
            if (addrWidth != null && addrWidth > 1e-5f && headAddr != null && headTop != null) {
                abs((headTop.x - headAddr.x) * aspect) / addrWidth
            } else null
        val headDrop =
            if (addrWidth != null && addrWidth > 1e-5f && headAddr != null && headImpact != null) {
                (headImpact.y - headAddr.y) / addrWidth
            } else null

        // ---------- Arms / path ----------
        val leadElbowTop = topSk.leadElbowAngleDeg(aspect)
        val handPathAngle = handPathAngleDeg(addressSk, topSk, aspect)

        val metrics = SwingMetrics(
            spineAddressDeg = spineAddress,
            spineImpactDeg = spineImpact,
            spineChangeDeg = spineChange,
            shoulderTurnDeg = shoulderTurn,
            hipTurnDeg = hipTurn,
            xFactorDeg = xFactor,
            swayShoulderWidths = sway,
            headShiftShoulderWidths = headShift,
            headDropShoulderWidths = headDrop,
            leadElbowTopDeg = leadElbowTop,
            handPathAngleDeg = handPathAngle,
            tempoRatio = tempo,
            backswingMs = backswingMs,
            downswingMs = downswingMs
        )

        // ---------- Category scores ----------
        val categories = mutableListOf<CategoryScore>()

        if (spineChange != null) {
            val d = abs(spineChange)
            val s = when {
                d <= 5f -> 100
                d <= 12f -> 78
                else -> 55
            }
            categories += CategoryScore(
                ScoreCategory.POSTURE, s, "Posture",
                "Spine angle drift ${fmt(d)}° from address to impact"
            )
        }

        val swayPenalty = when {
            sway == null -> 0
            sway > 1.0f -> 25
            sway > 0.5f -> 12
            else -> 0
        }
        val headPenalty = when {
            headShift == null -> 0
            headShift > 1.0f -> 20
            headShift > 0.5f -> 10
            else -> 0
        }
        if (sway != null || headShift != null) {
            val s = (100 - swayPenalty - headPenalty).coerceIn(0, 100)
            val detail = buildList {
                sway?.let { add("Sway ${fmt(it)} sw") }
                headShift?.let { add("Head ${fmt(it)} sw") }
            }.joinToString(" · ")
            categories += CategoryScore(ScoreCategory.STABILITY, s, "Stability", detail)
        }

        if (shoulderTurn != null) {
            val s = when {
                shoulderTurn >= 85f -> 100
                shoulderTurn >= 70f -> 88
                shoulderTurn >= 55f -> 72
                else -> 55
            }
            categories += CategoryScore(
                ScoreCategory.ROTATION, s, "Rotation",
                "Estimated shoulder turn ${fmt(shoulderTurn)}°"
            )
        }

        if (tempo != null) {
            val s = when {
                tempo in 2.5f..3.5f -> 100
                tempo in 2.0f..4.0f -> 85
                tempo in 1.5f..4.5f -> 70
                else -> 50
            }
            categories += CategoryScore(
                ScoreCategory.TEMPO, s, "Tempo",
                "Backswing : downswing = ${fmt(tempo)} : 1  (tour ≈ 3 : 1)"
            )
        }

        // ---------- Flaw diagnostics ----------
        val flaws = mutableListOf<SwingFlaw>()

        if (spineChange != null) {
            val d = abs(spineChange)
            if (d > 12f) {
                flaws += SwingFlaw(
                    "Early Extension",
                    "Your spine angle changed by ${d.roundToInt()}° between address and impact. " +
                        "You are standing up through the ball — stay in your posture and keep " +
                        "the hips rotating instead of thrusting toward the ball.",
                    FlawSeverity.CRITICAL
                )
            } else if (d > 5f) {
                flaws += SwingFlaw(
                    "Posture Loss",
                    "Your spine angle changed by ${d.roundToInt()}° through impact. " +
                        "Try to maintain your original spine angle longer through the hitting zone.",
                    FlawSeverity.WARNING
                )
            }
        }

        if (sway != null) {
            if (sway > 1.0f) {
                flaws += SwingFlaw(
                    "Backswing Sway",
                    "Your upper body slid ${fmt(sway)} shoulder-widths off the ball during the " +
                        "backswing. Rotate around a steady spine instead of sliding laterally.",
                    FlawSeverity.CRITICAL
                )
            } else if (sway > 0.5f) {
                flaws += SwingFlaw(
                    "Backswing Sway",
                    "Your upper body shifted ${fmt(sway)} shoulder-widths off the ball. " +
                        "Feel like your head stays between two walls while you turn.",
                    FlawSeverity.WARNING
                )
            }
        }

        if (headShift != null && headShift > 0.75f) {
            flaws += SwingFlaw(
                "Head Movement",
                "Your head moved ${fmt(headShift)} shoulder-widths laterally during the swing. " +
                    "Quiet head movement gives you a more consistent low point.",
                FlawSeverity.WARNING
            )
        }

        if (tempo != null) {
            if (tempo < 2.0f) {
                flaws += SwingFlaw(
                    "Quick Transition",
                    "Your tempo is ${fmt(tempo)}:1 — pros average about 3:1. " +
                        "Your backswing is rushing relative to the downswing.",
                    FlawSeverity.INFO
                )
            } else if (tempo > 4.0f) {
                flaws += SwingFlaw(
                    "Slow Backswing",
                    "Your tempo is ${fmt(tempo)}:1 — pros average about 3:1. " +
                        "You may be decelerating or over-drawing the club into impact.",
                    FlawSeverity.INFO
                )
            }
        }

        if (shoulderTurn != null && shoulderTurn < 55f) {
            flaws += SwingFlaw(
                "Limited Shoulder Turn",
                "You only turned an estimated ${shoulderTurn.roundToInt()}° of shoulder rotation. " +
                    "Work on thoracic mobility and coiling the upper body against a stable lower body.",
                FlawSeverity.WARNING
            )
        }

        if (leadElbowTop != null && leadElbowTop > 95f) {
            flaws += SwingFlaw(
                "Collapsed Lead Arm",
                "Your lead elbow bent ${leadElbowTop.roundToInt()}° at the top of the swing. " +
                    "Keep some width in the lead arm to maintain a consistent swing radius.",
                FlawSeverity.INFO
            )
        }

        if (flaws.isEmpty()) {
            flaws += SwingFlaw(
                "Tour Level Biomechanics",
                "No flaws detected — posture, rotation, stability and tempo are all within " +
                    "tour-level ranges. Keep it up.",
                FlawSeverity.INFO
            )
        }

        val overall =
            if (categories.isEmpty()) 0
            else categories.map { it.score }.average().roundToInt().coerceIn(0, 100)

        return SwingReport(
            score = overall,
            isValid = true,
            phaseTimings = phaseTimings,
            metrics = metrics,
            categoryScores = categories,
            flaws = flaws
        )
    }

    /**
     * Coarse phase detection used by the pre-processor to find the part of
     * the video that actually contains the swing, so the fine (expensive)
     * pose pass only has to cover that window.
     */
    fun estimateSwingWindow(
        timeline: Map<Long, SwingSkeleton>,
        beforeMs: Long = 1500L,
        afterMs: Long = 2200L
    ): LongRange? {
        if (timeline.isEmpty()) return null
        val sorted = timeline.entries.sortedBy { it.key }
        val signal = buildSignal(sorted) ?: return null
        val phases = detectPhases(signal) ?: return null
        val start = (signal.times[phases.address] - beforeMs).coerceAtLeast(0L)
        val end = (signal.times[phases.impact] + afterMs)
            .coerceAtMost(signal.times.last())
        return if (end > start) start..end else null
    }

    fun incompleteReport(): SwingReport = SwingReport(
        score = 0,
        isValid = false,
        phaseTimings = emptyList(),
        metrics = SwingMetrics(),
        categoryScores = emptyList(),
        flaws = listOf(
            SwingFlaw(
                "Analysis Incomplete",
                "Not enough body landmarks were detected to analyze this swing. " +
                    "Make sure the full golfer is in frame with good contrast against the background.",
                FlawSeverity.INFO
            )
        )
    )

    // ------------------------------------------------------------------
    // Internals
    // ------------------------------------------------------------------

    private class Signal(
        val times: LongArray,
        val handY: FloatArray,
        val valid: BooleanArray,
        val size: Int
    )

    private class PhaseIndices(
        val address: Int,
        val takeaway: Int,
        val top: Int,
        val impact: Int,
        val finish: Int
    )

    /** Builds a smoothed "hand height" signal (y grows downwards) from the timeline. */
    private fun buildSignal(sorted: List<Map.Entry<Long, SwingSkeleton>>): Signal? {
        val n = sorted.size
        if (n < 5) return null

        val times = LongArray(n)
        val raw = FloatArray(n)
        val valid = BooleanArray(n)
        var validCount = 0

        for (i in 0 until n) {
            val sk = sorted[i].value
            times[i] = sorted[i].key
            val l = sk.leftWrist?.y
            val r = sk.rightWrist?.y
            val handY = when {
                l != null && r != null -> (l + r) / 2f
                l != null -> l
                r != null -> r
                else -> null
            }
            if (handY != null) {
                raw[i] = handY
                valid[i] = true
                validCount++
            }
        }
        if (validCount < 5) return null

        // Moving average over ±2 samples, only across frames that had a hand.
        val smoothed = FloatArray(n)
        val smoothedValid = BooleanArray(n)
        for (i in 0 until n) {
            var sum = 0f
            var count = 0
            val lo = max(0, i - 2)
            val hi = min(n - 1, i + 2)
            for (j in lo..hi) {
                if (valid[j]) {
                    sum += raw[j]
                    count++
                }
            }
            if (count > 0) {
                smoothed[i] = sum / count
                smoothedValid[i] = true
            }
        }
        if (smoothedValid.count { it } < 5) return null
        return Signal(times, smoothed, smoothedValid, n)
    }

    /**
     * Finds the phase indices on the smoothed hand-height signal:
     * address = lowest hands early, top = highest hands after address,
     * impact = hands lowest again after top, finish = hands high again.
     */
    private fun detectPhases(s: Signal): PhaseIndices? {
        val n = s.size

        // Address: lowest hands (max y) within the first third of the clip.
        val searchEnd = max(1, n / 3)
        var address = -1
        var best = Float.NEGATIVE_INFINITY
        for (i in 0 until searchEnd) {
            if (s.valid[i] && s.handY[i] > best) {
                best = s.handY[i]
                address = i
            }
        }
        if (address < 0) {
            for (i in 0 until n) {
                if (s.valid[i]) {
                    address = i
                    break
                }
            }
        }
        if (address < 0 || address >= n - 1) return null

        // Top: highest hands (min y) after address.
        var top = -1
        best = Float.POSITIVE_INFINITY
        for (i in address + 1 until n) {
            if (s.valid[i] && s.handY[i] < best) {
                best = s.handY[i]
                top = i
            }
        }
        if (top <= address) return null

        val handRange = s.handY[address] - s.handY[top]
        if (handRange < 0.01f) return null // no meaningful hand travel = no detectable swing

        // Impact: hands lowest again (max y) after the top.
        var impact = -1
        best = Float.NEGATIVE_INFINITY
        for (i in top + 1 until n) {
            if (s.valid[i] && s.handY[i] > best) {
                best = s.handY[i]
                impact = i
            }
        }
        if (impact <= top) return null

        // Finish: hands rise again after impact; fall back to the last frame.
        var finish = n - 1
        best = Float.POSITIVE_INFINITY
        for (i in impact + 1 until n) {
            if (s.valid[i] && s.handY[i] < best) {
                best = s.handY[i]
                finish = i
            }
        }

        // Takeaway: first frame where the hands have risen 15% of the travel range.
        val threshold = s.handY[address] - 0.15f * handRange
        var takeaway = (address + top) / 2
        for (i in address + 1 until top) {
            if (s.valid[i] && s.handY[i] <= threshold) {
                takeaway = i
                break
            }
        }

        return PhaseIndices(address, takeaway, top, impact, finish)
    }

    /**
     * Estimates rotation from shoulder (or hip) width foreshortening:
     * a body turning away from the camera appears narrower. turn ≈ acos(widthTop / widthAddress).
     */
    private fun turnEstimate(widthAddress: Float?, widthTop: Float?): Float? {
        if (widthAddress == null || widthTop == null || widthAddress <= 1e-5f) return null
        val ratio = widthTop / widthAddress
        return when {
            ratio >= 0.995f -> 0f
            ratio <= 0.05f -> 90f
            else -> acos(ratio.toDouble()).toDegrees().toFloat()
        }
    }

    /** Steepness of the hand path from address to the top, in degrees above horizontal. */
    private fun handPathAngleDeg(address: SwingSkeleton, top: SwingSkeleton, aspect: Float): Float? {
        val a = address.leadWrist() ?: return null
        val b = top.leadWrist() ?: return null
        val dx = abs((b.x - a.x) * aspect)
        val dy = abs(b.y - a.y)
        if (dx < 1e-5f && dy < 1e-5f) return null
        return kotlin.math.atan2(dy.toDouble(), dx.toDouble()).toDegrees().toFloat()
    }

    /** One-decimal formatting that works in common code (no java.util.Locale). */
    private fun fmt(v: Float): String {
        val scaled = (v * 10).toLong()
        val whole = scaled / 10
        val frac = kotlin.math.abs(scaled % 10)
        return "$whole.$frac"
    }
}
