package com.tunecloud.app

import com.tunecloud.app.data.api.dto.SubsonicEnvelope
import com.tunecloud.app.data.api.dto.SubsonicException
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SubsonicDtoParsingTest {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    @Test
    fun `parses TuneCloud getAlbum response with hi-res FLAC track metadata`() {
        val payload = """
            {
              "subsonic-response": {
                "status": "ok",
                "version": "1.16.1",
                "type": "TuneCloud",
                "openSubsonic": true,
                "album": {
                  "id": "101",
                  "name": "Midnight Waves",
                  "title": "Midnight Waves",
                  "artist": "Synth Artist",
                  "artistId": "7",
                  "coverArt": "al-101",
                  "songCount": 1,
                  "duration": 245,
                  "year": 2025,
                  "genre": "Electronic",
                  "starred": "2026-12-01T10:00:00.000Z",
                  "song": [
                    {
                      "id": "501",
                      "title": "Neon Drift",
                      "artist": "Synth Artist",
                      "artistId": "7",
                      "album": "Midnight Waves",
                      "albumId": "101",
                      "track": 1,
                      "discNumber": 1,
                      "duration": 245,
                      "suffix": "flac",
                      "bitRate": 2840,
                      "samplingRate": 96000,
                      "bitDepth": 24,
                      "channelCount": 2,
                      "size": 87000000,
                      "coverArt": "al-101"
                    }
                  ]
                }
              }
            }
        """.trimIndent()

        val resp = json.decodeFromString<SubsonicEnvelope>(payload).requireOk()
        val album = resp.album!!.toDomain()

        assertEquals("101", album.id)
        assertEquals("Midnight Waves", album.title)
        assertTrue(album.starred)
        assertEquals(1, album.songs.size)

        val song = album.songs.first()
        assertEquals("Neon Drift", song.title)
        assertEquals("flac", song.audioQuality.suffix)
        assertEquals(24, song.audioQuality.bitDepth)
        assertEquals(96000, song.audioQuality.samplingRateHz)
        assertTrue(song.audioQuality.isHiRes)
        assertEquals("FLAC · 24-bit/96 kHz · 2840 kbps", song.audioQuality.formatBadge())
    }

    @Test
    fun `parses OpenSubsonic getLyricsBySongId structured synced lyrics`() {
        val payload = """
            {
              "subsonic-response": {
                "status": "ok",
                "version": "1.16.1",
                "lyricsList": {
                  "structuredLyrics": [
                    {
                      "displayArtist": "Artist",
                      "displayTitle": "Track",
                      "synced": true,
                      "offset": 0,
                      "line": [
                        {"value": "First line", "start": 12500},
                        {"value": "Second line", "start": 18200}
                      ]
                    }
                  ]
                }
              }
            }
        """.trimIndent()

        val resp = json.decodeFromString<SubsonicEnvelope>(payload).requireOk()
        val structured = resp.lyricsList!!.structuredLyrics.first()
        assertTrue(structured.synced)
        assertEquals(2, structured.line.size)
        assertEquals(12500L, structured.line[0].start)
        assertEquals("Second line", structured.line[1].value)
    }

    @Test(expected = SubsonicException::class)
    fun `throws SubsonicException on failed status`() {
        val payload = """
            {
              "subsonic-response": {
                "status": "failed",
                "version": "1.16.1",
                "error": {
                  "code": 40,
                  "message": "Wrong username or password."
                }
              }
            }
        """.trimIndent()

        json.decodeFromString<SubsonicEnvelope>(payload).requireOk()
    }
}
