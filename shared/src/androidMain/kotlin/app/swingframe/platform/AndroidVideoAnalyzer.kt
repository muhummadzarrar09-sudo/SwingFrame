package app.swingframe.platform

import android.net.Uri
import app.swingframe.domain.ai.OnDevicePoseAnalyzer
import app.swingframe.domain.ai.PreProcessResult
import app.swingframe.domain.ai.VideoPreProcessor

/**
 * Android implementation of the analysis seam: two-pass MediaMetadataRetriever
 * frame scan + ML Kit pose detection, analyzed by the shared SwingAnalyzer.
 */
class AndroidVideoAnalyzer : PlatformVideoAnalyzer {

    private val preProcessor by lazy {
        VideoPreProcessor(
            context = AndroidContextHolder.require(),
            poseAnalyzer = OnDevicePoseAnalyzer()
        )
    }

    override suspend fun processVideo(
        uri: String,
        onProgress: (Float) -> Unit
    ): PreProcessResult = preProcessor.processVideo(Uri.parse(uri), onProgress)
}

actual fun createPlatformVideoAnalyzer(): PlatformVideoAnalyzer = AndroidVideoAnalyzer()
