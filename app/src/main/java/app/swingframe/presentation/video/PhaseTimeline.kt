package app.swingframe.presentation.video

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.swingframe.domain.ai.PhaseTiming
import app.swingframe.domain.ai.SwingPhaseType
import app.swingframe.ui.theme.AccentAmber
import app.swingframe.ui.theme.LightGray
import app.swingframe.ui.theme.MustardGreen
import app.swingframe.ui.theme.SignalRed
import app.swingframe.ui.theme.SurfaceDark
import app.swingframe.ui.theme.MoonstoneBlue
import java.util.Locale

/**
 * Scrub slider with swing-phase tick marks and the active swing window
 * shaded underneath, plus a scrollable row of phase jump buttons.
 */
@Composable
fun PhaseTimeline(
    position: Long,
    duration: Long,
    phaseTimings: List<PhaseTiming>,
    trimStart: Long,
    trimEnd: Long,
    onSeek: (Long) -> Unit,
    onJump: (Long) -> Unit,
    onScrubFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (duration <= 0) return
    val fraction = (position.toFloat() / duration).coerceIn(0f, 1f)

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp)
        ) {
            Slider(
                value = fraction,
                onValueChange = { f -> onSeek((f * duration).toLong()) },
                onValueChangeFinished = { onScrubFinished() },
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.Center),
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.primary,
                    activeTrackColor = MaterialTheme.colorScheme.primary,
                    inactiveTrackColor = Color.White.copy(alpha = 0.18f)
                )
            )

            // Overlay: swing window shading + phase ticks (drawing only — touches fall through to the Slider)
            Canvas(modifier = Modifier.matchParentSize()) {
                val trackHeight = 6.dp.toPx()
                val trackTop = (size.height - trackHeight) / 2f

                // Dim everything outside the swing window
                if (trimEnd > trimStart) {
                    val startX = (trimStart.toFloat() / duration) * size.width
                    val endX = (trimEnd.toFloat() / duration) * size.width
                    drawRoundRect(
                        color = Color.Black.copy(alpha = 0.45f),
                        topLeft = Offset(0f, trackTop - 4.dp.toPx()),
                        size = Size(startX, trackHeight + 8.dp.toPx()),
                        cornerRadius = CornerRadius(4.dp.toPx())
                    )
                    drawRoundRect(
                        color = Color.Black.copy(alpha = 0.45f),
                        topLeft = Offset(endX, trackTop - 4.dp.toPx()),
                        size = Size((size.width - endX).coerceAtLeast(0f), trackHeight + 8.dp.toPx()),
                        cornerRadius = CornerRadius(4.dp.toPx())
                    )
                    // Window boundary markers
                    drawLine(
                        color = MustardGreen,
                        start = Offset(startX, trackTop - 7.dp.toPx()),
                        end = Offset(startX, trackTop + trackHeight + 7.dp.toPx()),
                        strokeWidth = 3.dp.toPx()
                    )
                    drawLine(
                        color = MustardGreen,
                        start = Offset(endX, trackTop - 7.dp.toPx()),
                        end = Offset(endX, trackTop + trackHeight + 7.dp.toPx()),
                        strokeWidth = 3.dp.toPx()
                    )
                }

                // Phase ticks
                phaseTimings.forEach { timing ->
                    val x = (timing.atMs.toFloat() / duration) * size.width
                    val color = phaseColor(timing.phase)
                    drawLine(
                        color = color,
                        start = Offset(x, trackTop - 10.dp.toPx()),
                        end = Offset(x, trackTop + trackHeight + 10.dp.toPx()),
                        strokeWidth = 2.5.dp.toPx()
                    )
                    drawCircle(
                        color = color,
                        radius = 4.dp.toPx(),
                        center = Offset(x, trackTop - 12.dp.toPx())
                    )
                }
            }
        }

        // Phase jump chips
        if (phaseTimings.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                phaseTimings.forEach { timing ->
                    val color = phaseColor(timing.phase)
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(SurfaceDark)
                            .clickable { onJump(timing.atMs) }
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(color)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = timing.phase.label,
                                color = color,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 0.5.sp
                            )
                        }
                        Text(
                            text = formatTimelineTime(timing.atMs),
                            color = LightGray.copy(alpha = 0.65f),
                            fontSize = 8.sp
                        )
                    }
                }
            }
        }
    }
}

/**
 * Compact controls for the detected swing window: seek to start/end,
 * move the markers to the playhead, toggle looping, replay.
 */
@Composable
fun SwingWindowBar(
    trimStart: Long,
    trimEnd: Long,
    isLoopEnabled: Boolean,
    isReportAvailable: Boolean,
    onSeekStart: () -> Unit,
    onSeekEnd: () -> Unit,
    onSetStart: () -> Unit,
    onSetEnd: () -> Unit,
    onToggleLoop: () -> Unit,
    onReplay: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!isReportAvailable || trimEnd <= 0) return

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "WINDOW",
            color = MoonstoneBlue,
            fontSize = 9.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 1.sp
        )

        WindowChip(
            label = "START ${formatTimelineTime(trimStart)}",
            accent = MustardGreen,
            onClick = onSeekStart
        )
        WindowChip(label = "SET IN", accent = LightGray.copy(alpha = 0.6f), onClick = onSetStart)

        WindowChip(
            label = "END ${formatTimelineTime(trimEnd)}",
            accent = MustardGreen,
            onClick = onSeekEnd
        )
        WindowChip(label = "SET OUT", accent = LightGray.copy(alpha = 0.6f), onClick = onSetEnd)

        WindowChip(
            label = if (isLoopEnabled) "LOOP ●" else "LOOP ○",
            accent = if (isLoopEnabled) AccentAmber else LightGray.copy(alpha = 0.5f),
            onClick = onToggleLoop
        )
        WindowChip(label = "REPLAY ▸", accent = SignalRed, onClick = onReplay)
    }
}

@Composable
private fun WindowChip(label: String, accent: Color, onClick: () -> Unit) {
    Text(
        text = label,
        color = accent,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.5.sp,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(SurfaceDark)
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 6.dp)
    )
}

fun phaseColor(phase: SwingPhaseType): Color = when (phase) {
    SwingPhaseType.ADDRESS -> LightGray
    SwingPhaseType.TAKEAWAY -> MoonstoneBlue
    SwingPhaseType.TOP -> AccentAmber
    SwingPhaseType.IMPACT -> SignalRed
    SwingPhaseType.FINISH -> MustardGreen
}

fun formatTimelineTime(ms: Long): String {
    val totalSeconds = ms / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    val centis = (ms % 1000) / 10
    return String.format(Locale.US, "%d:%02d.%02d", minutes, seconds, centis)
}
