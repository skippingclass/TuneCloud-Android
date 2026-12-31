package com.tunecloud.app

import com.tunecloud.app.data.api.LrcParser
import com.tunecloud.app.data.api.TuneCloudAttributionDto
import com.tunecloud.app.data.api.TuneCloudContributorDto
import com.tunecloud.app.data.api.TuneCloudLyricsMapper
import com.tunecloud.app.data.api.TuneCloudLyricsResponse
import com.tunecloud.app.data.api.TuneCloudRichLineDto
import com.tunecloud.app.data.api.TuneCloudSyllableDto
import com.tunecloud.app.domain.model.ArtistRef
import com.tunecloud.app.domain.model.Lyrics
import com.tunecloud.app.domain.model.LyricsAttribution
import com.tunecloud.app.domain.model.LyricsContributor
import com.tunecloud.app.ui.components.resolveArtistChoices
import com.tunecloud.app.ui.screens.nowplaying.buildLyricsSourceCreditText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TuneCloudLyricsTest {

    @Test
    fun `maps TuneCloud richLines with partOfWord syllables, background vocals, and credits`() {
        val dto = TuneCloudLyricsResponse(
            synced = true,
            type = "syllable",
            source = "spicy",
            attribution = TuneCloudAttributionDto(
                provider = "spicy_lyrics",
                songWriters = listOf("Kai Angel", "9mice"),
                maker = TuneCloudContributorDto(username = "syncer", url = "https://spicylyrics.org/u/syncer"),
                uploader = TuneCloudContributorDto(username = "uploader", url = "https://spicylyrics.org/u/uploader"),
            ),
            richLines = listOf(
                TuneCloudRichLineDto(
                    startMs = 10_000.0,
                    endMs = 12_500.0,
                    syllables = listOf(
                        TuneCloudSyllableDto(text = "Hea", startMs = 10_000.0, endMs = 10_400.0, partOfWord = true),
                        TuneCloudSyllableDto(text = "vy", startMs = 10_400.0, endMs = 10_800.0, partOfWord = false),
                        TuneCloudSyllableDto(text = "metal", startMs = 10_900.0, endMs = 12_000.0, partOfWord = false),
                    ),
                    background = listOf(
                        TuneCloudRichLineDto(
                            startMs = 11_500.0,
                            endMs = 12_400.0,
                            text = "(yeah)",
                        )
                    ),
                )
            ),
        )

        val result = TuneCloudLyricsMapper.toDomain(dto, durationSeconds = 138)
        assertTrue(result is Lyrics.Synced)
        val synced = result as Lyrics.Synced
        assertEquals(1, synced.lines.size)

        val line = synced.lines.first()
        assertEquals("Heavy metal", line.text)
        assertEquals(3, line.syllables.size)
        assertEquals("Hea", line.text.substring(line.syllables[0].startIndex, line.syllables[0].endIndex))
        assertEquals("vy", line.text.substring(line.syllables[1].startIndex, line.syllables[1].endIndex))
        assertEquals("metal", line.text.substring(line.syllables[2].startIndex, line.syllables[2].endIndex))
        assertEquals(1, line.backgroundVocals.size)
        assertEquals("(yeah)", line.backgroundVocals.first().text)

        assertEquals(listOf("Kai Angel", "9mice"), synced.attribution?.songWriters)
        assertEquals(
            "Lyrics via Spicy Lyrics · Synced by syncer · Uploaded by uploader",
            buildLyricsSourceCreditText(synced.attribution, synced.source, isSynced = true),
        )
    }

    @Test
    fun `parses enhanced LRC word timestamps accurately`() {
        val enhanced = "[00:10.00]<00:10.00>Hello <00:10.50>world<00:11.20>"
        val parsed = LrcParser.parse(enhanced, source = "lrc.red")
        assertTrue(parsed is Lyrics.Synced)
        val line = (parsed as Lyrics.Synced).lines.first()
        assertEquals("Hello world", line.text)
        assertEquals(11_200L, line.endMs)
        assertEquals(2, line.syllables.size)
        assertEquals(10_000L, line.syllables[0].startMs)
        assertEquals(10_500L, line.syllables[0].endMs)
        assertEquals(10_500L, line.syllables[1].startMs)
        assertEquals(11_200L, line.syllables[1].endMs)
    }

    @Test
    fun `formats credits identically to TuneCloud for Apple Music, Spotify, Unison, and same-user Spicy Lyrics`() {
        assertEquals(
            "Lyrics via Apple Music",
            buildLyricsSourceCreditText(LyricsAttribution(provider = "apple_music"), null, true),
        )
        assertEquals(
            "Lyrics via Spotify",
            buildLyricsSourceCreditText(LyricsAttribution(provider = "spotify"), null, true),
        )
        assertEquals(
            "Lyrics via Unison · Curated by boidu",
            buildLyricsSourceCreditText(
                LyricsAttribution(provider = "unison", uploader = LyricsContributor("boidu")),
                null,
                true,
            ),
        )
        assertEquals(
            "Lyrics via Spicy Lyrics · Synced & uploaded by alex",
            buildLyricsSourceCreditText(
                LyricsAttribution(
                    provider = "spicy_lyrics",
                    uploader = LyricsContributor("alex"),
                    maker = LyricsContributor("alex"),
                ),
                null,
                true,
            ),
        )
    }

    @Test
    fun `splits multi-artist credits like TuneCloud ArtistLinks while protecting comma names`() {
        val collab = resolveArtistChoices(
            artistText = "Kai Angel, 9mice",
            primaryArtistId = "10",
            knownRefs = listOf(ArtistRef("10", "Kai Angel"), ArtistRef("11", "9mice")),
        )
        assertEquals(2, collab.size)
        assertEquals("10", collab[0].id)
        assertEquals("Kai Angel", collab[0].name)
        assertEquals("11", collab[1].id)
        assertEquals("9mice", collab[1].name)

        val protected = resolveArtistChoices(
            artistText = "Tyler, The Creator feat. Kali Uchis",
            primaryArtistId = "20",
            knownRefs = listOf(ArtistRef("20", "Tyler, The Creator")),
        )
        assertEquals(2, protected.size)
        assertEquals("Tyler, The Creator", protected[0].name)
        assertEquals("20", protected[0].id)
        assertEquals("Kali Uchis", protected[1].name)
    }

    @Test
    fun `keeps syllable substring indices aligned when first syllable has leading whitespace`() {
        val dto = TuneCloudLyricsResponse(
            synced = true,
            type = "syllable",
            source = "spicy",
            richLines = listOf(
                TuneCloudRichLineDto(
                    startMs = 1_000.0,
                    endMs = 2_500.0,
                    syllables = listOf(
                        TuneCloudSyllableDto(text = "  Hello", startMs = 1_000.0, endMs = 1_500.0, partOfWord = false),
                        TuneCloudSyllableDto(text = "world  ", startMs = 1_600.0, endMs = 2_400.0, partOfWord = false),
                    ),
                )
            ),
        )

        val synced = TuneCloudLyricsMapper.toDomain(dto, durationSeconds = 60) as Lyrics.Synced
        val line = synced.lines.first()
        assertEquals("Hello world", line.text)
        assertEquals(2, line.syllables.size)
        assertEquals("Hello", line.text.substring(line.syllables[0].startIndex, line.syllables[0].endIndex))
        assertEquals("world", line.text.substring(line.syllables[1].startIndex, line.syllables[1].endIndex))
    }
}
