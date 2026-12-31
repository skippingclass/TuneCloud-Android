package com.tunecloud.app

import com.tunecloud.app.domain.model.AudioQuality
import com.tunecloud.app.domain.model.StreamQuality
import com.tunecloud.app.player.ScrobbleTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioQualityAndScrobbleTest {

    @Test
    fun `formats lossless hi-res and transcoded quality badges`() {
        val flac = AudioQuality(
            suffix = "flac",
            bitRateKbps = 1042,
            samplingRateHz = 44100,
            bitDepth = 16,
        )
        assertTrue(flac.isLossless)
        assertFalse(flac.isHiRes)
        assertEquals("FLAC · 16-bit/44.1 kHz · 1042 kbps", flac.formatBadge(StreamQuality.ORIGINAL))
        assertEquals("OPUS · 192 kbps", flac.formatBadge(StreamQuality.OPUS_192))
    }

    @Test
    fun `scrobble tracker submits once after 50 percent or 4 minutes`() {
        val tracker = ScrobbleTracker()
        assertTrue(tracker.onTrackStarted("song-1"))
        assertFalse(tracker.onTrackStarted("song-1"))

        // 3 minute track -> threshold 90s
        assertFalse(tracker.shouldSubmitScrobble("song-1", 40_000L, 180_000L))
        assertTrue(tracker.shouldSubmitScrobble("song-1", 90_000L, 180_000L))
        // Does not double-submit
        assertFalse(tracker.shouldSubmitScrobble("song-1", 120_000L, 180_000L))

        // 10 minute track -> threshold capped at 4 minutes (240s)
        assertTrue(tracker.onTrackStarted("song-2"))
        assertFalse(tracker.shouldSubmitScrobble("song-2", 200_000L, 600_000L))
        assertTrue(tracker.shouldSubmitScrobble("song-2", 240_000L, 600_000L))
    }

    @Test
    fun `scrobble tracker supports repeat-one forceRestart for same song`() {
        val tracker = ScrobbleTracker()
        assertTrue(tracker.onTrackStarted("song-1"))
        assertTrue(tracker.shouldSubmitScrobble("song-1", 95_000L, 180_000L))
        assertFalse(tracker.shouldSubmitScrobble("song-1", 100_000L, 180_000L))

        // Without forceRestart, same song does not reset
        assertFalse(tracker.onTrackStarted("song-1", forceRestart = false))
        assertFalse(tracker.shouldSubmitScrobble("song-1", 95_000L, 180_000L))

        // With forceRestart (REPEAT_MODE_ONE), same song scrobbles again on the next loop
        assertTrue(tracker.onTrackStarted("song-1", forceRestart = true))
        assertFalse(tracker.shouldSubmitScrobble("song-1", 20_000L, 180_000L))
        assertTrue(tracker.shouldSubmitScrobble("song-1", 95_000L, 180_000L))
    }
}
