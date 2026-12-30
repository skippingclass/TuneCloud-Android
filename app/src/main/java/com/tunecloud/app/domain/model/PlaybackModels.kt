package com.tunecloud.app.domain.model

data class LyricLine(
    val startMs: Long,
    val text: String,
)

sealed interface Lyrics {
    data class Synced(
        val lines: List<LyricLine>,
        val source: String? = null,
    ) : Lyrics

    data class Plain(
        val text: String,
        val source: String? = null,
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
