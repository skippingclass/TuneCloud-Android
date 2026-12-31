package com.tunecloud.app.player

import android.content.Context
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheEvictor
import androidx.media3.datasource.cache.CacheSpan
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import com.tunecloud.app.data.local.AppPreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.File
import java.util.TreeSet
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

/**
 * Dynamic LRU CacheEvictor whose maxBytes limit updates live when the user adjusts
 * the Audio Cache Limit slider in Settings.
 */
@UnstableApi
private class DynamicLruCacheEvictor(initialMaxBytes: Long) : CacheEvictor {
    @Volatile
    private var maxBytes: Long = initialMaxBytes

    private val leastRecentlyUsed = TreeSet<CacheSpan> { lhs, rhs ->
        val d = lhs.lastTouchTimestamp - rhs.lastTouchTimestamp
        if (d == 0L) lhs.compareTo(rhs) else if (d < 0L) -1 else 1
    }
    private var currentSize: Long = 0L

    fun updateMaxBytes(newMaxBytes: Long, cache: Cache?) {
        maxBytes = newMaxBytes
        if (cache != null) {
            synchronized(this) {
                evictCache(cache, 0L)
            }
        }
    }

    override fun requiresCacheSpanTouches(): Boolean = true

    override fun onCacheInitialized() = Unit

    override fun onStartFile(cache: Cache, key: String, position: Long, length: Long) {
        if (length != androidx.media3.common.C.LENGTH_UNSET.toLong()) {
            synchronized(this) {
                evictCache(cache, length)
            }
        }
    }

    override fun onSpanAdded(cache: Cache, span: CacheSpan) {
        synchronized(this) {
            leastRecentlyUsed.add(span)
            currentSize += span.length
            evictCache(cache, 0L)
        }
    }

    override fun onSpanRemoved(cache: Cache, span: CacheSpan) {
        synchronized(this) {
            leastRecentlyUsed.remove(span)
            currentSize = (currentSize - span.length).coerceAtLeast(0L)
        }
    }

    override fun onSpanTouched(cache: Cache, oldSpan: CacheSpan, newSpan: CacheSpan) {
        synchronized(this) {
            onSpanRemoved(cache, oldSpan)
            onSpanAdded(cache, newSpan)
        }
    }

    private fun evictCache(cache: Cache, requiredSpace: Long) {
        val limit = maxBytes
        while (currentSize + requiredSpace > limit && leastRecentlyUsed.isNotEmpty()) {
            val oldest = leastRecentlyUsed.first()
            cache.removeSpan(oldest)
        }
    }
}

@UnstableApi
@Singleton
class AudioCacheManager @Inject constructor(
    @ApplicationContext private val context: Context,
    @Named("stream") private val streamOkHttpClient: OkHttpClient,
    private val apiOkHttpClient: OkHttpClient,
    @Named("raw") private val rawOkHttpClient: OkHttpClient,
    private val preferences: AppPreferences,
) {
    private val cacheDir: File = File(context.cacheDir, "audio_stream_cache")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var simpleCache: SimpleCache? = null

    @Volatile
    private var evictor: DynamicLruCacheEvictor? = null

    init {
        scope.launch {
            preferences.userSettings
                .map { it.audioCacheMaxMb }
                .distinctUntilChanged()
                .collect { maxMb ->
                    val maxBytes = maxMb.toLong().coerceIn(64L, 4096L) * 1024L * 1024L
                    evictor?.updateMaxBytes(maxBytes, simpleCache)
                }
        }
    }

    private fun getOrCreateCache(maxBytesOverride: Long? = null): SimpleCache {
        return simpleCache ?: synchronized(this) {
            simpleCache ?: run {
                val initialMb = runCatching {
                    runBlocking(Dispatchers.IO) { preferences.getUserSettings().audioCacheMaxMb }
                }.getOrDefault(DEFAULT_CACHE_MB)
                val limitBytes = maxBytesOverride
                    ?: (initialMb.toLong().coerceIn(64L, 4096L) * 1024L * 1024L)
                val dynamicEvictor = DynamicLruCacheEvictor(limitBytes)
                evictor = dynamicEvictor
                SimpleCache(
                    cacheDir,
                    dynamicEvictor,
                    StandaloneDatabaseProvider(context),
                ).also { simpleCache = it }
            }
        }
    }

    fun createCacheDataSourceFactory(maxMb: Int? = null): DataSource.Factory {
        val overrideBytes = maxMb?.let { it.toLong().coerceIn(64L, 4096L) * 1024L * 1024L }
        val upstreamFactory = OkHttpDataSource.Factory(streamOkHttpClient)
        return CacheDataSource.Factory()
            .setCache(getOrCreateCache(overrideBytes))
            .setUpstreamDataSourceFactory(upstreamFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    fun evictStreamConnectionPool() {
        scope.launch {
            evictAllConnectionPools()
        }
    }

    suspend fun evictAllConnectionPools() = withContext(Dispatchers.IO) {
        runCatching { streamOkHttpClient.connectionPool.evictAll() }
        runCatching { apiOkHttpClient.connectionPool.evictAll() }
        runCatching { rawOkHttpClient.connectionPool.evictAll() }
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
        private const val DEFAULT_CACHE_MB = 512
    }
}
