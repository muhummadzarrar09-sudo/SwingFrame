package app.swingframe.presentation.ai

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import app.swingframe.domain.ai.PoseJoint
import app.swingframe.domain.ai.SwingSkeleton
import app.swingframe.ui.theme.AccentAmber
import app.swingframe.ui.theme.MoonstoneBlue
import app.swingframe.ui.theme.MustardGreen

/**
 * Draws the AI layer over the video: skeleton bones, spine line,
 * hand-path trails and the swing-plane line.
 *
 * All normalized (0..1) joint coordinates are mapped into the *actual*
 * rendered video rect (letterbox-aware), so the overlay stays glued to
 * the golfer even when the video aspect doesn't match the screen.
 */
@Composable
fun SkeletonOverlay(
    skeleton: SwingSkeleton?,
    modifier: Modifier = Modifier,
    videoAspect: Float = 0f,
    trails: List<List<PoseJoint>> = emptyList(),
    plane: Pair<PoseJoint, PoseJoint>? = null,
    showSpine: Boolean = true
) {
    if (skeleton == null && trails.isEmpty() && plane == null) return

    Canvas(modifier = modifier.fillMaxSize()) {
        // Where the video actually sits inside this canvas (FIT letterboxing).
        val rect: Rect = if (videoAspect > 0f) {
            val canvasAspect = size.width / size.height
            if (videoAspect > canvasAspect) {
                // Video is wider than the canvas → letterboxed top/bottom
                val h = size.width / videoAspect
                Rect(Offset(0f, (size.height - h) / 2f), Size(size.width, h))
            } else {
                // Video is taller than the canvas → pillarboxed left/right
                val w = size.height * videoAspect
                Rect(Offset((size.width - w) / 2f, 0f), Size(w, size.height))
            }
        } else {
            Rect(Offset.Zero, size)
        }

        fun PoseJoint.toOffset(): Offset =
            Offset(rect.left + x * rect.width, rect.top + y * rect.height)

        fun drawBone(joint1: PoseJoint?, joint2: PoseJoint?, color: Color = MoonstoneBlue, alpha: Float = 0.95f) {
            if (joint1 != null && joint2 != null) {
                drawLine(
                    color = color.copy(alpha = alpha),
                    start = joint1.toOffset(),
                    end = joint2.toOffset(),
                    strokeWidth = 6f,
                    cap = StrokeCap.Round
                )
            }
        }

        // ---- Hand-path trails (older segments fade out) ----
        trails.forEach { trail ->
            if (trail.size >= 2) {
                for (i in 0 until trail.size - 1) {
                    val fraction = i.toFloat() / (trail.size - 1)
                    drawLine(
                        color = MoonstoneBlue.copy(alpha = 0.10f + 0.55f * fraction),
                        start = trail[i].toOffset(),
                        end = trail[i + 1].toOffset(),
                        strokeWidth = 5f,
                        cap = StrokeCap.Round
                    )
                }
            }
        }

        // ---- Swing plane line (address hand -> top hand, extended) ----
        if (plane != null) {
            val a = plane.first.toOffset()
            val b = plane.second.toOffset()
            val dx = b.x - a.x
            val dy = b.y - a.y
            val extended = Offset(b.x + dx * 0.7f, b.y + dy * 0.7f)
            drawLine(
                color = AccentAmber.copy(alpha = 0.85f),
                start = a,
                end = extended,
                strokeWidth = 4f,
                cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 14f))
            )
        }

        // ---- Skeleton bones ----
        if (skeleton != null) {
            // Arms
            drawBone(skeleton.leftShoulder, skeleton.leftElbow)
            drawBone(skeleton.leftElbow, skeleton.leftWrist)
            drawBone(skeleton.rightShoulder, skeleton.rightElbow)
            drawBone(skeleton.rightElbow, skeleton.rightWrist)

            // Torso box
            drawBone(skeleton.leftShoulder, skeleton.rightShoulder)
            drawBone(skeleton.leftShoulder, skeleton.leftHip)
            drawBone(skeleton.rightShoulder, skeleton.rightHip)
            drawBone(skeleton.leftHip, skeleton.rightHip)

            // Legs
            drawBone(skeleton.leftHip, skeleton.leftKnee)
            drawBone(skeleton.leftKnee, skeleton.leftAnkle)
            drawBone(skeleton.rightHip, skeleton.rightKnee)
            drawBone(skeleton.rightKnee, skeleton.rightAnkle)

            // Spine analytics line (mid-shoulder -> mid-hip)
            if (showSpine) {
                val aspect = if (videoAspect > 0f) videoAspect else 1f
                val ms = skeleton.midShoulder(aspect)
                val mh = skeleton.midHip(aspect)
                if (ms != null && mh != null) {
                    drawLine(
                        color = MustardGreen,
                        start = Offset(rect.left + (ms.first / aspect) * rect.width, rect.top + ms.second * rect.height),
                        end = Offset(rect.left + (mh.first / aspect) * rect.width, rect.top + mh.second * rect.height),
                        strokeWidth = 10f,
                        cap = StrokeCap.Round
                    )
                }
            }

            // Joint points on top
            listOf(
                skeleton.leftShoulder, skeleton.rightShoulder,
                skeleton.leftElbow, skeleton.rightElbow,
                skeleton.leftWrist, skeleton.rightWrist,
                skeleton.leftHip, skeleton.rightHip,
                skeleton.leftKnee, skeleton.rightKnee,
                skeleton.leftAnkle, skeleton.rightAnkle,
                skeleton.nose
            ).forEach { joint ->
                if (joint != null) {
                    drawCircle(color = Color.White, radius = 7f, center = joint.toOffset())
                }
            }
        }
    }
}
