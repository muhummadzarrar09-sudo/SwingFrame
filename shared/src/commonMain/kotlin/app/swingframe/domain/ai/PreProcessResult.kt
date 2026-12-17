package app.swingframe.domain.ai

/**
 * Everything the UI needs after a video has been analyzed.
 * Pure data — produced by the platform video analyzer (androidMain today).
 */
data class PreProcessResult(
    val skeletons: Map<Long, SwingSkeleton>,
    val report: SwingReport,
    val fps: Float,
    val aspectRatio: Float
)
