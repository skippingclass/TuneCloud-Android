package com.tunecloud.app

import com.tunecloud.app.data.api.LrcParser
import com.tunecloud.app.domain.model.Lyrics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LrcParserTest {

    @Test
    fun `parses synced LRC timestamps with multi-tags and offset`() {
        val lrc = """
            [ti:Test Song]
            [offset:500]
            [00:10.00][01:00.25]Chorus line
            [00:05.500]Intro line
        """.trimIndent()

        val parsed = LrcParser.parse(lrc)
        assertTrue(parsed is Lyrics.Synced)
        val lines = (parsed as Lyrics.Synced).lines
        assertEquals(3, lines.size)
        assertEquals(6_000L, lines[0].startMs)
        assertEquals("Intro line", lines[0].text)
        assertEquals(10_500L, lines[1].startMs)
        assertEquals("Chorus line", lines[1].text)
        assertEquals(60_750L, lines[2].startMs)
        assertEquals("Chorus line", lines[2].text)
    }

    @Test
    fun `falls back to plain lyrics when no timestamps exist`() {
        val raw = "Line one\nLine two"
        val parsed = LrcParser.parse(raw)
        assertTrue(parsed is Lyrics.Plain)
        assertEquals("Line one\nLine two", (parsed as Lyrics.Plain).text)
    }

    @Test
    fun `returns Empty for blank text`() {
        assertEquals(Lyrics.Empty, LrcParser.parse("   \n "))
    }

    @Test
    fun `extends trailing enhanced LRC syllable end time to next line start`() {
        val lrc = """
            [00:10.00]<00:10.00>Hello <00:10.50>world
            [00:13.00]Next line
        """.trimIndent()

        val parsed = LrcParser.parse(lrc)
        assertTrue(parsed is Lyrics.Synced)
        val lines = (parsed as Lyrics.Synced).lines
        assertEquals(2, lines.size)
        val firstLine = lines[0]
        assertEquals(2, firstLine.syllables.size)
        assertEquals(10_500L, firstLine.syllables[0].endMs)
        // Trailing syllable had no explicit closing tag, so it extends to next line's startMs (13_000L)
        assertEquals(10_500L, firstLine.syllables[1].startMs)
        assertEquals(13_000L, firstLine.syllables[1].endMs)
        assertEquals(13_000L, firstLine.endMs)
    }
}
