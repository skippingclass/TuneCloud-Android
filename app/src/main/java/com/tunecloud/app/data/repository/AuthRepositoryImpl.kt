package com.tunecloud.app.data.repository

import coil3.ImageLoader
import com.tunecloud.app.data.api.ActiveServerHolder
import com.tunecloud.app.data.api.OpenSubsonicApi
import com.tunecloud.app.data.api.SubsonicAuth
import com.tunecloud.app.data.api.SubsonicUrlBuilder
import com.tunecloud.app.data.api.TuneCloudLyricsClient
import com.tunecloud.app.data.local.AppPreferences
import com.tunecloud.app.domain.model.ServerConfig
import com.tunecloud.app.domain.model.StreamQuality
import com.tunecloud.app.domain.repository.AuthRepository
import com.tunecloud.app.player.AudioCacheManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.onEach
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AuthRepositoryImpl @Inject constructor(
    private val api: OpenSubsonicApi,
    private val preferences: AppPreferences,
    private val serverHolder: ActiveServerHolder,
    private val tuneCloudLyricsClient: TuneCloudLyricsClient,
    private val audioCacheManager: AudioCacheManager,
    private val imageLoader: ImageLoader,
) : AuthRepository {

    override val serverConfig: Flow<ServerConfig?> = preferences.serverConfig.onEach { config ->
        serverHolder.set(config)
    }

    override suspend fun getServerConfig(): ServerConfig? {
        val cached = serverHolder.get()
        if (cached != null) return cached
        return preferences.getServerConfig().also { serverHolder.set(it) }
    }

    override suspend fun getLastConnectionHint(): Pair<String, String> =
        preferences.getLastConnectionHint()

    override suspend fun login(config: ServerConfig): Result<String> = runCatching {
        val normalized = config.copy(
            baseUrl = config.normalizedBaseUrl(),
            username = config.username.trim(),
        )
        val baseUrl = normalized.baseUrl.toHttpUrlOrNull()
            ?: error("Invalid server URL")
        val pingBuilder = baseUrl.newBuilder()
            .addPathSegment("rest")
            .addPathSegment("ping.view")
        SubsonicAuth.authQueryParams(normalized).forEach { (k, v) ->
            pingBuilder.addQueryParameter(k, v)
        }

        val previousUrl = serverHolder.get()?.normalizedBaseUrl()
        val response = api.pingUrl(pingBuilder.build().toString()).requireOk()
        preferences.saveServerConfig(normalized)
        serverHolder.set(normalized)
        tuneCloudLyricsClient.clearSessionCaches()
        audioCacheManager.evictStreamConnectionPool()
        if (previousUrl != null && previousUrl != normalized.baseUrl) {
            imageLoader.memoryCache?.clear()
        }
        response.serverVersion ?: response.type ?: "TuneCloud"
    }

    override suspend fun saveServerConfigDirect(config: ServerConfig) {
        val previousUrl = serverHolder.get()?.normalizedBaseUrl()
        val normalized = config.copy(
            baseUrl = config.normalizedBaseUrl(),
            username = config.username.trim(),
        )
        preferences.saveServerConfig(normalized)
        serverHolder.set(normalized)
        tuneCloudLyricsClient.clearSessionCaches()
        audioCacheManager.evictStreamConnectionPool()
        if (previousUrl != null && previousUrl != normalized.baseUrl) {
            imageLoader.memoryCache?.clear()
        }
    }

    override suspend fun logout() {
        serverHolder.set(null)
        preferences.clearServerConfig()
        tuneCloudLyricsClient.clearSessionCaches()
        audioCacheManager.evictStreamConnectionPool()
        imageLoader.memoryCache?.clear()
    }

    override fun buildCoverArtUrl(coverArtId: String?, size: Int): String? =
        SubsonicUrlBuilder.buildCoverArtUrl(serverHolder.get(), coverArtId, size)

    override fun buildStreamUrl(songId: String, quality: StreamQuality, timeOffsetSec: Int): String? =
        SubsonicUrlBuilder.buildStreamUrl(serverHolder.get(), songId, quality, timeOffsetSec)
}
