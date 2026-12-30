package com.tunecloud.app.domain.model

data class LyricSyllable(
    val startIndex: Int,
    val endIndex: Int,
    val startMs: Long,
    val endMs: Long,
)

data class LyricLine(
    val startMs: Long,
    val endMs: Long? = null,
    val text: String,
    val syllables: List<LyricSyllable> = emptyList(),
    val backgroundVocals: List<LyricLine> = emptyList(),
)

data class LyricsContributor(
    val username: String,
    val url: String? = null,
)

data class LyricsAttribution(
    val provider: String? = null,
    val source: String? = null,
    val songWriters: List<String> = emptyList(),
    val uploader: LyricsContributor? = null,
    val maker: LyricsContributor? = null,
)

sealed interface Lyrics {
    data class Synced(
        val lines: List<LyricLine>,
        val source: String? = null,
        val attribution: LyricsAttribution? = null,
    ) : Lyrics

    data class Plain(
        val text: String,
        val source: String? = null,
        val attribution: LyricsAttribution? = null,
    ) : Lyrics

    data object Empty : Lyrics
}

data class RemotePlayQueue(
    val songs: List<Song>,
    val currentSongId: String?,
    val positionMs: Long,
)

data class ScanStatus(
    val scanning: Boolean,
    val count: Int = 0,
)
