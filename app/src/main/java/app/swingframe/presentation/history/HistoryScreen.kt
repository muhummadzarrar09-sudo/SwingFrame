package app.swingframe.presentation.history

import android.app.Application
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import app.swingframe.domain.ai.SwingReport
import app.swingframe.domain.history.SwingHistoryEntry
import app.swingframe.domain.history.SwingHistoryStore
import app.swingframe.presentation.ai.ReportBody
import app.swingframe.ui.theme.AccentAmber
import app.swingframe.ui.theme.BackgroundDark
import app.swingframe.ui.theme.LightGray
import app.swingframe.ui.theme.MoonstoneBlue
import app.swingframe.ui.theme.ScoreGreen
import app.swingframe.ui.theme.SignalRed
import app.swingframe.ui.theme.SurfaceDark
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

// ======================================================================
// ViewModel
// ======================================================================

class HistoryViewModel(application: Application) : AndroidViewModel(application) {

    private val store = SwingHistoryStore(application)

    private val _entries = MutableStateFlow<List<SwingHistoryEntry>>(emptyList())
    val entries: StateFlow<List<SwingHistoryEntry>> = _entries.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _entries.value = store.load()
        }
    }

    fun delete(id: String) {
        viewModelScope.launch {
            _entries.value = store.delete(id)
        }
    }

    fun clearAll() {
        viewModelScope.launch {
            _entries.value = store.clear()
        }
    }
}

// ======================================================================
// Screen
// ======================================================================

@Composable
fun HistoryScreen(
    viewModel: HistoryViewModel = viewModel(),
    modifier: Modifier = Modifier
) {
    val entries by viewModel.entries.collectAsState()
    var selectedEntry by remember { mutableStateOf<SwingHistoryEntry?>(null) }

    // Pick up swings analyzed while the user was on the Analyze tab.
    LaunchedEffect(Unit) { viewModel.refresh() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(BackgroundDark)
    ) {
        if (entries.isEmpty()) {
            EmptyState(modifier = Modifier.align(Alignment.Center))
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "PROGRESS",
                                color = MoonstoneBlue,
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 3.sp
                            )
                            Text(
                                text = "YOUR SWING HISTORY",
                                color = LightGray.copy(alpha = 0.45f),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 2.sp
                            )
                        }
                        Text(
                            text = "CLEAR",
                            color = SignalRed.copy(alpha = 0.8f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(SurfaceDark)
                                .clickable { viewModel.clearAll() }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }

                item {
                    StatsRow(entries = entries)
                }

                if (entries.size >= 2) {
                    item {
                        TrendCard(entries = entries.reversed())
                    }
                }

                item {
                    Text(
                        text = "ALL SWINGS",
                        color = MoonstoneBlue,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 2.sp,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }

                items(entries, key = { it.id }) { entry ->
                    HistoryCard(
                        entry = entry,
                        onClick = { selectedEntry = entry },
                        onDelete = { viewModel.delete(entry.id) }
                    )
                }
            }
        }
    }

    // Detail dialog reusing the shared report body
    selectedEntry?.let { entry ->
        Dialog(onDismissRequest = { selectedEntry = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.85f)
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(top = 14.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "SWING REPORT",
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Black,
                            fontSize = 16.sp,
                            letterSpacing = 1.5.sp
                        )
                        Text(
                            text = entry.videoLabel,
                            color = LightGray.copy(alpha = 0.55f),
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 220.dp)
                        )
                    }
                    Text(
                        text = "CLOSE",
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable { selectedEntry = null }
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                ReportBody(
                    report = entry.report,
                    isSavedToHistory = false,
                    onJumpToPhase = null,
                    onReplay = null
                )
            }
        }
    }
}

// ======================================================================
// Pieces
// ======================================================================

@Composable
private fun EmptyState(modifier: Modifier = Modifier) {
    Column(modifier = modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = "NO SWINGS YET",
            color = LightGray.copy(alpha = 0.6f),
            fontSize = 17.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 2.sp,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "Import a video on the Analyze tab and your\nswing scores, metrics and diagnostics will\nbe logged here automatically.",
            color = LightGray.copy(alpha = 0.35f),
            fontSize = 13.sp,
            lineHeight = 19.sp,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun StatsRow(entries: List<SwingHistoryEntry>) {
    val scores = entries.map { it.report.score }
    val avg = scores.average().roundToInt()
    val best = scores.maxOrNull() ?: 0

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        StatCard("SWINGS", entries.size.toString(), MoonstoneBlue, Modifier.weight(1f))
        StatCard("AVERAGE", avg.toString(), AccentAmber, Modifier.weight(1f))
        StatCard("BEST", best.toString(), ScoreGreen, Modifier.weight(1f))
    }
}

@Composable
private fun StatCard(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(SurfaceDark)
            .padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = value,
            color = accent,
            fontSize = 26.sp,
            fontWeight = FontWeight.Black
        )
        Text(
            text = label,
            color = LightGray.copy(alpha = 0.55f),
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.5.sp
        )
    }
}

/** Simple score trend line (chronological, oldest on the left). */
@Composable
private fun TrendCard(entries: List<SwingHistoryEntry>) {
    val scores = entries.map { it.report.score }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SurfaceDark)
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "SCORE TREND",
                color = MoonstoneBlue,
                fontSize = 11.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 1.5.sp
            )
            Text(
                text = "${scores.first()} → ${scores.last()}",
                color = LightGray.copy(alpha = 0.6f),
                fontSize = 11.sp
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(84.dp)
        ) {
            val n = scores.size
            if (n < 2) return@Canvas
            val stepX = size.width / (n - 1)
            fun yFor(score: Int): Float {
                val t = (score.coerceIn(0, 100) / 100f)
                // 0 at bottom, 100 at top, with a little padding
                return size.height - 8f - t * (size.height - 16f)
            }

            // Grid lines at 50 / 100
            listOf(50, 100).forEach { grid ->
                val y = yFor(grid)
                drawLine(
                    color = Color.White.copy(alpha = 0.07f),
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx()
                )
            }

            // Trend line
            val path = Path()
            scores.forEachIndexed { i, score ->
                val x = i * stepX
                val y = yFor(score)
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(
                path = path,
                color = MoonstoneBlue,
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
            )

            // Points
            scores.forEachIndexed { i, score ->
                val x = i * stepX
                val y = yFor(score)
                val isLast = i == n - 1
                drawCircle(
                    color = if (isLast) ScoreGreen else AccentAmber,
                    radius = if (isLast) 6.dp.toPx() else 4.dp.toPx(),
                    center = Offset(x, y)
                )
            }
        }
    }
}

@Composable
private fun HistoryCard(
    entry: SwingHistoryEntry,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val report = entry.report
    val scoreColor = when {
        report.score >= 85 -> ScoreGreen
        report.score >= 65 -> AccentAmber
        else -> SignalRed
    }
    val topFlaw = report.flaws.firstOrNull()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SurfaceDark)
            .clickable { onClick() }
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Score badge
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(scoreColor.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = report.score.toString(),
                    color = scoreColor,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = formatDate(entry.timestamp),
                    color = LightGray,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = entry.videoLabel,
                    color = LightGray.copy(alpha = 0.45f),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (topFlaw != null) {
                    Text(
                        text = "▸ ${topFlaw.name}",
                        color = when (topFlaw.severity) {
                            app.swingframe.domain.ai.FlawSeverity.CRITICAL -> SignalRed
                            app.swingframe.domain.ai.FlawSeverity.WARNING -> AccentAmber
                            app.swingframe.domain.ai.FlawSeverity.INFO -> MoonstoneBlue
                        },
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "Delete",
                    tint = LightGray.copy(alpha = 0.35f)
                )
            }
        }

        // Metric chips
        val chips = metricChips(report.metrics)
        if (chips.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                chips.take(4).forEach { chip ->
                    Text(
                        text = chip,
                        color = MoonstoneBlue.copy(alpha = 0.9f),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(BackgroundDark)
                            .padding(horizontal = 7.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

// ======================================================================
// Helpers
// ======================================================================

private fun metricChips(m: app.swingframe.domain.ai.SwingMetrics): List<String> = buildList {
    m.tempoRatio?.let { add(String.format(Locale.US, "TEMPO %.1f:1", it)) }
    m.shoulderTurnDeg?.let { add("TURN ${it.roundToInt()}°") }
    m.spineChangeDeg?.let { add(String.format(Locale.US, "POSTURE %+.0f°", it)) }
    m.swayShoulderWidths?.let { add(String.format(Locale.US, "SWAY %.2f", it)) }
}

private fun formatDate(timestamp: Long): String {
    val formatter = SimpleDateFormat("MMM d, yyyy · h:mm a", Locale.getDefault())
    return formatter.format(Date(timestamp))
}
