package com.tunecloud.app.data.api

import com.tunecloud.app.domain.model.LyricLine
import com.tunecloud.app.domain.model.LyricSyllable
import com.tunecloud.app.domain.model.Lyrics
import com.tunecloud.app.domain.model.LyricsAttribution

object LrcParser {
    private val timeTagRegex = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")
    private val wordTagRegex = Regex("""<(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?>""")
    private val offsetRegex = Regex("""^\[offset:\s*([+-]?\d+)\s*]$""", RegexOption.IGNORE_CASE)
    private val metadataTagRegex = Regex("""^\[[a-zA-Z]+:.*]$""")

    fun parse(
        rawText: String?,
        source: String? = null,
        attribution: LyricsAttribution? = null,
    ): Lyrics {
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
            if (matches.isEmpty()) continue

            val bodyRaw = line.replace(timeTagRegex, "").trim()
            val hasWordTags = wordTagRegex.containsMatchIn(bodyRaw)

            for (match in matches) {
                val startMs = parseStamp(match, offsetMs) ?: continue
                if (hasWordTags) {
                    val (plainLine, syllables, explicitEndMs) = parseEnhancedBody(bodyRaw, startMs, offsetMs)
                    syncedLines.add(
                        LyricLine(
                            startMs = startMs,
                            endMs = explicitEndMs,
                            text = plainLine,
                            syllables = syllables,
                        )
                    )
                } else {
                    syncedLines.add(LyricLine(startMs = startMs, text = bodyRaw))
                }
            }
        }

        if (syncedLines.isNotEmpty()) {
            val sorted = syncedLines.sortedBy { it.startMs }
            val finalized = sorted.mapIndexed { idx, line ->
                val nextStart = sorted.getOrNull(idx + 1)?.startMs
                val effectiveEnd = line.endMs ?: nextStart
                val patchedSyllables = if (line.syllables.isNotEmpty()) {
                    line.syllables.mapIndexed { sIdx, syl ->
                        if (sIdx == line.syllables.lastIndex && syl.endMs == syl.startMs) {
                            val resolvedEnd = effectiveEnd?.coerceAtLeast(syl.startMs + 120L)
                                ?: (syl.startMs + 280L)
                            syl.copy(endMs = resolvedEnd)
                        } else {
                            syl
                        }
                    }
                } else {
                    line.syllables
                }
                line.copy(endMs = effectiveEnd, syllables = patchedSyllables)
            }
            return Lyrics.Synced(
                lines = finalized,
                source = source,
                attribution = attribution,
            )
        }

        val plainText = rawLines
            .filterNot { metadataTagRegex.matches(it.trim()) }
            .joinToString("\n")
            .trim()
        return if (plainText.isNotBlank()) {
            Lyrics.Plain(text = plainText, source = source, attribution = attribution)
        } else {
            Lyrics.Empty
        }
    }

    private data class EnhancedBodyResult(
        val text: String,
        val syllables: List<LyricSyllable>,
        val explicitEndMs: Long?,
    )

    private fun parseEnhancedBody(
        body: String,
        lineStartMs: Long,
        offsetMs: Long,
    ): EnhancedBodyResult {
        val matches = wordTagRegex.findAll(body).toList()
        if (matches.isEmpty()) {
            return EnhancedBodyResult(body, emptyList(), null)
        }

        data class RawPiece(val text: String, val startMs: Long)
        val pieces = mutableListOf<RawPiece>()
        var cursor = 0
        var currentStart = lineStartMs
        var explicitEnd: Long? = null

        for (m in matches) {
            val before = body.substring(cursor, m.range.first)
            if (before.isNotEmpty()) {
                pieces += RawPiece(before, currentStart)
            }
            parseStamp(m, offsetMs)?.let { currentStart = it }
            cursor = m.range.last + 1
        }
        val tail = body.substring(cursor)
        if (tail.isNotBlank()) {
            pieces += RawPiece(tail, currentStart)
        } else if (currentStart > lineStartMs) {
            explicitEnd = currentStart
        }

        val sb = StringBuilder()
        val syllables = mutableListOf<LyricSyllable>()
        for (i in pieces.indices) {
            val piece = pieces[i]
            val nextStart = pieces.getOrNull(i + 1)?.startMs ?: explicitEnd
            // Leave trailing word without an explicit end tag as `endMs == startMs` so parse() extends it to nextLine.startMs
            val pieceEnd = if (nextStart != null) {
                maxOf(piece.startMs + 80L, nextStart)
            } else {
                piece.startMs
            }

            val trimmedLead = if (sb.isEmpty()) piece.text.trimStart() else piece.text
            if (trimmedLead.isEmpty()) continue
            val startIdx = sb.length
            sb.append(trimmedLead)
            val endIdx = sb.length
            if (trimmedLead.isNotBlank()) {
                syllables += LyricSyllable(
                    startIndex = startIdx,
                    endIndex = endIdx,
                    startMs = piece.startMs,
                    endMs = pieceEnd,
                )
            }
        }

        val finalText = sb.toString().trimEnd()
        val clampedSyllables = syllables.mapNotNull { syl ->
            val e = syl.endIndex.coerceAtMost(finalText.length)
            val s = syl.startIndex.coerceAtMost(e)
            if (e > s) syl.copy(startIndex = s, endIndex = e) else null
        }

        return EnhancedBodyResult(
            text = finalText,
            syllables = clampedSyllables,
            explicitEndMs = explicitEnd,
        )
    }

    private fun parseStamp(match: MatchResult, offsetMs: Long): Long? {
        val minutes = match.groupValues[1].toLongOrNull() ?: return null
        val seconds = match.groupValues[2].toLongOrNull() ?: return null
        val fracRaw = match.groupValues[3]
        val millis = when (fracRaw.length) {
            0 -> 0L
            1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
            2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
            else -> fracRaw.take(3).toLongOrNull() ?: 0L
        }
        return (minutes * 60_000L + seconds * 1_000L + millis + offsetMs).coerceAtLeast(0L)
    }
}
