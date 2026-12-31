package com.tunecloud.app

import com.tunecloud.app.data.api.SubsonicAuth
import com.tunecloud.app.data.api.SubsonicUrlBuilder
import com.tunecloud.app.domain.model.ServerConfig
import com.tunecloud.app.domain.model.StreamQuality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubsonicAuthTest {

    @Test
    fun `computeToken matches standard Subsonic md5(password + salt)`() {
        // Known Subsonic spec vector: md5("sesame" + "c19b2d") = 26719a1196d2a940705a59634eb18eab
        val token = SubsonicAuth.computeToken(password = "sesame", salt = "c19b2d")
        assertEquals("26719a1196d2a940705a59634eb18eab", token)
    }

    @Test
    fun `authQueryParams contains required OpenSubsonic 1_16_1 fields`() {
        val cfg = ServerConfig("https://music.example.com", "alice", "sesame")
        val params = SubsonicAuth.authQueryParams(cfg, salt = "c19b2d")
        assertEquals("alice", params["u"])
        assertEquals("26719a1196d2a940705a59634eb18eab", params["t"])
        assertEquals("c19b2d", params["s"])
        assertEquals("1.16.1", params["v"])
        assertEquals("json", params["f"])
        assertEquals("TuneCloudAndroid", params["c"])
    }

    @Test
    fun `buildStreamUrl omits transcoding for ORIGINAL and includes params for OPUS_192`() {
        val cfg = ServerConfig("http://192.168.1.5:3000/", "bob", "secret")

        val origUrl = SubsonicUrlBuilder.buildStreamUrl(cfg, "42", StreamQuality.ORIGINAL)
        assertNotNull(origUrl)
        assertTrue(origUrl!!.startsWith("http://192.168.1.5:3000/rest/stream.view?"))
        assertTrue(origUrl.contains("id=42"))
        assertFalse(origUrl.contains("maxBitRate="))
        assertFalse(origUrl.contains("format="))

        val opusUrl = SubsonicUrlBuilder.buildStreamUrl(cfg, "42", StreamQuality.OPUS_192)
        assertNotNull(opusUrl)
        assertTrue(opusUrl!!.contains("format=opus"))
        assertTrue(opusUrl.contains("maxBitRate=192"))
    }

    @Test
    fun `cover and audio cache keys are deterministic and scoped per server`() {
        SubsonicUrlBuilder.setActiveServerScope(null)
        assertEquals("tc_cover_default_al-15_600", SubsonicUrlBuilder.coverCacheKey("al-15", 600))
        assertEquals("tc_audio_default_99_ORIGINAL", SubsonicUrlBuilder.audioCacheKey("99", StreamQuality.ORIGINAL))
        assertEquals("tc_audio_default_99_OPUS_192", SubsonicUrlBuilder.audioCacheKey("99", StreamQuality.OPUS_192))

        SubsonicUrlBuilder.setActiveServerScope("http://192.168.1.5:3000/")
        val lanCoverKey = SubsonicUrlBuilder.coverCacheKey("al-15", 600)
        val lanAudioKey = SubsonicUrlBuilder.audioCacheKey("99", StreamQuality.ORIGINAL)
        SubsonicUrlBuilder.setActiveServerScope("https://music.tailnet.ts.net/")
        val tsCoverKey = SubsonicUrlBuilder.coverCacheKey("al-15", 600)
        val tsAudioKey = SubsonicUrlBuilder.audioCacheKey("99", StreamQuality.ORIGINAL)
        assertTrue(lanCoverKey != tsCoverKey)
        assertTrue(lanAudioKey != tsAudioKey)
        SubsonicUrlBuilder.setActiveServerScope(null)

        val cfg = ServerConfig("http://192.168.1.5:3000", "bob", "secret")
        val url1 = SubsonicUrlBuilder.buildCoverArtUrl(cfg, "al-15", 600)
        val url2 = SubsonicUrlBuilder.buildCoverArtUrl(cfg, "al-15", 600)
        assertNotNull(url1)
        assertEquals(url1, url2)
    }
}
