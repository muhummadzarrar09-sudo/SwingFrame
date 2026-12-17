package app.swingframe.platform

import app.swingframe.domain.ai.PreProcessResult

/**
 * Multiplatform seam over the frame-scan + pose-analysis pipeline
 * (MediaMetadataRetriever + ML Kit on Android).
 */
interface PlatformVideoAnalyzer {
    suspend fun processVideo(uri: String, onProgress: (Float) -> Unit): PreProcessResult
}

expect fun createPlatformVideoAnalyzer(): PlatformVideoAnalyzer
