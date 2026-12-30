package com.tunecloud.app.data.api

import com.tunecloud.app.domain.model.LyricLine
import com.tunecloud.app.domain.model.Lyrics

object LrcParser {
    private val timeTagRegex = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")
    private val offsetRegex = Regex("""^\[offset:([+-]?\d+)]$""", RegexOption.IGNORE_CASE)
    private val metadataTagRegex = Regex("""^\[[a-zA-Z]+:.*]$""")

    fun parse(rawText: String?, source: String? = null): Lyrics {
        if (rawText.isNullOrBlank()) return Lyrics.Empty
        val cleaned = rawText.removePrefix("\uFEFF")
        val rawLines = cleaned.lines()

        var offsetMs = 0L
        val syncedLines = mutableListOf<LyricLine>()

        for (raw in rawLines) {
            val line = raw.trim()
            if (line.isEmpty()) continue

            offsetRegex.matchEntire(line)?.let { match ->
                offsetMs = match.groupValues[1].toLongOrNull() ?: 0L
                continue
            }

            val matches = timeTagRegex.findAll(line).toList()
            if (matches.isEmpty()) {
                continue
            }

            val text = line.replace(timeTagRegex, "").trim()
            for (match in matches) {
                val minutes = match.groupValues[1].toLongOrNull() ?: continue
                val seconds = match.groupValues[2].toLongOrNull() ?: continue
                val fracRaw = match.groupValues[3]
                val millis = when (fracRaw.length) {
                    0 -> 0L
                    1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                    2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                    else -> fracRaw.take(3).toLongOrNull() ?: 0L
                }
                val startMs = (minutes * 60_000L + seconds * 1_000L + millis + offsetMs).coerceAtLeast(0L)
                syncedLines.add(LyricLine(startMs = startMs, text = text))
            }
        }

        if (syncedLines.isNotEmpty()) {
            return Lyrics.Synced(
                lines = syncedLines.sortedBy { it.startMs },
                source = source,
            )
        }

        val plainText = rawLines
            .filterNot { metadataTagRegex.matches(it.trim()) }
            .joinToString("\n")
            .trim()
        return if (plainText.isNotBlank()) {
            Lyrics.Plain(text = plainText, source = source)
        } else {
            Lyrics.Empty
        }
    }
}
