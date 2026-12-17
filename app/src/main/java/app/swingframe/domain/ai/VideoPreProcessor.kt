package app.swingframe.domain.ai

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** Everything the UI needs after a video has been analyzed. */
data class PreProcessResult(
    val skeletons: Map<Long, SwingSkeleton>,
    val report: SwingReport,
    val fps: Float,
    val aspectRatio: Float
)

/**
 * Scans a video for the swing, caches skeletons for scrubbing, and runs
 * the analysis engine.
 *
 * Two passes keeps long clips usable:
 *  1. COARSE — pose at ~150ms intervals on downscaled frames to locate the
 *     swing window (address -> impact + padding).
 *  2. FINE   — full-rate pose only inside that window (plus padding), on
 *     frames downscaled to 720px max dimension.
 *
 * Falls back to a bounded full-video scan when the swing can't be located.
 */
class VideoPreProcessor(
    private val context: Context,
    private val poseAnalyzer: OnDevicePoseAnalyzer,
    private val swingAnalyzer: SwingAnalyzer = SwingAnalyzer()
) {

    suspend fun processVideo(
        uri: Uri,
        onProgress: (Float) -> Unit
    ): PreProcessResult = withContext(Dispatchers.Default) {
        val retriever = MediaMetadataRetriever()
        var fps = 30f
        var aspect = 1f

        try {
            retriever.setDataSource(context, uri)

            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L

            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull() ?: 0
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull() ?: 0
            if (width > 0 && height > 0) aspect = width.toFloat() / height.toFloat()

            val reportedFps = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)
                ?.toFloatOrNull()
            if (reportedFps != null && reportedFps in 8f..240f) fps = reportedFps

            if (durationMs <= 0L) {
                return@withContext PreProcessResult(
                    emptyMap(), swingAnalyzer.incompleteReport(), fps, aspect
                )
            }

            // Ideal per-frame step for playback-accurate frame stepping.
            val fpsStepMs = (1000f / fps).roundToLong().coerceIn(16L, 66L)

            // ---- PASS 1: coarse scan to locate the swing ----
            val coarseStepMs = max(150L, durationMs / 1200L)
            val coarse = LinkedHashMap<Long, SwingSkeleton>()
            val coarseCount = (durationMs / coarseStepMs).toInt()
            for (i in 0..coarseCount) {
                val t = i * coarseStepMs
                val sk = extractSkeleton(retriever, t, maxDim = 384)
                if (sk != null) coarse[t] = sk
                onProgress(0.30f * (i + 1) / (coarseCount + 1))
            }

            // ---- Determine the window for the fine pass ----
            val window = swingAnalyzer.estimateSwingWindow(coarse)
            val fineStart: Long
            val fineEnd: Long
            var fineStepMs = fpsStepMs
            if (window != null) {
                fineStart = window.first
                fineEnd = window.last
            } else {
                // Swing not located: scan the whole clip with a bounded sample count.
                fineStart = 0L
                fineEnd = durationMs
                fineStepMs = max(fpsStepMs, durationMs / 2400L)
            }

            // ---- PASS 2: fine scan of the swing window ----
            val fine = LinkedHashMap<Long, SwingSkeleton>()
            var t = fineStart
            val fineTotal = ((fineEnd - fineStart) / fineStepMs).toInt() + 1
            var i = 0
            while (t <= fineEnd) {
                val sk = extractSkeleton(retriever, t, maxDim = 720)
                if (sk != null) fine[t] = sk
                i++
                onProgress(0.30f + 0.65f * i / fineTotal)
                t += fineStepMs
            }

            val report = swingAnalyzer.analyzeSwing(fine, aspect)
            onProgress(1f)
            PreProcessResult(fine, report, fps, aspect)

        } catch (e: Exception) {
            e.printStackTrace()
            onProgress(1f)
            PreProcessResult(emptyMap(), swingAnalyzer.incompleteReport(), fps, aspect)
        } finally {
            try {
                retriever.release()
            } catch (e: Exception) {
                // ignore
            }
        }
    }

    /** Grabs one exact frame, downscales it for ML Kit, runs pose, and recycles the bitmaps. */
    private suspend fun extractSkeleton(
        retriever: MediaMetadataRetriever,
        timeMs: Long,
        maxDim: Int
    ): SwingSkeleton? {
        // OPTION_CLOSEST guarantees the exact frame instead of the nearest keyframe.
        val frame = retriever.getFrameAtTime(timeMs * 1000, MediaMetadataRetriever.OPTION_CLOSEST)
            ?: return null
        val input = scaleForPose(frame, maxDim)
        return try {
            poseAnalyzer.analyzeFrame(input)
        } finally {
            if (input !== frame) input.recycle()
            frame.recycle()
        }
    }

    private fun scaleForPose(src: Bitmap, maxDim: Int): Bitmap {
        val longest = max(src.width, src.height)
        if (longest <= maxDim || longest == 0) return src
        val scale = maxDim.toFloat() / longest
        val w = max(1, (src.width * scale).roundToInt())
        val h = max(1, (src.height * scale).roundToInt())
        return Bitmap.createScaledBitmap(src, w, h, true)
    }
}
