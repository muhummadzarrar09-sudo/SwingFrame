package app.swingframe.domain.history

import app.swingframe.domain.ai.CategoryScore
import app.swingframe.domain.ai.FlawSeverity
import app.swingframe.domain.ai.PhaseTiming
import app.swingframe.domain.ai.ScoreCategory
import app.swingframe.domain.ai.SwingFlaw
import app.swingframe.domain.ai.SwingMetrics
import app.swingframe.domain.ai.SwingPhaseType
import app.swingframe.domain.ai.SwingReport
import org.json.JSONArray
import org.json.JSONObject

/**
 * Manual JSON codec for history entries (org.json ships with Android,
 * so no serialization dependency is needed).
 */
object SwingReportJson {

    // ------------------------------------------------------------------
    // Encoding
    // ------------------------------------------------------------------

    fun listToJson(entries: List<SwingHistoryEntry>): String {
        val array = JSONArray()
        entries.forEach { array.put(entryToJson(it)) }
        return array.toString()
    }

    private fun entryToJson(entry: SwingHistoryEntry): JSONObject = JSONObject().apply {
        put("id", entry.id)
        put("timestamp", entry.timestamp)
        put("videoLabel", entry.videoLabel)
        put("addressMs", entry.addressMs)
        put("report", reportToJson(entry.report))
    }

    private fun reportToJson(report: SwingReport): JSONObject = JSONObject().apply {
        put("score", report.score)
        put("isValid", report.isValid)

        val phases = JSONArray()
        report.phaseTimings.forEach { p ->
            phases.put(JSONObject().apply {
                put("phase", p.phase.name)
                put("atMs", p.atMs)
            })
        }
        put("phaseTimings", phases)

        put("metrics", metricsToJson(report.metrics))

        val categories = JSONArray()
        report.categoryScores.forEach { c ->
            categories.put(JSONObject().apply {
                put("category", c.category.name)
                put("score", c.score)
                put("label", c.label)
                put("detail", c.detail)
            })
        }
        put("categoryScores", categories)

        val flaws = JSONArray()
        report.flaws.forEach { f ->
            flaws.put(JSONObject().apply {
                put("name", f.name)
                put("description", f.description)
                put("severity", f.severity.name)
            })
        }
        put("flaws", flaws)
    }

    private fun metricsToJson(m: SwingMetrics): JSONObject = JSONObject().apply {
        putOptFloat("spineAddressDeg", m.spineAddressDeg)
        putOptFloat("spineImpactDeg", m.spineImpactDeg)
        putOptFloat("spineChangeDeg", m.spineChangeDeg)
        putOptFloat("shoulderTurnDeg", m.shoulderTurnDeg)
        putOptFloat("hipTurnDeg", m.hipTurnDeg)
        putOptFloat("xFactorDeg", m.xFactorDeg)
        putOptFloat("swayShoulderWidths", m.swayShoulderWidths)
        putOptFloat("headShiftShoulderWidths", m.headShiftShoulderWidths)
        putOptFloat("headDropShoulderWidths", m.headDropShoulderWidths)
        putOptFloat("leadElbowTopDeg", m.leadElbowTopDeg)
        putOptFloat("handPathAngleDeg", m.handPathAngleDeg)
        putOptFloat("tempoRatio", m.tempoRatio)
        putOptLong("backswingMs", m.backswingMs)
        putOptLong("downswingMs", m.downswingMs)
    }

    private fun JSONObject.putOptFloat(key: String, value: Float?) {
        if (value != null) put(key, value.toDouble()) else put(key, JSONObject.NULL)
    }

    private fun JSONObject.putOptLong(key: String, value: Long?) {
        if (value != null) put(key, value) else put(key, JSONObject.NULL)
    }

    // ------------------------------------------------------------------
    // Decoding
    // ------------------------------------------------------------------

    fun listFromString(json: String?): List<SwingHistoryEntry> {
        if (json.isNullOrBlank()) return emptyList()
        return try {
            val array = JSONArray(json)
            (0 until array.length()).mapNotNull { i ->
                runCatching { entryFromJson(array.getJSONObject(i)) }.getOrNull()
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun entryFromJson(o: JSONObject): SwingHistoryEntry? {
        val reportObj = o.optJSONObject("report") ?: return null
        val report = reportFromJson(reportObj) ?: return null
        return SwingHistoryEntry(
            id = o.optString("id", java.util.UUID.randomUUID().toString()),
            timestamp = o.optLong("timestamp", 0L),
            videoLabel = o.optString("videoLabel", "Video"),
            addressMs = o.optLong("addressMs", 0L),
            report = report
        )
    }

    private fun reportFromJson(o: JSONObject): SwingReport? {
        val phases = mutableListOf<PhaseTiming>()
        val phasesArr = o.optJSONArray("phaseTimings")
        if (phasesArr != null) {
            for (i in 0 until phasesArr.length()) {
                val p = phasesArr.optJSONObject(i) ?: continue
                val name = p.optString("phase")
                val phase = runCatching { SwingPhaseType.valueOf(name) }.getOrNull() ?: continue
                phases += PhaseTiming(phase, p.optLong("atMs", 0L))
            }
        }

        val categories = mutableListOf<CategoryScore>()
        val catArr = o.optJSONArray("categoryScores")
        if (catArr != null) {
            for (i in 0 until catArr.length()) {
                val c = catArr.optJSONObject(i) ?: continue
                val name = c.optString("category")
                val category = runCatching { ScoreCategory.valueOf(name) }.getOrNull() ?: continue
                categories += CategoryScore(
                    category = category,
                    score = c.optInt("score", 0),
                    label = c.optString("label", ""),
                    detail = c.optString("detail", "")
                )
            }
        }

        val flaws = mutableListOf<SwingFlaw>()
        val flawArr = o.optJSONArray("flaws")
        if (flawArr != null) {
            for (i in 0 until flawArr.length()) {
                val f = flawArr.optJSONObject(i) ?: continue
                val severity = runCatching {
                    FlawSeverity.valueOf(f.optString("severity", "INFO"))
                }.getOrNull() ?: FlawSeverity.INFO
                flaws += SwingFlaw(
                    name = f.optString("name", ""),
                    description = f.optString("description", ""),
                    severity = severity
                )
            }
        }

        val metricsObj = o.optJSONObject("metrics") ?: JSONObject()

        return SwingReport(
            score = o.optInt("score", 0),
            isValid = o.optBoolean("isValid", true),
            phaseTimings = phases,
            metrics = SwingMetrics(
                spineAddressDeg = metricsObj.optFloatOrNull("spineAddressDeg"),
                spineImpactDeg = metricsObj.optFloatOrNull("spineImpactDeg"),
                spineChangeDeg = metricsObj.optFloatOrNull("spineChangeDeg"),
                shoulderTurnDeg = metricsObj.optFloatOrNull("shoulderTurnDeg"),
                hipTurnDeg = metricsObj.optFloatOrNull("hipTurnDeg"),
                xFactorDeg = metricsObj.optFloatOrNull("xFactorDeg"),
                swayShoulderWidths = metricsObj.optFloatOrNull("swayShoulderWidths"),
                headShiftShoulderWidths = metricsObj.optFloatOrNull("headShiftShoulderWidths"),
                headDropShoulderWidths = metricsObj.optFloatOrNull("headDropShoulderWidths"),
                leadElbowTopDeg = metricsObj.optFloatOrNull("leadElbowTopDeg"),
                handPathAngleDeg = metricsObj.optFloatOrNull("handPathAngleDeg"),
                tempoRatio = metricsObj.optFloatOrNull("tempoRatio"),
                backswingMs = metricsObj.optLongOrNull("backswingMs"),
                downswingMs = metricsObj.optLongOrNull("downswingMs")
            ),
            categoryScores = categories,
            flaws = flaws
        )
    }

    private fun JSONObject.optFloatOrNull(key: String): Float? =
        if (has(key) && !isNull(key)) optDouble(key).toFloat() else null

    private fun JSONObject.optLongOrNull(key: String): Long? =
        if (has(key) && !isNull(key)) optLong(key) else null
}
