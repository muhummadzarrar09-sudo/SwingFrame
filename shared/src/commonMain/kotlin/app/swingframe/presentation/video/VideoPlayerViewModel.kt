package app.swingframe.presentation.video

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.swingframe.domain.ai.PreProcessResult
import app.swingframe.domain.ai.SwingPhaseType
import app.swingframe.domain.ai.SwingSkeleton
import app.swingframe.domain.history.SwingHistoryEntry
import app.swingframe.domain.history.SwingHistoryStore
import app.swingframe.platform.PlatformVideoPlayer
import app.swingframe.platform.createPlatformVideoAnalyzer
import app.swingframe.platform.createPlatformVideoPlayer
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import kotlin.math.abs
import kotlin.random.Random

class VideoPlayerViewModel(
    private val historyStore: SwingHistoryStore = SwingHistoryStore()
) : ViewModel() {

    private val _state = MutableStateFlow(VideoPlayerState())
    val state: StateFlow<VideoPlayerState> = _state.asStateFlow()

    /** Platform player seam (ExoPlayer on Android). */
    val player: PlatformVideoPlayer = createPlatformVideoPlayer()

    /** Platform analysis seam (MediaMetadataRetriever + ML Kit on Android). */
    private val videoAnalyzer = createPlatformVideoAnalyzer()

    /** Sorted skeleton index for O(log n) nearest-skeleton lookups while scrubbing. */
    private var skeletonIndex: Map<Long, SwingSkeleton> = emptyMap()
    private var skeletonKeys: List<Long> = emptyList()

    /** Guard so the same video isn't saved twice if re-imported. */
    private var lastSavedSignature: String? = null

    init {
        player.onReady = { onPlayerReady() }
        player.onIsPlayingChanged = { playing ->
            _state.update { it.copy(isPlaying = playing) }
        }

        // ~60fps UI refresh: keeps position, loop and live metrics in sync.
        viewModelScope.launch {
            while (true) {
                val s = _state.value
                if (!s.isScrubbing) {
                    var pos = player.currentPositionMs
                    val duration = player.durationMs

                    // Enforce the swing-window loop.
                    if (s.isLoopEnabled && s.trimEnd > 0 && duration > 0 &&
                        pos >= s.trimEnd && player.isPlaying
                    ) {
                        player.seekTo(s.trimStart)
                        pos = s.trimStart
                    }

                    val skeleton = nearestSkeleton(pos, SKELETON_TOLERANCE_MS)
                    val aspect = if (s.videoAspect > 0f) s.videoAspect else 1f
                    _state.update {
                        it.copy(
                            currentPosition = pos,
                            duration = duration,
                            currentSkeleton = skeleton,
                            liveSpineAngle = skeleton?.spineAngleDeg(aspect),
                            livePhase = phaseForPosition(it.aiReport, pos)
                        )
                    }
                }
                delay(16L)
            }
        }
    }

    fun onIntent(intent: VideoPlayerIntent) {
        when (intent) {
            is VideoPlayerIntent.SelectVideo -> selectVideo(intent.uri)

            VideoPlayerIntent.TogglePlayPause -> {
                if (player.isPlaying) player.pause() else player.play()
            }

            VideoPlayerIntent.PausePlayback -> {
                player.pause()
            }

            is VideoPlayerIntent.SeekTo -> {
                // Scrubbing: pause for precision and freeze live updates
                // until the gesture finishes (ScrubEnd).
                player.pause()
                player.seekTo(intent.position.coerceAtLeast(0L))
                _state.update { it.copy(currentPosition = intent.position, isScrubbing = true) }
            }

            VideoPlayerIntent.ScrubEnd -> {
                _state.update { it.copy(isScrubbing = false) }
            }

            is VideoPlayerIntent.SetPlaybackSpeed -> {
                player.setSpeed(intent.speed)
                _state.update { it.copy(playbackSpeed = intent.speed) }
            }

            VideoPlayerIntent.NextFrame -> stepFrame(+1)
            VideoPlayerIntent.PreviousFrame -> stepFrame(-1)

            VideoPlayerIntent.ToggleAi -> {
                _state.update { it.copy(isAiEnabled = !it.isAiEnabled) }
            }

            VideoPlayerIntent.ToggleReport -> {
                _state.update { it.copy(isReportOpen = !it.isReportOpen) }
            }

            VideoPlayerIntent.ToggleLoop -> {
                _state.update { it.copy(isLoopEnabled = !it.isLoopEnabled) }
            }

            VideoPlayerIntent.SetTrimStartAtPlayhead -> {
                val s = _state.value
                val pos = player.currentPositionMs
                val end = if (s.trimEnd > pos) s.trimEnd else s.duration
                _state.update { it.copy(trimStart = pos, trimEnd = end) }
            }

            VideoPlayerIntent.SetTrimEndAtPlayhead -> {
                val s = _state.value
                val pos = player.currentPositionMs
                val start = if (s.trimStart < pos) s.trimStart else 0L
                _state.update { it.copy(trimStart = start, trimEnd = pos) }
            }

            VideoPlayerIntent.ReplaySwing -> {
                val s = _state.value
                val target = when {
                    s.trimStart > 0 -> s.trimStart
                    else -> s.aiReport?.timingOf(SwingPhaseType.ADDRESS)?.atMs ?: 0L
                }
                player.seekTo(target)
                player.play()
                _state.update { it.copy(currentPosition = target, isScrubbing = false, isReportOpen = false) }
            }

            is VideoPlayerIntent.JumpToPhase -> {
                val at = _state.value.aiReport?.timingOf(intent.phase)?.atMs ?: return
                player.pause()
                player.seekTo(at)
                _state.update {
                    it.copy(currentPosition = at, isScrubbing = false, isReportOpen = false)
                }
            }

            is VideoPlayerIntent.JumpTo -> {
                player.pause()
                player.seekTo(intent.position.coerceAtLeast(0L))
                _state.update {
                    it.copy(currentPosition = intent.position, isScrubbing = false)
                }
            }

            VideoPlayerIntent.ToggleHandTrail -> {
                _state.update { it.copy(showHandTrail = !it.showHandTrail) }
            }

            VideoPlayerIntent.ToggleSwingPlane -> {
                _state.update { it.copy(showSwingPlane = !it.showSwingPlane) }
            }
        }
    }

    // ------------------------------------------------------------------
    // Internals
    // ------------------------------------------------------------------

    private fun selectVideo(uri: String) {
        _state.update {
            it.copy(
                videoUri = uri,
                isPreProcessing = true,
                preProcessProgress = 0f,
                cachedSkeletons = emptyMap(),
                aiReport = null,
                isReportOpen = false,
                isAiEnabled = true,
                currentSkeleton = null,
                livePhase = null,
                liveSpineAngle = null,
                trimStart = 0L,
                trimEnd = 0L,
                isLoopEnabled = false,
                videoAspect = 0f,
                videoFps = 30f,
                isSavedToHistory = false
            )
        }

        player.pause()
        skeletonIndex = emptyMap()
        skeletonKeys = emptyList()

        viewModelScope.launch {
            val result = videoAnalyzer.processVideo(uri) { progress ->
                _state.update { it.copy(preProcessProgress = progress) }
            }

            // viewModelScope resumes on Main — same as the old withContext(Main) block.
            skeletonIndex = result.skeletons
            skeletonKeys = result.skeletons.keys.sorted()
            val saved = saveToHistoryIfNew(uri, result)

            _state.update {
                it.copy(
                    isPreProcessing = false,
                    cachedSkeletons = result.skeletons,
                    aiReport = result.report,
                    isReportOpen = true,
                    videoAspect = result.aspectRatio,
                    videoFps = result.fps,
                    isSavedToHistory = saved
                )
            }

            player.prepare(uri, autoPlay = true)
        }
    }

    /** Auto-saves every completed analysis to the Progress log (deduped per video+score). */
    private suspend fun saveToHistoryIfNew(
        uri: String,
        result: PreProcessResult
    ): Boolean {
        if (!result.report.isValid) return false
        val label = uri.substringAfterLast('/').ifBlank { "Imported video" }
        val addressMs = result.report.timingOf(SwingPhaseType.ADDRESS)?.atMs ?: 0L
        val signature = "$label|${result.report.score}|$addressMs"
        if (signature == lastSavedSignature) return false
        return try {
            val entry = SwingHistoryEntry(
                id = newId(),
                timestamp = Clock.System.now().toEpochMilliseconds(),
                videoLabel = label,
                addressMs = addressMs,
                report = result.report
            )
            historyStore.add(entry)
            lastSavedSignature = signature
            true
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Called from the platform player seam when ExoPlayer first reaches
     * STATE_READY with a known duration: sizes the swing window around the
     * detected address → impact phases (first time only, trimEnd == 0).
     */
    private fun onPlayerReady() {
        val dur = player.durationMs
        val s = _state.value
        var trimStart = s.trimStart
        var trimEnd = s.trimEnd
        var loop = s.isLoopEnabled

        if (dur > 0 && trimEnd == 0L) {
            val report = s.aiReport
            val address = report?.timingOf(SwingPhaseType.ADDRESS)?.atMs
            val impact = report?.timingOf(SwingPhaseType.IMPACT)?.atMs
            if (address != null && impact != null) {
                trimStart = (address - 400).coerceAtLeast(0L)
                trimEnd = (impact + 1200).coerceAtMost(dur)
                loop = true
                // Start playback right at the swing.
                player.seekTo(trimStart)
            }
        }
        _state.update {
            it.copy(duration = dur, trimStart = trimStart, trimEnd = trimEnd, isLoopEnabled = loop)
        }
    }

    private fun stepFrame(direction: Int) {
        player.pause()
        val stepMs = (1000f / _state.value.videoFps).toLong().coerceIn(16L, 66L)
        val dur = player.durationMs
        var next = player.currentPositionMs + direction * stepMs
        if (dur > 0) next = next.coerceIn(0L, dur) else next = next.coerceAtLeast(0L)
        player.seekTo(next)
        _state.update { it.copy(currentPosition = next, isScrubbing = false) }
    }

    private fun nearestSkeleton(pos: Long, toleranceMs: Long): SwingSkeleton? {
        if (skeletonKeys.isEmpty()) return null
        // Binary search for the insertion point, then check floor / ceil candidates.
        var idx = skeletonKeys.binarySearch(pos)
        if (idx < 0) idx = -(idx + 1)
        val floorIdx = idx - 1
        val ceilIdx = idx
        val bestKey = when {
            floorIdx < 0 -> skeletonKeys.getOrNull(ceilIdx)
            ceilIdx >= skeletonKeys.size -> skeletonKeys[floorIdx]
            else -> if (pos - skeletonKeys[floorIdx] <= skeletonKeys[ceilIdx] - pos)
                skeletonKeys[floorIdx] else skeletonKeys[ceilIdx]
        } ?: return null
        return if (abs(bestKey - pos) <= toleranceMs) skeletonIndex[bestKey] else null
    }

    private fun phaseForPosition(
        report: app.swingframe.domain.ai.SwingReport?,
        pos: Long
    ): SwingPhaseType? {
        if (report == null || report.phaseTimings.isEmpty()) return null
        var current: SwingPhaseType? = null
        for (timing in report.phaseTimings) {
            if (pos >= timing.atMs) current = timing.phase
        }
        return current ?: report.phaseTimings.first().phase
    }

    /** Common-code random hex id (java.util.UUID is JVM-only). */
    private fun newId(): String = buildString(32) {
        repeat(32) { append("0123456789abcdef"[Random.nextInt(16)]) }
    }

    override fun onCleared() {
        super.onCleared()
        player.onReady = null
        player.onIsPlayingChanged = null
        player.release()
    }

    companion object {
        /** Only show a skeleton when it belongs to (roughly) the visible frame. */
        const val SKELETON_TOLERANCE_MS = 80L
    }
}
