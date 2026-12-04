package com.example.player

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

@OptIn(UnstableApi::class)
object AudioCacheSingleton {
    private const val MAX_CACHE_BYTES = 150L * 1024L * 1024L // 150MB SimpleCache

    @Volatile
    private var simpleCache: SimpleCache? = null

    private val streamHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8000, TimeUnit.MILLISECONDS)
            .readTimeout(15000, TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    fun getCache(context: Context): SimpleCache {
        return simpleCache ?: synchronized(this) {
            simpleCache ?: run {
                val cacheDir = File(context.applicationContext.cacheDir, "pulsebeat_exo_media_cache")
                if (!cacheDir.exists()) cacheDir.mkdirs()
                val evictor = LeastRecentlyUsedCacheEvictor(MAX_CACHE_BYTES)
                val dbProvider = StandaloneDatabaseProvider(context.applicationContext)
                SimpleCache(cacheDir, evictor, dbProvider).also { simpleCache = it }
            }
        }
    }

    fun getCacheSizeBytes(context: Context): Long {
        return try {
            val exoBytes = getCache(context).cacheSpace
            val httpDir = File(context.applicationContext.cacheDir, "pulsebeat_http_cache")
            val httpBytes = httpDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
            exoBytes + httpBytes
        } catch (_: Exception) {
            0L
        }
    }

    fun clearStreamingCache(context: Context) {
        try {
            val cache = getCache(context)
            val keys = cache.keys.toList()
            for (k in keys) {
                try {
                    cache.removeResource(k)
                } catch (_: Exception) {
                }
            }
        } catch (_: Exception) {
        }
    }

    /**
     * Routes local file:// and MediaStore content:// URIs directly through DefaultDataSource
     * without double-caching, while remote http/https streams use the 150MB SimpleCache.
     */
    fun createSmartDataSourceFactory(context: Context): DataSource.Factory {
        val appContext = context.applicationContext
        val localFactory = DefaultDataSource.Factory(appContext)
        val okHttpFactory = OkHttpDataSource.Factory(streamHttpClient)
            .setUserAgent("PulseBeat/1.0 (Android)")
        val cachedRemoteFactory = CacheDataSource.Factory()
            .setCache(getCache(appContext))
            .setUpstreamDataSourceFactory(okHttpFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

        return DataSource.Factory {
            SmartRoutingDataSource(
                localSource = localFactory.createDataSource(),
                remoteCachedSource = cachedRemoteFactory.createDataSource()
            )
        }
    }

    private class SmartRoutingDataSource(
        private val localSource: DataSource,
        private val remoteCachedSource: DataSource
    ) : DataSource {
        private var activeSource: DataSource? = null

        override fun addTransferListener(transferListener: TransferListener) {
            localSource.addTransferListener(transferListener)
            remoteCachedSource.addTransferListener(transferListener)
        }

        override fun open(dataSpec: DataSpec): Long {
            val scheme = dataSpec.uri.scheme?.lowercase()
            val isLocalOrContent = scheme == "file" || scheme == "content" || scheme == "android.resource"
            val chosen = if (isLocalOrContent) localSource else remoteCachedSource
            activeSource = chosen
            return chosen.open(dataSpec)
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            return activeSource?.read(buffer, offset, length) ?: -1
        }

        override fun getUri(): Uri? = activeSource?.uri

        override fun getResponseHeaders(): Map<String, List<String>> {
            return activeSource?.responseHeaders ?: emptyMap()
        }

        override fun close() {
            try {
                activeSource?.close()
            } finally {
                activeSource = null
            }
        }
    }
}
