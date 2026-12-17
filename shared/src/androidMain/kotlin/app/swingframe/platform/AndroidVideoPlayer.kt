package app.swingframe.platform

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters

/**
 * ExoPlayer-backed implementation of the multiplatform player seam.
 * Exposes the underlying ExoPlayer for the AndroidView-based surface.
 */
class AndroidVideoPlayer(context: Context) : PlatformVideoPlayer {

    override var onReady: (() -> Unit)? = null

    override var onIsPlayingChanged: ((Boolean) -> Unit)? = null

    val exoPlayer: ExoPlayer = ExoPlayer.Builder(context).build().apply {
        // Crucial for ultra-precise scrubbing: exact seeking rather than nearest keyframe
        setSeekParameters(SeekParameters.EXACT)
        addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    onReady?.invoke()
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                onIsPlayingChanged?.invoke(isPlaying)
            }
        })
    }

    override val isPlaying: Boolean
        get() = exoPlayer.isPlaying

    override val currentPositionMs: Long
        get() = exoPlayer.currentPosition

    override val durationMs: Long
        get() = exoPlayer.duration.coerceAtLeast(0)

    override fun prepare(uri: String, autoPlay: Boolean) {
        exoPlayer.setMediaItem(MediaItem.fromUri(uri))
        exoPlayer.prepare()
        exoPlayer.playWhenReady = autoPlay
    }

    override fun play() {
        exoPlayer.play()
    }

    override fun pause() {
        exoPlayer.pause()
    }

    override fun seekTo(positionMs: Long) {
        exoPlayer.seekTo(positionMs.coerceAtLeast(0))
    }

    override fun setSpeed(speed: Float) {
        exoPlayer.playbackParameters = PlaybackParameters(speed)
    }

    override fun release() {
        exoPlayer.release()
    }
}

actual fun createPlatformVideoPlayer(): PlatformVideoPlayer =
    AndroidVideoPlayer(AndroidContextHolder.require())
