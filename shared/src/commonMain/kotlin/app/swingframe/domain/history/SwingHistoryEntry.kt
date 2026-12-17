package app.swingframe.domain.history

import app.swingframe.domain.ai.SwingReport

/** One analyzed swing persisted on-device for the Progress screen. */
data class SwingHistoryEntry(
    val id: String,
    val timestamp: Long,
    val videoLabel: String,
    val addressMs: Long,
    val report: SwingReport
)
