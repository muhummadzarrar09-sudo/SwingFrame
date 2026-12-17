package app.swingframe.presentation.video

import app.swingframe.domain.ai.SwingPhaseType
import app.swingframe.domain.ai.SwingReport
import app.swingframe.domain.ai.SwingSkeleton

// Pure data definitions — decoupled from Android and Compose.

data class VideoPlayerState(
    val videoUri: String? = null,       // platform-resolved string URI (was android.net.Uri)
    val isPlaying: Boolean = false,
    val currentPosition: Long = 0L,
    val duration: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val isScrubbing: Boolean = false,

    // AI pre-processing state
    val isPreProcessing: Boolean = false,
    val preProcessProgress: Float = 0f,
    val isAiEnabled: Boolean = false,
    val cachedSkeletons: Map<Long, SwingSkeleton> = emptyMap(),
    val aiReport: SwingReport? = null,
    val isReportOpen: Boolean = false,

    // Video geometry / timing (used for correct overlay mapping & frame steps)
    val videoAspect: Float = 0f,
    val videoFps: Float = 30f,

    // Swing window (auto-set from the detected phases)
    val trimStart: Long = 0L,
    val trimEnd: Long = 0L,
    val isLoopEnabled: Boolean = false,

    // Overlay toggles
    val showHandTrail: Boolean = true,
    val showSwingPlane: Boolean = true,

    // Live read-outs while scrubbing / playing
    val currentSkeleton: SwingSkeleton? = null,
    val livePhase: SwingPhaseType? = null,
    val liveSpineAngle: Float? = null,

    // History
    val isSavedToHistory: Boolean = false
)

sealed interface VideoPlayerIntent {
    data class SelectVideo(val uri: String) : VideoPlayerIntent
    object TogglePlayPause : VideoPlayerIntent
    object PausePlayback : VideoPlayerIntent
    data class SeekTo(val position: Long) : VideoPlayerIntent
    object ScrubEnd : VideoPlayerIntent
    data class SetPlaybackSpeed(val speed: Float) : VideoPlayerIntent
    object NextFrame : VideoPlayerIntent
    object PreviousFrame : VideoPlayerIntent

    // AI / report
    object ToggleAi : VideoPlayerIntent
    object ToggleReport : VideoPlayerIntent

    // Swing window controls
    object ToggleLoop : VideoPlayerIntent
    object SetTrimStartAtPlayhead : VideoPlayerIntent
    object SetTrimEndAtPlayhead : VideoPlayerIntent
    object ReplaySwing : VideoPlayerIntent
    data class JumpToPhase(val phase: SwingPhaseType) : VideoPlayerIntent

    /** Silent seek (pauses, does NOT enter scrub mode) — used by chips & window controls. */
    data class JumpTo(val position: Long) : VideoPlayerIntent

    // Overlay toggles
    object ToggleHandTrail : VideoPlayerIntent
    object ToggleSwingPlane : VideoPlayerIntent
}
