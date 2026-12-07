package de.kanonenwiese.brot.plan

/**
 * Durations as people type them: "45" (minutes), "1:30", "1h30", "1 h 30 min", "2h", "1,5h".
 * Returns minutes, or null if the text is not a duration.
 */
fun parseDuration(text: String): Int? {
    val t = text.trim().lowercase().replace(" ", "")
    if (t.isEmpty()) return null
    Regex("""^(\d+)$""").matchEntire(t)?.let { return it.groupValues[1].toInt() }
    Regex("""^(\d+):([0-5]?\d)$""").matchEntire(t)?.let { return it.groupValues[1].toInt() * 60 + it.groupValues[2].toInt() }
    Regex("""^(\d+(?:[.,]\d+)?)(h|std|stunden?)$""").matchEntire(t)?.let {
        return Math.round(it.groupValues[1].replace(',', '.').toDouble() * 60).toInt()
    }
    Regex("""^(\d+)(?:h|std)(\d+)(?:m|min)?$""").matchEntire(t)?.let { return it.groupValues[1].toInt() * 60 + it.groupValues[2].toInt() }
    Regex("""^(\d+)(?:m|min|minuten?)$""").matchEntire(t)?.let { return it.groupValues[1].toInt() }
    return null
}

/** 45 → "45 min", 90 → "1 h 30", 120 → "2 h". */
fun formatDuration(minutes: Int): String {
    val h = minutes / 60
    val m = minutes % 60
    return when {
        h == 0 -> "$m min"
        m == 0 -> "$h h"
        else -> "$h h %02d".format(m)
    }
}

/** For input fields: 45 → "45", 90 → "1:30". */
fun editDuration(minutes: Int): String = if (minutes < 60) "$minutes" else "%d:%02d".format(minutes / 60, minutes % 60)
