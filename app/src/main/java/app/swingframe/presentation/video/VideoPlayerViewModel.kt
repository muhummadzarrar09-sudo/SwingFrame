package app.swingframe.presentation.video

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import app.swingframe.domain.ai.OnDevicePoseAnalyzer
import app.swingframe.domain.ai.SwingPhaseType
import app.swingframe.domain.ai.SwingSkeleton
import app.swingframe.domain.ai.VideoPreProcessor
import app.swingframe.domain.history.SwingHistoryEntry
import app.swingframe.domain.history.SwingHistoryStore
import java.util.TreeMap
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class VideoPlayerViewModel(application: Application) : AndroidViewModel(application) {

    private val _state = MutableStateFlow(VideoPlayerState())
    val state: StateFlow<VideoPlayerState> = _state.asStateFlow()

    private val poseAnalyzer = OnDevicePoseAnalyzer()
    private val preProcessor = VideoPreProcessor(application, poseAnalyzer)
    private val historyStore = SwingHistoryStore(application)

    /** Sorted index for O(log n) nearest-skeleton lookups while scrubbing. */
    private var skeletonIndex = TreeMap<Long, SwingSkeleton>()

    /** Guard so the same video isn't saved twice if re-imported. */
    private var lastSavedSignature: String? = null

    private val player: ExoPlayer = ExoPlayer.Builder(application).build().apply {
        // Crucial for ultra-precise scrubbing: exact seeking rather than nearest keyframe
        setSeekParameters(SeekParameters.EXACT)

        addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _state.update { it.copy(isPlaying = isPlaying) }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    val dur = duration.coerceAtLeast(0)
                    val s = _state.value
                    var trimStart = s.trimStart
                    var trimEnd = s.trimEnd
                    var loop = s.isLoopEnabled

                    // First time the duration is known, size the swing window
                    // around the detected address -> impact phases.
                    if (dur > 0 && trimEnd == 0L) {
                        val report = s.aiReport
                        val address = report?.timingOf(SwingPhaseType.ADDRESS)?.atMs
                        val impact = report?.timingOf(SwingPhaseType.IMPACT)?.atMs
                        if (address != null && impact != null) {
                            trimStart = (address - 400).coerceAtLeast(0L)
                            trimEnd = (impact + 1200).coerceAtMost(dur)
                            loop = true
                            // Start playback right at the swing.
                            seekTo(trimStart)
                        }
                    }
                    _state.update {
                        it.copy(duration = dur, trimStart = trimStart, trimEnd = trimEnd, isLoopEnabled = loop)
                    }
                }
            }
        })
    }

    init {
        // ~60fps UI refresh: keeps position, loop and live metrics in sync.
        viewModelScope.launch {
            while (true) {
                val s = _state.value
                if (!s.isScrubbing) {
                    var pos = player.currentPosition
                    val duration = player.duration.coerceAtLeast(0)

                    // Enforce the swing-window loop.
                    if (s.isLoopEnabled && s.trimEnd > 0 && duration > 0 &&
                        pos >= s.trimEnd && player.isPlaying
                    ) {
                        player.seekTo(s.trimStart)
                        pos = s.trimStart
                    }

                    val skeleton = nearestSkeleton(pos, toleranceMs = SKELETON_TOLERANCE_MS)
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
                player.playbackParameters = PlaybackParameters(intent.speed)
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
                val pos = player.currentPosition
                val end = if (s.trimEnd > pos) s.trimEnd else s.duration
                _state.update { it.copy(trimStart = pos, trimEnd = end) }
            }

            VideoPlayerIntent.SetTrimEndAtPlayhead -> {
                val s = _state.value
                val pos = player.currentPosition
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

    private fun selectVideo(uri: android.net.Uri) {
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
        skeletonIndex = TreeMap()

        viewModelScope.launch {
            val result = preProcessor.processVideo(uri) { progress ->
                _state.update { it.copy(preProcessProgress = progress) }
            }

            withContext(Dispatchers.Main) {
                skeletonIndex = TreeMap(result.skeletons)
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

                player.setMediaItem(MediaItem.fromUri(uri))
                player.prepare()
                player.playWhenReady = true
            }
        }
    }

    /** Auto-saves every completed analysis to the Progress log (deduped per video+score). */
    private suspend fun saveToHistoryIfNew(
        uri: android.net.Uri,
        result: app.swingframe.domain.ai.PreProcessResult
    ): Boolean {
        if (!result.report.isValid) return false
        val label = uri.lastPathSegment ?: "Imported video"
        val addressMs = result.report.timingOf(SwingPhaseType.ADDRESS)?.atMs ?: 0L
        val signature = "$label|${result.report.score}|$addressMs"
        if (signature == lastSavedSignature) return false
        return try {
            val entry = SwingHistoryEntry(
                id = UUID.randomUUID().toString(),
                timestamp = System.currentTimeMillis(),
                videoLabel = label,
                addressMs = addressMs,
                report = result.report
            )
            historyStore.add(entry)
            lastSavedSignature = signature
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    private fun stepFrame(direction: Int) {
        player.pause()
        val stepMs = (1000f / _state.value.videoFps).toLong().coerceIn(16L, 66L)
        val dur = player.duration.coerceAtLeast(0L)
        var next = player.currentPosition + direction * stepMs
        if (dur > 0) next = next.coerceIn(0L, dur) else next = next.coerceAtLeast(0L)
        player.seekTo(next)
        _state.update { it.copy(currentPosition = next, isScrubbing = false) }
    }

    private fun nearestSkeleton(pos: Long, toleranceMs: Long): SwingSkeleton? {
        if (skeletonIndex.isEmpty()) return null
        val floor = skeletonIndex.floorEntry(pos)
        val ceil = skeletonIndex.ceilingEntry(pos)
        val best = when {
            floor == null -> ceil
            ceil == null -> floor
            pos - floor.key <= ceil.key - pos -> floor
            else -> ceil
        } ?: return null
        return if (kotlin.math.abs(best.key - pos) <= toleranceMs) best.value else null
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

    override fun onCleared() {
        super.onCleared()
        player.release()
    }

    companion object {
        /** Only show a skeleton when it belongs to (roughly) the visible frame. */
        const val SKELETON_TOLERANCE_MS = 80L
    }
}
