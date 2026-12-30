package com.example.network

/**
 * Bounded LRU cache with stale-while-revalidate (SWR) TTL tiers per endpoint family.
 * Fresh entries return instantly; stale entries return immediately while callers may refresh
 * in the background; expired entries are evicted automatically.
 */
object CacheTtl {
    const val CHARTS_TRENDING_MS = 30L * 60L * 1000L
    const val VIBES_PLAYLISTS_MS = 45L * 60L * 1000L
    const val ARTIST_ALBUM_MS = 2L * 60L * 60L * 1000L
    const val SUGGESTIONS_MS = 15L * 60L * 1000L
    const val RESOLVED_URL_MS = 30L * 60L * 1000L
    const val SEARCH_MS = 15L * 60L * 1000L
    const val HOME_EDITORIAL_MS = 30L * 60L * 1000L
    const val LYRICS_MS = 2L * 60L * 60L * 1000L
}

class SwrLruCache<K, V>(
    private val maxEntries: Int = 256
) {
    private data class Entry<V>(
        val value: V,
        val storedAtMs: Long,
        val staleAfterMs: Long,
        val hardExpireAtMs: Long
    )

    private val map = object : LinkedHashMap<K, Entry<V>>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, Entry<V>>?): Boolean {
            return size > maxEntries
        }
    }

    data class LookupResult<V>(
        val value: V,
        val isStale: Boolean
    )

    @Synchronized
    fun get(key: K, nowMs: Long = System.currentTimeMillis()): LookupResult<V>? {
        val entry = map[key] ?: return null
        if (nowMs > entry.hardExpireAtMs) {
            map.remove(key)
            return null
        }
        return LookupResult(
            value = entry.value,
            isStale = nowMs > entry.staleAfterMs
        )
    }

    @Synchronized
    fun getFresh(key: K, nowMs: Long = System.currentTimeMillis()): V? {
        val res = get(key, nowMs) ?: return null
        return if (!res.isStale) res.value else null
    }

    @Synchronized
    fun put(
        key: K,
        value: V,
        ttlMs: Long,
        nowMs: Long = System.currentTimeMillis()
    ) {
        // Hard expiry window allows serving stale data briefly (2x TTL) while revalidating
        map[key] = Entry(
            value = value,
            storedAtMs = nowMs,
            staleAfterMs = nowMs + ttlMs,
            hardExpireAtMs = nowMs + (ttlMs * 2L)
        )
    }

    @Synchronized
    fun remove(key: K) {
        map.remove(key)
    }

    @Synchronized
    fun clear() {
        map.clear()
    }
}
