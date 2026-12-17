package app.swingframe.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Multiplatform seam over the platform video player
 * (ExoPlayer on Android, AVPlayer/desktop player in the future).
 */
interface PlatformVideoPlayer {
    /** Invoked once when the player reaches STATE_READY with a known duration. */
    var onReady: (() -> Unit)?

    /** Invoked whenever the playing state flips (ExoPlayer onIsPlayingChanged). */
    var onIsPlayingChanged: ((Boolean) -> Unit)?

    val isPlaying: Boolean
    val currentPositionMs: Long
    val durationMs: Long

    fun prepare(uri: String, autoPlay: Boolean)
    fun play()
    fun pause()
    fun seekTo(positionMs: Long)
    fun setSpeed(speed: Float)
    fun release()
}

expect fun createPlatformVideoPlayer(): PlatformVideoPlayer

/** Renders the platform player surface (AndroidView(PlayerView) on Android). */
@Composable
expect fun VideoPlayerSurface(player: PlatformVideoPlayer, modifier: Modifier = Modifier)
