package com.tunecloud.app.player

/**
 * Thread-safe scrobble state tracker following Last.fm / OpenSubsonic rules:
 * - Track must be at least 10s long.
 * - Submits once per playback session when played >= 50% of duration OR >= 4 minutes.
 * - Supports `forceRestart = true` so `REPEAT_MODE_ONE` scrobbles repeated plays.
 */
class ScrobbleTracker {
    private var activeSongId: String? = null
    private var submittedForCurrent: Boolean = false

    @Synchronized
    fun onTrackStarted(songId: String, forceRestart: Boolean = false): Boolean {
        if (!forceRestart && activeSongId == songId) return false
        activeSongId = songId
        submittedForCurrent = false
        return true
    }

    @Synchronized
    fun shouldSubmitScrobble(songId: String, positionMs: Long, durationMs: Long): Boolean {
        if (activeSongId != songId || submittedForCurrent) return false
        if (durationMs < MIN_SCROBBLE_DURATION_MS) return false
        val thresholdMs = minOf(durationMs / 2L, FOUR_MINUTES_MS)
        if (positionMs >= thresholdMs) {
            submittedForCurrent = true
            return true
        }
        return false
    }

    @Synchronized
    fun reset() {
        activeSongId = null
        submittedForCurrent = false
    }

    companion object {
        private const val MIN_SCROBBLE_DURATION_MS = 10_000L
        private const val FOUR_MINUTES_MS = 240_000L
    }
}
