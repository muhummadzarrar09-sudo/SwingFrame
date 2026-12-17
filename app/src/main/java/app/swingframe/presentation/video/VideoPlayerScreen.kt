package app.swingframe.presentation.video

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.ui.PlayerView
import app.swingframe.domain.ai.SwingPhaseType
import app.swingframe.domain.ai.SwingSkeleton
import app.swingframe.presentation.ai.SkeletonOverlay
import app.swingframe.presentation.ai.SwingReportSheet
import app.swingframe.ui.theme.*
import kotlin.math.roundToInt

@Composable
fun VideoPlayerScreen(
    viewModel: VideoPlayerViewModel = viewModel(),
    modifier: Modifier = Modifier
) {
    val state by viewModel.state.collectAsState()

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        uri?.let { viewModel.onIntent(VideoPlayerIntent.SelectVideo(it)) }
    }

    // ------------------------------------------------------------------
    // Pre-processing splash
    // ------------------------------------------------------------------
    if (state.isPreProcessing) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(BackgroundDark),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = "ANALYZING SWING",
                color = MoonstoneBlue,
                fontSize = 22.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 3.sp
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (state.preProcessProgress < 0.30f)
                    "PASS 1 · SCANNING FOR THE SWING"
                else
                    "PASS 2 · MAPPING SKELETON & METRICS",
                color = LightGray.copy(alpha = 0.7f),
                fontSize = 11.sp,
                letterSpacing = 1.sp
            )
            Spacer(modifier = Modifier.height(28.dp))
            LinearProgressIndicator(
                progress = { state.preProcessProgress },
                modifier = Modifier
                    .fillMaxWidth(0.6f)
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = MustardGreen,
                trackColor = SurfaceDark
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "${(state.preProcessProgress * 100).toInt()}%",
                color = MustardGreen,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
            )
        }
        return
    }

    val report = state.aiReport

    // Hand-path trails restricted to the detected swing window
    val trails = remember(state.cachedSkeletons, state.trimStart, state.trimEnd) {
        val entries = state.cachedSkeletons.entries
            .filter { state.trimEnd <= 0L || it.key in state.trimStart..state.trimEnd }
            .sortedBy { it.key }
        listOf(
            entries.mapNotNull { it.value.leadWrist() },
            entries.mapNotNull { it.value.trailWrist() }
        ).filter { it.size >= 2 }
    }

    // Swing plane line: lead wrist at address -> lead wrist at top
    val planePair = remember(report, state.cachedSkeletons) {
        val addressMs = report?.timingOf(SwingPhaseType.ADDRESS)?.atMs
        val topMs = report?.timingOf(SwingPhaseType.TOP)?.atMs
        if (addressMs == null || topMs == null) {
            null
        } else {
            val a = nearestEntry(state.cachedSkeletons, addressMs)?.value?.leadWrist()
            val b = nearestEntry(state.cachedSkeletons, topMs)?.value?.leadWrist()
            if (a != null && b != null) a to b else null
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(BackgroundDark)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {

            // ------------------------------------------------------------------
            // Top bar
            // ------------------------------------------------------------------
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "SWING",
                        color = MoonstoneBlue,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 3.sp
                    )
                    Text(
                        text = "ON-DEVICE AI ANALYSIS",
                        color = LightGray.copy(alpha = 0.45f),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.sp
                    )
                }
                Button(
                    onClick = { videoPickerLauncher.launch("video/*") },
                    colors = ButtonDefaults.buttonColors(containerColor = MustardGreen),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Import", tint = BackgroundDark)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "IMPORT",
                        color = BackgroundDark,
                        fontWeight = FontWeight.Black,
                        fontSize = 13.sp,
                        letterSpacing = 1.sp
                    )
                }
            }

            // ------------------------------------------------------------------
            // Video + AI overlay + HUD
            // ------------------------------------------------------------------
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.Black)
            ) {
                if (state.videoUri == null) {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "NO SWING LOADED",
                            color = LightGray.copy(alpha = 0.6f),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 2.sp
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Set your phone on a tripod, then import\na video of your swing",
                            color = LightGray.copy(alpha = 0.35f),
                            fontSize = 12.sp,
                            lineHeight = 17.sp
                        )
                    }
                } else {
                    AndroidView(
                        factory = { context ->
                            PlayerView(context).apply {
                                player = viewModel.player
                                useController = false // We are building a custom controller
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )

                    // AI layer (skeleton, trails, plane)
                    if (state.isAiEnabled) {
                        SkeletonOverlay(
                            skeleton = state.currentSkeleton,
                            videoAspect = state.videoAspect,
                            trails = if (state.showHandTrail) trails else emptyList(),
                            plane = if (state.showSwingPlane) planePair else null
                        )
                    }

                    // HUD chips
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        HudChip(
                            text = "◉ ${state.livePhase?.label ?: "—"}",
                            accent = state.livePhase?.let { phaseColor(it) } ?: MoonstoneBlue
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            state.liveSpineAngle?.let { angle ->
                                HudChip(text = "SPINE ${angle.roundToInt()}°", accent = MustardGreen)
                            }
                            HudChip(
                                text = "${state.videoFps.roundToInt()} FPS",
                                accent = LightGray.copy(alpha = 0.7f)
                            )
                        }
                    }

                    // Center play button while paused
                    if (!state.isPlaying) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.55f))
                                .clickable { viewModel.onIntent(VideoPlayerIntent.TogglePlayPause) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = "Play",
                                tint = Color.White,
                                modifier = Modifier.size(38.dp)
                            )
                        }
                    }
                }
            }

            // ------------------------------------------------------------------
            // Timeline with phase markers + swing window controls
            // ------------------------------------------------------------------
            PhaseTimeline(
                position = state.currentPosition,
                duration = state.duration,
                phaseTimings = report?.phaseTimings ?: emptyList(),
                trimStart = state.trimStart,
                trimEnd = state.trimEnd,
                onSeek = { viewModel.onIntent(VideoPlayerIntent.SeekTo(it)) },
                onJump = { viewModel.onIntent(VideoPlayerIntent.JumpTo(it)) },
                onScrubFinished = { viewModel.onIntent(VideoPlayerIntent.ScrubEnd) },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )

            SwingWindowBar(
                trimStart = state.trimStart,
                trimEnd = state.trimEnd,
                isLoopEnabled = state.isLoopEnabled,
                isReportAvailable = report != null,
                onSeekStart = { viewModel.onIntent(VideoPlayerIntent.JumpTo(state.trimStart)) },
                onSeekEnd = { viewModel.onIntent(VideoPlayerIntent.JumpTo(state.trimEnd)) },
                onSetStart = { viewModel.onIntent(VideoPlayerIntent.SetTrimStartAtPlayhead) },
                onSetEnd = { viewModel.onIntent(VideoPlayerIntent.SetTrimEndAtPlayhead) },
                onToggleLoop = { viewModel.onIntent(VideoPlayerIntent.ToggleLoop) },
                onReplay = { viewModel.onIntent(VideoPlayerIntent.ReplaySwing) }
            )

            // ------------------------------------------------------------------
            // Controller card
            // ------------------------------------------------------------------
            CustomVideoController(
                state = state,
                hasReport = report != null,
                onIntent = { viewModel.onIntent(it) }
            )
        }

        // ------------------------------------------------------------------
        // Report sheet overlay
        // ------------------------------------------------------------------
        if (state.isReportOpen && report != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { viewModel.onIntent(VideoPlayerIntent.ToggleReport) }
            )
            SwingReportSheet(
                report = report,
                isSavedToHistory = state.isSavedToHistory,
                onClose = { viewModel.onIntent(VideoPlayerIntent.ToggleReport) },
                onJumpToPhase = { viewModel.onIntent(VideoPlayerIntent.JumpToPhase(it)) },
                onReplay = { viewModel.onIntent(VideoPlayerIntent.ReplaySwing) },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }
}

// ======================================================================
// HUD chip over the video
// ======================================================================

@Composable
private fun HudChip(text: String, accent: Color) {
    Text(
        text = text,
        color = accent,
        fontSize = 10.sp,
        fontWeight = FontWeight.Black,
        letterSpacing = 1.sp,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color.Black.copy(alpha = 0.6f))
            .padding(horizontal = 8.dp, vertical = 5.dp)
    )
}

// ======================================================================
// Custom transport controls
// ======================================================================

@Composable
fun CustomVideoController(
    state: VideoPlayerState,
    hasReport: Boolean,
    onIntent: (VideoPlayerIntent) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 12.dp)
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        // Time readout (scrubbing lives in the PhaseTimeline above)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = formatTime(state.currentPosition),
                color = MaterialTheme.colorScheme.primary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Black
            )
            if (state.trimEnd > state.trimStart && state.trimStart > 0) {
                Text(
                    text = "WINDOW ${formatTime(state.trimStart)} – ${formatTime(state.trimEnd)}" +
                        if (state.isLoopEnabled) "  ⟳" else "",
                    color = if (state.isLoopEnabled) AccentAmber else LightGray.copy(alpha = 0.5f),
                    fontSize = 11.sp
                )
            }
            Text(
                text = formatTime(state.duration),
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                fontSize = 12.sp
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Transport row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Speed pill
            Text(
                text = "${state.playbackSpeed}x",
                color = AccentAmber,
                fontWeight = FontWeight.Black,
                fontSize = 14.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(SurfaceDark)
                    .clickable {
                        val nextSpeed = when (state.playbackSpeed) {
                            1.0f -> 0.5f
                            0.5f -> 0.25f
                            0.25f -> 0.1f
                            else -> 1.0f
                        }
                        onIntent(VideoPlayerIntent.SetPlaybackSpeed(nextSpeed))
                    }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            )

            IconButton(onClick = { onIntent(VideoPlayerIntent.PreviousFrame) }) {
                Icon(
                    imageVector = Icons.Default.KeyboardArrowLeft,
                    contentDescription = "Previous frame",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(30.dp)
                )
            }

            FloatingActionButton(
                onClick = { onIntent(VideoPlayerIntent.TogglePlayPause) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = BackgroundDark,
                modifier = Modifier.size(54.dp)
            ) {
                if (state.isPlaying) {
                    Text("‖", fontWeight = FontWeight.Black, fontSize = 22.sp)
                } else {
                    Icon(
                        Icons.Default.PlayArrow,
                        contentDescription = "Play",
                        modifier = Modifier.size(32.dp)
                    )
                }
            }

            IconButton(onClick = { onIntent(VideoPlayerIntent.NextFrame) }) {
                Icon(
                    imageVector = Icons.Default.KeyboardArrowRight,
                    contentDescription = "Next frame",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(30.dp)
                )
            }

            // Loop pill
            Text(
                text = if (state.isLoopEnabled) "LOOP ●" else "LOOP ○",
                color = if (state.isLoopEnabled) AccentAmber else LightGray.copy(alpha = 0.5f),
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(SurfaceDark)
                    .clickable { onIntent(VideoPlayerIntent.ToggleLoop) }
                    .padding(horizontal = 10.dp, vertical = 9.dp)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Toggle row: overlays + report
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TogglePill(
                label = "SKELETON",
                active = state.isAiEnabled,
                onClick = { onIntent(VideoPlayerIntent.ToggleAi) },
                modifier = Modifier.weight(1f)
            )
            TogglePill(
                label = "TRAIL",
                active = state.showHandTrail,
                onClick = { onIntent(VideoPlayerIntent.ToggleHandTrail) },
                modifier = Modifier.weight(1f)
            )
            TogglePill(
                label = "PLANE",
                active = state.showSwingPlane,
                onClick = { onIntent(VideoPlayerIntent.ToggleSwingPlane) },
                modifier = Modifier.weight(1f)
            )
            TogglePill(
                label = "AI COACH",
                active = state.isReportOpen,
                enabled = hasReport,
                onClick = { onIntent(VideoPlayerIntent.ToggleReport) },
                modifier = Modifier.weight(1.3f)
            )
        }
    }
}

@Composable
private fun TogglePill(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val color = when {
        !enabled -> LightGray.copy(alpha = 0.25f)
        active -> MustardGreen
        else -> LightGray.copy(alpha = 0.55f)
    }
    Text(
        text = label,
        color = color,
        fontSize = 11.sp,
        fontWeight = FontWeight.Black,
        letterSpacing = 0.5.sp,
        maxLines = 1,
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(SurfaceDark)
            .clickable(enabled = enabled) { onClick() }
            .padding(vertical = 9.dp),
        textAlign = androidx.compose.ui.text.style.TextAlign.Center
    )
}

// ======================================================================
// Helpers
// ======================================================================

private fun nearestEntry(
    map: Map<Long, SwingSkeleton>,
    targetMs: Long
): Map.Entry<Long, SwingSkeleton>? =
    map.entries.minByOrNull { kotlin.math.abs(it.key - targetMs) }

private fun formatTime(ms: Long): String {
    val totalSeconds = ms / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    val milliseconds = (ms % 1000) / 10
    return String.format(java.util.Locale.US, "%02d:%02d.%02d", minutes, seconds, milliseconds)
}
