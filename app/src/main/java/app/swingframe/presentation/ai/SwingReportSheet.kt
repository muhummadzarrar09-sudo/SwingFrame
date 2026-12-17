package app.swingframe.presentation.ai

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberScrollState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.swingframe.domain.ai.CategoryScore
import app.swingframe.domain.ai.FlawSeverity
import app.swingframe.domain.ai.SwingMetrics
import app.swingframe.domain.ai.SwingPhaseType
import app.swingframe.domain.ai.SwingReport
import app.swingframe.ui.theme.AccentAmber
import app.swingframe.ui.theme.BackgroundDark
import app.swingframe.ui.theme.LightGray
import app.swingframe.ui.theme.MoonstoneBlue
import app.swingframe.ui.theme.MustardGreen
import app.swingframe.ui.theme.ScoreGreen
import app.swingframe.ui.theme.SignalRed
import app.swingframe.ui.theme.SurfaceDark
import java.util.Locale
import kotlin.math.roundToInt

// ======================================================================
// Bottom sheet chrome
// ======================================================================

@Composable
fun SwingReportSheet(
    report: SwingReport,
    isSavedToHistory: Boolean,
    onClose: () -> Unit,
    onJumpToPhase: (SwingPhaseType) -> Unit,
    onReplay: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .fillMaxHeight(0.86f)
            .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.97f))
    ) {
        // Drag handle + header
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .width(44.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(LightGray.copy(alpha = 0.35f))
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "AI SWING REPORT",
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Black,
                letterSpacing = 1.5.sp,
                fontSize = 17.sp
            )
            Text(
                text = "CLOSE",
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                modifier = Modifier.clickable { onClose() }
            )
        }

        ReportBody(
            report = report,
            isSavedToHistory = isSavedToHistory,
            onJumpToPhase = onJumpToPhase,
            onReplay = onReplay
        )
    }
}

// ======================================================================
// Shared report content (also used by the Progress detail dialog)
// ======================================================================

@Composable
fun ReportBody(
    report: SwingReport,
    isSavedToHistory: Boolean,
    onJumpToPhase: ((SwingPhaseType) -> Unit)?,
    onReplay: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        // ---- Score hero ----
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                ScoreGauge(score = report.score, isValid = report.isValid)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (report.isValid) gradeFor(report.score) else "--",
                        color = scoreColor(report.score),
                        fontSize = 40.sp,
                        fontWeight = FontWeight.Black,
                        lineHeight = 42.sp
                    )
                    Text(
                        text = "SWING SCORE",
                        color = LightGray.copy(alpha = 0.7f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = buildString {
                            append("${report.categoryScores.size} pillars graded · ")
                            append("${report.flaws.size} finding")
                            if (report.flaws.size != 1) append("s")
                        },
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                        fontSize = 12.sp
                    )
                }
            }
        }

        // ---- Category bars ----
        if (report.categoryScores.isNotEmpty()) {
            item {
                SectionTitle("SCORE BREAKDOWN")
                Spacer(modifier = Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    report.categoryScores.forEach { category ->
                        CategoryRow(category)
                    }
                }
            }
        }

        // ---- Metrics grid ----
        val cells = metricCells(report.metrics)
        if (cells.isNotEmpty()) {
            item { SectionTitle("SWING METRICS") }
            items(cells.chunked(2)) { row ->
                Row(modifier = Modifier.fillMaxWidth()) {
                    row.forEach { cell ->
                        Box(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                            MetricCard(cell)
                        }
                    }
                    if (row.size == 1) {
                        Spacer(modifier = Modifier.weight(1f).padding(end = 6.dp))
                    }
                }
            }
        }

        // ---- Phase jump chips ----
        if (onJumpToPhase != null && report.phaseTimings.isNotEmpty()) {
            item {
                SectionTitle("JUMP TO PHASE")
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    report.phaseTimings.forEach { timing ->
                        PhaseButton(
                            label = timing.phase.label,
                            timeMs = timing.atMs,
                            onClick = { onJumpToPhase(timing.phase) }
                        )
                    }
                }
            }
        }

        // ---- Flaws ----
        item { SectionTitle("DIAGNOSTICS") }
        items(report.flaws) { flaw ->
            FlawCard(
                name = flaw.name,
                description = flaw.description,
                severity = flaw.severity
            )
        }

        // ---- Actions ----
        if (onReplay != null || isSavedToHistory) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (onReplay != null) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MustardGreen)
                                .clickable { onReplay() }
                                .padding(vertical = 14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "REPLAY SWING",
                                color = BackgroundDark,
                                fontWeight = FontWeight.Black,
                                fontSize = 13.sp,
                                letterSpacing = 1.5.sp
                            )
                        }
                    }
                    if (isSavedToHistory) {
                        Text(
                            text = "SAVED TO PROGRESS ✓",
                            color = ScoreGreen,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp
                        )
                    }
                }
            }
        }
    }
}

// ======================================================================
// Pieces
// ======================================================================

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        color = MoonstoneBlue,
        fontSize = 12.sp,
        fontWeight = FontWeight.Black,
        letterSpacing = 2.sp
    )
}

@Composable
private fun ScoreGauge(score: Int, isValid: Boolean) {
    Box(modifier = Modifier.size(118.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 11.dp.toPx()
            val inset = stroke / 2f
            val arcSize = Size(size.width - stroke, size.height - stroke)
            val trackColor = Color.White.copy(alpha = 0.08f)
            val sweep = 270f

            drawArc(
                color = trackColor,
                startAngle = 135f,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            if (isValid) {
                drawArc(
                    color = scoreColor(score),
                    startAngle = 135f,
                    sweepAngle = sweep * (score.coerceIn(0, 100) / 100f),
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = if (isValid) score.toString() else "--",
                color = if (isValid) scoreColor(score) else LightGray.copy(alpha = 0.5f),
                fontSize = 34.sp,
                fontWeight = FontWeight.Black
            )
            Text(
                text = "OUT OF 100",
                color = LightGray.copy(alpha = 0.55f),
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.5.sp
            )
        }
    }
}

@Composable
private fun CategoryRow(category: CategoryScore) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = category.label.uppercase(Locale.US),
            color = LightGray,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp,
            modifier = Modifier.width(86.dp)
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(Color.White.copy(alpha = 0.08f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(category.score.coerceIn(0, 100) / 100f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(4.dp))
                    .background(scoreColor(category.score))
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = category.score.toString(),
            color = scoreColor(category.score),
            fontSize = 14.sp,
            fontWeight = FontWeight.Black,
            textAlign = TextAlign.End,
            modifier = Modifier.width(28.dp)
        )
    }
}

private data class MetricCell(val label: String, val value: String, val sub: String?)

@Composable
private fun MetricCard(cell: MetricCell) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(BackgroundDark)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Text(
            text = cell.label,
            color = MoonstoneBlue.copy(alpha = 0.85f),
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = cell.value,
            color = LightGray,
            fontSize = 19.sp,
            fontWeight = FontWeight.Black
        )
        if (cell.sub != null) {
            Text(
                text = cell.sub,
                color = LightGray.copy(alpha = 0.5f),
                fontSize = 9.sp
            )
        }
    }
}

@Composable
private fun PhaseButton(label: String, timeMs: Long, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(SurfaceDark)
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            color = MaterialTheme.colorScheme.primary,
            fontSize = 10.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 1.sp
        )
        Text(
            text = formatTime(timeMs),
            color = LightGray.copy(alpha = 0.7f),
            fontSize = 9.sp
        )
    }
}

@Composable
private fun FlawCard(name: String, description: String, severity: FlawSeverity) {
    val accent = when (severity) {
        FlawSeverity.CRITICAL -> SignalRed
        FlawSeverity.WARNING -> AccentAmber
        FlawSeverity.INFO -> MoonstoneBlue
    }
    val bg = when (severity) {
        FlawSeverity.CRITICAL -> SignalRed.copy(alpha = 0.12f)
        FlawSeverity.WARNING -> AccentAmber.copy(alpha = 0.10f)
        FlawSeverity.INFO -> SurfaceDark
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .padding(12.dp)
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(2.dp))
                .background(accent)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = name.uppercase(Locale.US),
                    color = accent,
                    fontWeight = FontWeight.Black,
                    fontSize = 13.sp,
                    letterSpacing = 0.5.sp
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = severity.name,
                    color = accent.copy(alpha = 0.8f),
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(accent.copy(alpha = 0.15f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = description,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                fontSize = 12.sp,
                lineHeight = 17.sp
            )
        }
    }
}

// ======================================================================
// Helpers
// ======================================================================

private fun scoreColor(score: Int): Color = when {
    score >= 85 -> ScoreGreen
    score >= 65 -> AccentAmber
    else -> SignalRed
}

private fun gradeFor(score: Int): String = when {
    score >= 90 -> "A"
    score >= 80 -> "B"
    score >= 70 -> "C"
    score >= 55 -> "D"
    else -> "F"
}

private fun metricCells(m: SwingMetrics): List<MetricCell> = buildList {
    m.spineAddressDeg?.let {
        add(MetricCell("SPINE @ ADDRESS", "${it.roundToInt()}°", "from horizontal"))
    }
    m.spineImpactDeg?.let {
        add(MetricCell("SPINE @ IMPACT", "${it.roundToInt()}°", "from horizontal"))
    }
    m.spineChangeDeg?.let {
        add(MetricCell("POSTURE DRIFT", String.format(Locale.US, "%+.0f°", it), "address → impact"))
    }
    m.shoulderTurnDeg?.let {
        add(MetricCell("SHOULDER TURN", "${it.roundToInt()}°", "estimated at top"))
    }
    m.hipTurnDeg?.let {
        add(MetricCell("HIP TURN", "${it.roundToInt()}°", "estimated at top"))
    }
    m.xFactorDeg?.let {
        add(MetricCell("X-FACTOR", "${it.roundToInt()}°", "shoulder − hip turn"))
    }
    m.tempoRatio?.let {
        add(MetricCell("TEMPO", String.format(Locale.US, "%.1f : 1", it), "tour ≈ 3 : 1"))
    }
    m.backswingMs?.let {
        add(MetricCell("BACKSWING", "$it ms", "address → top"))
    }
    m.downswingMs?.let {
        add(MetricCell("DOWNSWING", "$it ms", "top → impact"))
    }
    m.swayShoulderWidths?.let {
        add(MetricCell("BODY SWAY", String.format(Locale.US, "%.2f", it), "shoulder-widths"))
    }
    m.headShiftShoulderWidths?.let {
        add(MetricCell("HEAD SHIFT", String.format(Locale.US, "%.2f", it), "shoulder-widths"))
    }
    m.headDropShoulderWidths?.let {
        add(MetricCell("HEAD DROP", String.format(Locale.US, "%+.2f", it), "shoulder-widths"))
    }
    m.leadElbowTopDeg?.let {
        add(MetricCell("LEAD ELBOW", "${it.roundToInt()}°", "at top of swing"))
    }
    m.handPathAngleDeg?.let {
        add(MetricCell("HAND PATH", "${it.roundToInt()}°", "address → top"))
    }
}

private fun formatTime(ms: Long): String {
    val totalSeconds = ms / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    val centis = (ms % 1000) / 10
    return String.format(Locale.US, "%d:%02d.%02d", minutes, seconds, centis)
}
