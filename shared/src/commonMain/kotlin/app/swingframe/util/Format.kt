package app.swingframe.util

import kotlinx.datetime.toLocalDateTime

/**
 * Locale-free formatting helpers for common code.
 * Replaces java String.format / SimpleDateFormat usage.
 */

private fun pad2(n: Long): String = if (n < 10) "0$n" else n.toString()

private fun pow10(n: Int): Long {
    var r = 1L
    repeat(n) { r *= 10 }
    return r
}

/** "MM:SS.CC" with zero-padded minutes — video time readout (screen). */
fun formatTimePadded(ms: Long): String {
    val clamped = ms.coerceAtLeast(0)
    val minutes = clamped / 60_000
    val seconds = (clamped / 1000) % 60
    val centis = (clamped % 1000) / 10
    return "${pad2(minutes)}:${pad2(seconds)}.${pad2(centis)}"
}

/** "M:SS.CC" — timeline & report readouts. */
fun formatTimeLoose(ms: Long): String {
    val clamped = ms.coerceAtLeast(0)
    val minutes = clamped / 60_000
    val seconds = (clamped / 1000) % 60
    val centis = (clamped % 1000) / 10
    return "$minutes:${pad2(seconds)}.${pad2(centis)}"
}

/**
 * Fixed-notation decimal with half-up rounding — locale-free replacement
 * for String.format("%.1f" / "%.2f" / "%+.0f", value).
 */
fun formatDecimal(value: Float, fractionDigits: Int, signed: Boolean = false): String {
    val factor = pow10(fractionDigits)
    val scaled = value.toDouble() * factor
    // HALF_UP (away from zero), matching java.util.Formatter behavior.
    val rounded = if (scaled >= 0.0) kotlin.math.floor(scaled + 0.5)
                  else kotlin.math.ceil(scaled - 0.5)
    val n = rounded.toLong()
    val negative = n < 0
    val digits = kotlin.math.abs(n)
    val intPart = digits / factor
    val fracPart = digits % factor

    val sb = StringBuilder()
    when {
        negative -> sb.append('-')
        signed -> sb.append('+')
    }
    sb.append(intPart)
    if (fractionDigits > 0) {
        sb.append('.')
        var frac = fracPart.toString()
        while (frac.length < fractionDigits) frac = "0$frac"
        sb.append(frac)
    }
    return sb.toString()
}

private val SHORT_MONTHS =
    arrayOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

/**
 * "MMM d, yyyy · h:mm a" — history card date (kotlinx-datetime, common).
 */
fun formatHistoryDate(timestampMs: Long): String {
    val local = kotlinx.datetime.Instant
        .fromEpochMilliseconds(timestampMs)
        .toLocalDateTime(kotlinx.datetime.TimeZone.currentSystemDefault())
    val hour12 = when {
        local.hour == 0 -> 12
        local.hour > 12 -> local.hour - 12
        else -> local.hour
    }
    val ampm = if (local.hour < 12) "AM" else "PM"
    return "${SHORT_MONTHS[local.monthNumber - 1]} ${local.dayOfMonth}, ${local.year}" +
        " · $hour12:${pad2(local.minute.toLong())} $ampm"
}
