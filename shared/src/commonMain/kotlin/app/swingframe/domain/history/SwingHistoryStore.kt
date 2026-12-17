package app.swingframe.domain.history

import app.swingframe.data.db.SwingHistoryQueries
import app.swingframe.domain.ai.SwingReport
import app.swingframe.platform.createSwingDatabase
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/**
 * SQLDelight-backed swing history store (replaces the old org.json +
 * file-based persistence). Public API is unchanged: load / add / delete /
 * clear, each returning the updated list (newest first).
 */
class SwingHistoryStore(
    private val queries: SwingHistoryQueries = createSwingDatabase().swingHistoryQueries,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default
) {

    /** kotlinx.serialization codec — replaces SwingReportJson / org.json. */
    private val json = Json {
        ignoreUnknownKeys = true // tolerate older/newer schema shapes
        encodeDefaults = true    // keep stable stored payloads
    }

    suspend fun load(): List<SwingHistoryEntry> = withContext(dispatcher) {
        loadInternal()
    }

    suspend fun add(entry: SwingHistoryEntry): List<SwingHistoryEntry> =
        withContext(dispatcher) {
            queries.insert(
                id = entry.id,
                timestamp = entry.timestamp,
                videoLabel = entry.videoLabel,
                addressMs = entry.addressMs,
                reportJson = json.encodeToString(SwingReport.serializer(), entry.report)
            )
            loadInternal()
        }

    suspend fun delete(id: String): List<SwingHistoryEntry> = withContext(dispatcher) {
        queries.deleteById(id)
        loadInternal()
    }

    suspend fun clear(): List<SwingHistoryEntry> = withContext(dispatcher) {
        queries.clear()
        emptyList()
    }

    /** Newest first (selectAll is ordered by timestamp DESC). */
    private fun loadInternal(): List<SwingHistoryEntry> =
        queries.selectAll().executeAsList().mapNotNull { row ->
            try {
                SwingHistoryEntry(
                    id = row.id,
                    timestamp = row.timestamp,
                    videoLabel = row.videoLabel,
                    addressMs = row.addressMs,
                    report = json.decodeFromString(SwingReport.serializer(), row.reportJson)
                )
            } catch (_: Exception) {
                null // skip corrupted rows rather than failing the screen
            }
        }
}
