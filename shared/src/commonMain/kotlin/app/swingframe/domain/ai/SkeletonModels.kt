package app.swingframe.domain.ai

import kotlinx.serialization.Serializable

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.PI
import kotlin.math.hypot

/** Degrees conversion — kotlin.math has no toDegrees() in common code. */
private fun Double.toDegrees(): Double = this * 180.0 / PI

@Serializable
data class PoseJoint(
    val x: Float,
    val y: Float,
    val confidence: Float
)

/**
 * A single detected skeleton. All coordinates are normalized (0.0 - 1.0)
 * against the source video frame.
 *
 * Angle helpers accept `videoAspect` (width / height of the video) so that
 * x-coordinates can be scaled into isotropic space — without it, angles
 * computed from normalized coordinates are distorted by the aspect ratio.
 */
@Serializable
data class SwingSkeleton(
    val leftShoulder: PoseJoint?,
    val rightShoulder: PoseJoint?,
    val leftElbow: PoseJoint?,
    val rightElbow: PoseJoint?,
    val leftWrist: PoseJoint?,
    val rightWrist: PoseJoint?,
    val leftHip: PoseJoint?,
    val rightHip: PoseJoint?,
    val leftKnee: PoseJoint?,
    val rightKnee: PoseJoint?,
    val leftAnkle: PoseJoint?,
    val rightAnkle: PoseJoint?,
    val nose: PoseJoint? = null
) {
    // ---- Convenience lookups ----

    /** Lead wrist for a right-handed golfer (left side of the body). Falls back to the trail wrist. */
    fun leadWrist(): PoseJoint? = leftWrist ?: rightWrist

    /** Trail wrist (right side for a right-handed golfer). */
    fun trailWrist(): PoseJoint? = rightWrist ?: leftWrist

    fun headJoint(): PoseJoint? = nose

    // ---- Midpoints & measurements (aspect corrected) ----

    private fun midOf(a: PoseJoint?, b: PoseJoint?, aspect: Float): Pair<Float, Float>? {
        if (a == null || b == null) return null
        return Pair((a.x + b.x) / 2f * aspect, (a.y + b.y) / 2f)
    }

    fun midShoulder(aspect: Float = 1f): Pair<Float, Float>? = midOf(leftShoulder, rightShoulder, aspect)

    fun midHip(aspect: Float = 1f): Pair<Float, Float>? = midOf(leftHip, rightHip, aspect)

    fun midShoulderX(aspect: Float = 1f): Float? = midShoulder(aspect)?.first

    fun midHipX(aspect: Float = 1f): Float? = midHip(aspect)?.first

    /** Horizontal distance between shoulders, in isotropic units. */
    fun shoulderWidth(aspect: Float = 1f): Float? {
        val l = leftShoulder ?: return null
        val r = rightShoulder ?: return null
        return kotlin.math.abs((l.x - r.x) * aspect)
    }

    /** Horizontal distance between hips, in isotropic units. */
    fun hipWidth(aspect: Float = 1f): Float? {
        val l = leftHip ?: return null
        val r = rightHip ?: return null
        return kotlin.math.abs((l.x - r.x) * aspect)
    }

    // ---- Angles ----

    /**
     * Inclination of the torso line (mid-shoulder -> mid-hip) measured from
     * horizontal, in degrees. 90 = perfectly upright, ~30-50 at address.
     */
    fun spineAngleDeg(aspect: Float = 1f): Float? {
        val ms = midShoulder(aspect) ?: return null
        val mh = midHip(aspect) ?: return null
        val dx = abs(mh.first - ms.first)
        val dy = abs(mh.second - ms.second)
        return atan2(dy.toDouble(), dx.toDouble()).toDegrees().toFloat()
    }

    /** Interior angle at [vertex] formed by [a]-[vertex]-[b], in degrees. */
    fun angleAt(a: PoseJoint?, vertex: PoseJoint?, b: PoseJoint?, aspect: Float = 1f): Float? {
        if (a == null || vertex == null || b == null) return null
        val ax = (a.x - vertex.x) * aspect
        val ay = a.y - vertex.y
        val bx = (b.x - vertex.x) * aspect
        val by = b.y - vertex.y
        val mag = hypot(ax, ay) * hypot(bx, by)
        if (mag <= 1e-6f) return null
        val cos = ((ax * bx + ay * by) / mag).coerceIn(-1f, 1f)
        return acos(cos.toDouble()).toDegrees().toFloat()
    }

    fun leadElbowAngleDeg(aspect: Float = 1f): Float? =
        angleAt(leftShoulder, leftElbow, leftWrist, aspect)

    fun trailElbowAngleDeg(aspect: Float = 1f): Float? =
        angleAt(rightShoulder, rightElbow, rightWrist, aspect)
}
