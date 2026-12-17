package app.swingframe.domain.history

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Tiny on-device persistence layer for analyzed swings.
 * Stores everything as JSON in the app's private files directory —
 * no cloud, no extra dependencies.
 */
class SwingHistoryStore(context: Context) {

    private val file = File(context.filesDir, FILE_NAME)

    suspend fun load(): List<SwingHistoryEntry> = withContext(Dispatchers.IO) {
        if (!file.exists()) return@withContext emptyList()
        try {
            SwingReportJson.listFromString(file.readText())
                .sortedByDescending { it.timestamp }
        } catch (e: Exception) {
            emptyList()
        }
    }

    suspend fun add(entry: SwingHistoryEntry): List<SwingHistoryEntry> =
        withContext(Dispatchers.IO) {
            val current = load().toMutableList()
            current.add(0, entry)
            persist(current)
            current
        }

    suspend fun delete(id: String): List<SwingHistoryEntry> = withContext(Dispatchers.IO) {
        val current = load().filterNot { it.id == id }
        persist(current)
        current
    }

    suspend fun clear(): List<SwingHistoryEntry> = withContext(Dispatchers.IO) {
        persist(emptyList())
        emptyList()
    }

    private fun persist(entries: List<SwingHistoryEntry>) {
        try {
            file.writeText(SwingReportJson.listToJson(entries))
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    companion object {
        private const val FILE_NAME = "swing_history.json"
    }
}
