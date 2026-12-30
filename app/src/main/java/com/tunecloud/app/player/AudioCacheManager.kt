package com.tunecloud.app.player

import android.content.Context
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AudioCacheManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient,
) {
    private val cacheDir: File = File(context.cacheDir, "audio_stream_cache")

    @Volatile
    private var simpleCache: SimpleCache? = null

    private fun getOrCreateCache(maxBytes: Long = DEFAULT_CACHE_BYTES): SimpleCache {
        return simpleCache ?: synchronized(this) {
            simpleCache ?: SimpleCache(
                cacheDir,
                LeastRecentlyUsedCacheEvictor(maxBytes),
                StandaloneDatabaseProvider(context),
            ).also { simpleCache = it }
        }
    }

    fun createCacheDataSourceFactory(maxMb: Int = 512): DataSource.Factory {
        val maxBytes = maxMb.toLong().coerceIn(64L, 4096L) * 1024L * 1024L
        val upstreamFactory = OkHttpDataSource.Factory(okHttpClient)
        return CacheDataSource.Factory()
            .setCache(getOrCreateCache(maxBytes))
            .setUpstreamDataSourceFactory(upstreamFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    suspend fun getCacheSizeBytes(): Long = withContext(Dispatchers.IO) {
        simpleCache?.cacheSpace ?: directorySize(cacheDir)
    }

    suspend fun clearCache() = withContext(Dispatchers.IO) {
        val cache = simpleCache
        if (cache != null) {
            cache.keys.toList().forEach { key ->
                runCatching { cache.removeResource(key) }
            }
        } else if (cacheDir.exists()) {
            cacheDir.deleteRecursively()
        }
    }

    private fun directorySize(dir: File): Long {
        if (!dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    companion object {
        private const val DEFAULT_CACHE_BYTES = 512L * 1024L * 1024L
    }
}
