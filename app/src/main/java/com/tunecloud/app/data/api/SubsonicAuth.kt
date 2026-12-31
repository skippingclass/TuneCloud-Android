package com.tunecloud.app.data.api

import com.tunecloud.app.domain.model.ServerConfig
import com.tunecloud.app.domain.model.StreamQuality
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.security.MessageDigest
import java.security.SecureRandom

object SubsonicAuth {
    const val API_VERSION = "1.16.1"
    const val CLIENT_NAME = "TuneCloudAndroid"
    const val FORMAT = "json"
    const val PLACEHOLDER_BASE_URL = "http://tunecloud.local/"

    private val random = SecureRandom()
    private val saltChars = "abcdefghijklmnopqrstuvwxyz0123456789".toCharArray()

    fun generateSalt(length: Int = 12): String = buildString(length) {
        repeat(length) {
            append(saltChars[random.nextInt(saltChars.size)])
        }
    }

    fun computeToken(password: String, salt: String): String {
        val digest = MessageDigest.getInstance("MD5")
            .digest((password + salt).toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun authQueryParams(config: ServerConfig, salt: String = generateSalt()): Map<String, String> = mapOf(
        "u" to config.username,
        "t" to computeToken(config.password, salt),
        "s" to salt,
        "v" to API_VERSION,
        "c" to CLIENT_NAME,
        "f" to FORMAT,
    )
}

object SubsonicUrlBuilder {
    // Stable random salt per app session so identical cover art requests produce identical URLs
    // across Compose recompositions (preventing Coil crossfade flicker & redundant palette work).
    private val coverSessionSalt: String = SubsonicAuth.generateSalt()

    @Volatile
    private var activeServerScope: String = "default"

    fun setActiveServerScope(normalizedBaseUrl: String?) {
        activeServerScope = if (normalizedBaseUrl.isNullOrBlank()) {
            "default"
        } else {
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(normalizedBaseUrl.trim().lowercase().toByteArray(Charsets.UTF_8))
            digest.take(6).joinToString("") { "%02x".format(it) }
        }
    }

    fun buildCoverArtUrl(config: ServerConfig?, coverArtId: String?, size: Int = 600): String? {
        if (config == null || !config.isValid || coverArtId.isNullOrBlank()) return null
        val base = config.normalizedBaseUrl().toHttpUrlOrNull() ?: return null
        val builder = base.newBuilder()
            .addPathSegment("rest")
            .addPathSegment("getCoverArt.view")
            .addQueryParameter("id", coverArtId)
            .addQueryParameter("size", size.toString())
        SubsonicAuth.authQueryParams(config, salt = coverSessionSalt).forEach { (k, v) ->
            builder.addQueryParameter(k, v)
        }
        return builder.build().toString()
    }

    fun buildStreamUrl(
        config: ServerConfig?,
        songId: String,
        quality: StreamQuality,
        timeOffsetSec: Int = 0,
    ): String? {
        if (config == null || !config.isValid || songId.isBlank()) return null
        val base = config.normalizedBaseUrl().toHttpUrlOrNull() ?: return null
        val builder = base.newBuilder()
            .addPathSegment("rest")
            .addPathSegment("stream.view")
            .addQueryParameter("id", songId)

        if (quality != StreamQuality.ORIGINAL) {
            quality.formatParam?.let { builder.addQueryParameter("format", it) }
            quality.maxBitRateKbps?.let { builder.addQueryParameter("maxBitRate", it.toString()) }
        }
        if (timeOffsetSec > 0) {
            builder.addQueryParameter("timeOffset", timeOffsetSec.toString())
        }

        SubsonicAuth.authQueryParams(config).forEach { (k, v) ->
            builder.addQueryParameter(k, v)
        }
        return builder.build().toString()
    }

    fun coverCacheKey(coverArtId: String, size: Int): String =
        "tc_cover_${activeServerScope}_${coverArtId}_$size"

    fun audioCacheKey(songId: String, quality: StreamQuality, timeOffsetSec: Int = 0): String =
        if (timeOffsetSec > 0) {
            "tc_seek_${activeServerScope}_${songId}_${quality.name}_$timeOffsetSec"
        } else {
            "tc_audio_${activeServerScope}_${songId}_${quality.name}"
        }
}
