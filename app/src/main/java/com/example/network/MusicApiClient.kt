package com.example.network

import android.content.Context
import android.net.Uri
import com.example.model.AlbumSummary
import com.example.model.ArtistSummary
import com.example.model.BrowseVibeSpec
import com.example.model.DownloadLink
import com.example.model.LyricLine
import com.example.model.LyricsResult
import com.example.model.PlaylistSummary
import com.example.model.SongTrack
import com.example.model.VibeSourceType
import com.example.network.adapters.AudiusMapper
import com.example.network.adapters.JioSaavnMapper
import com.example.network.adapters.Track
import com.example.network.adapters.TrackSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.Cache
import okhttp3.Call
import okhttp3.Callback
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

data class PaginatedResult<T>(
    val items: List<T> = emptyList(),
    val total: Int = 0,
    val page: Int = 0,
    val hasMore: Boolean = false
)

data class SearchAllResults(
    val songs: List<SongTrack> = emptyList(),
    val songsTotal: Int = 0,
    val songsPage: Int = 0,
    val songsHasMore: Boolean = false,
    val albums: List<AlbumSummary> = emptyList(),
    val albumsTotal: Int = 0,
    val albumsPage: Int = 0,
    val albumsHasMore: Boolean = false,
    val artists: List<ArtistSummary> = emptyList(),
    val artistsTotal: Int = 0,
    val artistsPage: Int = 0,
    val artistsHasMore: Boolean = false,
    val playlists: List<PlaylistSummary> = emptyList(),
    val playlistsTotal: Int = 0,
    val playlistsPage: Int = 0,
    val playlistsHasMore: Boolean = false
)

data class MirrorHealthStatus(
    val name: String,
    val baseUrl: String,
    val isHealthy: Boolean,
    val inCooldown: Boolean,
    val successCount: Int,
    val failureCount: Int,
    val lastLatencyMs: Long
)

data class HomeEditorialPayload(
    val trendingSongs: List<SongTrack> = emptyList(),
    val trendingPlaylists: List<PlaylistSummary> = emptyList(),
    val chartPlaylists: List<PlaylistSummary> = emptyList(),
    val moodTags: List<String> = emptyList(),
    val genreTags: List<String> = emptyList(),
    val sourceMirror: String = ""
)

class MusicApiClient(context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
    }

    private val httpCacheDir = File(context.cacheDir, "pulsebeat_http_cache")
    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .dispatcher(
            Dispatcher().apply {
                maxRequests = 64
                maxRequestsPerHost = 16
            }
        )
        .connectionPool(ConnectionPool(16, 5, TimeUnit.MINUTES))
        .connectTimeout(4500, TimeUnit.MILLISECONDS)
        .readTimeout(5500, TimeUnit.MILLISECONDS)
        .writeTimeout(4500, TimeUnit.MILLISECONDS)
        .cache(Cache(httpCacheDir, 15L * 1024L * 1024L)) // 15MB HTTP disk cache
        .retryOnConnectionFailure(true)
        .build()

    // Tight-timeout client sharing the same pool/cache for instant Home cold launch
    private val fastLaunchClient: OkHttpClient = okHttpClient.newBuilder()
        .connectTimeout(2500, TimeUnit.MILLISECONDS)
        .readTimeout(3500, TimeUnit.MILLISECONDS)
        .writeTimeout(2500, TimeUnit.MILLISECONDS)
        .callTimeout(6000, TimeUnit.MILLISECONDS)
        .build()

    // Bounded LRU cache with endpoint-specific SWR TTLs (never caches empty results)
    private val memoryCache = SwrLruCache<String, Any>(maxEntries = 320)
    private val resolvedUrlCache = SwrLruCache<String, SongTrack>(maxEntries = 200)

    @Suppress("UNCHECKED_CAST")
    private fun <T : Any> getCached(key: String): T? {
        return memoryCache.get(key)?.value as? T
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T : Any> getFreshCached(key: String): T? {
        return memoryCache.getFresh(key) as? T
    }

    private fun <T : Any> putCache(key: String, value: T, ttlMs: Long = CacheTtl.SEARCH_MS) {
        memoryCache.put(key, value, ttlMs)
    }

    fun getCachedResolvedTrack(trackId: String): SongTrack? {
        return resolvedUrlCache.get(trackId)?.value?.takeIf { !it.isPreviewClip() && it.streamUrl.isNotBlank() }
    }

    fun cacheResolvedTrack(trackId: String, resolved: SongTrack) {
        if (!resolved.isPreviewClip() && resolved.streamUrl.isNotBlank()) {
            resolvedUrlCache.put(trackId, resolved, CacheTtl.RESOLVED_URL_MS)
        }
    }

    fun clearMemoryAndHttpCache() {
        memoryCache.clear()
        resolvedUrlCache.clear()
        try {
            okHttpClient.cache?.evictAll()
        } catch (_: Exception) {
        }
    }

    // Staggered multi-API router: optional custom instance -> saavnx.vercel.app -> saavn.sumit.co
    // with 450ms hedge delay, exponential 429 cooldowns (30s -> 2m -> 5m + Retry-After), and request coalescing.
    private val saavnxPrimaryBase = "https://saavnx.vercel.app/api"
    private val saavnSumitBase = "https://saavn.sumit.co/api"
    private val audiusBaseUrl = "https://api.audius.co/v1"

    val mirrorRouter = MirrorRouter(
        defaultClient = okHttpClient,
        fastClient = fastLaunchClient,
        json = json,
        primarySaavnBase = saavnxPrimaryBase,
        fallbackSaavnBase = saavnSumitBase
    )

    private val unifiedSearchRepository = UnifiedSearchRepository(
        mirrorRouter = mirrorRouter,
        audiusSearcher = { q, lim -> searchAudiusUnifiedTracks(q, lim) }
    )

    val activeMirror: String
        get() = mirrorRouter.activeMirror

    fun setCustomSaavnMirror(baseUrl: String?) {
        mirrorRouter.setCustomPrimaryHost(baseUrl)
    }

    fun getMirrorHealthStatuses(): List<MirrorHealthStatus> {
        return mirrorRouter.getHealthStatuses(
            extraHosts = listOf("Audius Full-Track (Backup)" to audiusBaseUrl)
        )
    }

    // Double-pass HTML entity decoder
    fun decodeHtmlEntities(input: String?): String {
        if (input.isNullOrBlank()) return ""
        var text = input
        repeat(2) {
            text = text!!
                .replace("&amp;", "&")
                .replace("&quot;", "\"")
                .replace("&#039;", "'")
                .replace("&#39;", "'")
                .replace("&apos;", "'")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&nbsp;", " ")
        }
        return text!!.trim()
    }

    fun forceHttps(url: String?): String {
        if (url.isNullOrBlank()) return ""
        val trimmed = url.trim()
        return if (trimmed.startsWith("http://", ignoreCase = true)) {
            "https://" + trimmed.substring(7)
        } else {
            trimmed
        }
    }

    private fun executeGet(url: String, customUserAgent: String? = null): String? {
        return try {
            val builder = Request.Builder().url(url)
            if (customUserAgent != null) {
                builder.header("User-Agent", customUserAgent)
            } else {
                builder.header("User-Agent", "Auralis/1.0 (Android)")
            }
            okHttpClient.newCall(builder.build()).execute().use { response ->
                if (!response.isSuccessful) return null
                response.body?.string()
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Delegates to [MirrorRouter.fetchStaggeredJson]:
     * - Highest-ranked healthy host first; hedges to backup only if first fails or exceeds 450ms.
     * - Coalesces identical in-flight requests so parallel Home shelves never hammer the same endpoint twice.
     */
    private suspend fun fetchFromMirrors(
        pathAndQuery: String,
        bypassCacheUrl: Boolean = false,
        preferEditorial: Boolean = false,
        useFastClient: Boolean = false
    ): JsonObject? {
        return mirrorRouter.fetchStaggeredJson(
            pathAndQuery = pathAndQuery,
            bypassCacheUrl = bypassCacheUrl,
            useFastClient = useFastClient
        )?.root
    }

    /**
     * Compact instant-launch songs fetcher: races `saavnx.vercel.app` and `saavn.sumit.co`
     * concurrently with tight timeouts, falling back to Audius full-track API if both fail.
     */
    suspend fun fetchFastLaunchSongs(
        query: String = "trending hindi punjabi songs",
        limit: Int = 24,
        forceRefresh: Boolean = false
    ): List<SongTrack> = withContext(Dispatchers.IO) {
        val cleaned = query.trim().ifBlank { "trending hindi punjabi songs" }
        val cacheKey = "fast_launch_songs_${cleaned.lowercase()}_$limit"
        if (!forceRefresh) getCached<List<SongTrack>>(cacheKey)?.let { return@withContext it }

        val encoded = Uri.encode(cleaned)
        val root = fetchFromMirrors(
            pathAndQuery = "/search/songs?query=$encoded&page=1&limit=$limit",
            bypassCacheUrl = forceRefresh,
            useFastClient = true
        )
        val raw = root?.get("data")?.jsonObject?.get("results")?.jsonArray
            ?.mapNotNull { parseSaavnSong(it.jsonObject) }
            ?.filter { (it.streamUrl.isNotBlank() || it.downloadLinks.isNotEmpty()) && !it.isPreviewClip() }
            ?.distinctBy { it.id }
            .orEmpty()
        if (raw.isNotEmpty()) {
            val ranked = SearchRanker.rankSongs(cleaned, raw)
            putCache(cacheKey, ranked, CacheTtl.CHARTS_TRENDING_MS)
            return@withContext ranked
        }

        // Backup: Audius full-track API
        val audius = searchAudiusFullTracks(cleaned, limit)
            .filter { !it.isPreviewClip() }
            .distinctBy { it.id }
        if (audius.isNotEmpty()) {
            putCache(cacheKey, audius, CacheTtl.CHARTS_TRENDING_MS)
        }
        audius
    }

    /**
     * Compact instant-launch playlists fetcher: races `saavnx.vercel.app` and `saavn.sumit.co`
     * concurrently with tight timeouts.
     */
    suspend fun fetchFastLaunchPlaylists(
        query: String = "trending hits",
        limit: Int = 10,
        forceRefresh: Boolean = false
    ): List<PlaylistSummary> = withContext(Dispatchers.IO) {
        val cleaned = query.trim().ifBlank { "trending hits" }
        val cacheKey = "fast_launch_playlists_${cleaned.lowercase()}_$limit"
        if (!forceRefresh) getCached<List<PlaylistSummary>>(cacheKey)?.let { return@withContext it }

        val encoded = Uri.encode(cleaned)
        val root = fetchFromMirrors(
            pathAndQuery = "/search/playlists?query=$encoded&page=1&limit=$limit",
            bypassCacheUrl = forceRefresh,
            useFastClient = true
        )
        val list = root?.get("data")?.jsonObject?.get("results")?.jsonArray
            ?.mapNotNull { parseSaavnPlaylistSummary(it.jsonObject) }
            ?.distinctBy { it.id }
            .orEmpty()
        if (list.isNotEmpty()) {
            putCache(cacheKey, list, CacheTtl.CHARTS_TRENDING_MS)
        }
        list
    }

    /**
     * Fetches the editorial payload with parallelized calls via the healthy mirror racer.
     */
    suspend fun fetchHomeEditorial(forceRefresh: Boolean = false): HomeEditorialPayload = withContext(Dispatchers.IO) {
        val cacheKey = "home_editorial_payload"
        if (!forceRefresh) {
            getCached<HomeEditorialPayload>(cacheKey)?.let { return@withContext it }
        }

        val (songsRes, playlistsRes, chartsRes) = coroutineScope {
            val sDef = async { fetchFastLaunchSongs(forceRefresh = forceRefresh) }
            val pDef = async { fetchFastLaunchPlaylists(forceRefresh = forceRefresh) }
            val cDef = async { fetchCharts(forceRefresh = forceRefresh) }
            Triple(sDef.await(), pDef.await(), cDef.await())
        }

        val payload = HomeEditorialPayload(
            trendingSongs = songsRes.distinctBy { it.id }.take(30),
            trendingPlaylists = playlistsRes.distinctBy { it.id }.take(16),
            chartPlaylists = chartsRes.distinctBy { it.id }.take(16),
            sourceMirror = activeMirror
        )
        if (payload.trendingSongs.isNotEmpty() || payload.trendingPlaylists.isNotEmpty() || payload.chartPlaylists.isNotEmpty()) {
            putCache(cacheKey, payload, CacheTtl.HOME_EDITORIAL_MS)
        }
        payload
    }

    suspend fun fetchTrendingSongs(forceRefresh: Boolean = false): List<SongTrack> = withContext(Dispatchers.IO) {
        val cacheKey = "editorial_trending_songs"
        if (!forceRefresh) getCached<List<SongTrack>>(cacheKey)?.let { return@withContext it }

        val tracks = fetchFastLaunchSongs(query = "trending hindi punjabi songs", limit = 30, forceRefresh = forceRefresh)
        if (tracks.isNotEmpty()) putCache(cacheKey, tracks, CacheTtl.CHARTS_TRENDING_MS)
        tracks
    }

    suspend fun fetchTrendingPlaylists(forceRefresh: Boolean = false): List<PlaylistSummary> = withContext(Dispatchers.IO) {
        val cacheKey = "editorial_trending_playlists"
        if (!forceRefresh) getCached<List<PlaylistSummary>>(cacheKey)?.let { return@withContext it }

        val playlists = fetchFastLaunchPlaylists(query = "trending hits", limit = 15, forceRefresh = forceRefresh)
        if (playlists.isNotEmpty()) putCache(cacheKey, playlists, CacheTtl.CHARTS_TRENDING_MS)
        playlists
    }

    suspend fun fetchCharts(forceRefresh: Boolean = false): List<PlaylistSummary> = withContext(Dispatchers.IO) {
        val cacheKey = "editorial_charts"
        if (!forceRefresh) getCached<List<PlaylistSummary>>(cacheKey)?.let { return@withContext it }

        val charts = fetchFastLaunchPlaylists(query = "top charts india", limit = 12, forceRefresh = forceRefresh)
        if (charts.isNotEmpty()) putCache(cacheKey, charts, CacheTtl.CHARTS_TRENDING_MS)
        charts
    }

    suspend fun fetchMoods(): List<String> = emptyList()

    suspend fun fetchGenres(): List<String> = emptyList()

    suspend fun getRelatedArtists(artistId: String): List<ArtistSummary> = withContext(Dispatchers.IO) {
        if (artistId.isBlank()) return@withContext emptyList()
        val cacheKey = "artist_related_$artistId"
        getCached<List<ArtistSummary>>(cacheKey)?.let { return@withContext it }
        val root = fetchFromMirrors("/artists/${Uri.encode(artistId)}/related")
        val arr = when (val data = root?.get("data")) {
            is JsonArray -> data
            is JsonObject -> (data["results"] as? JsonArray) ?: (data["artists"] as? JsonArray)
            else -> null
        }
        val list = arr?.mapNotNull { el -> (el as? JsonObject)?.let { parseSaavnArtistSummary(it) } }
            ?.distinctBy { it.id }
            .orEmpty()
        if (list.isNotEmpty()) putCache(cacheKey, list, CacheTtl.ARTIST_ALBUM_MS)
        list
    }

    private fun resolveEditorialPlaylistQuery(vibe: BrowseVibeSpec): String {
        return when (vibe.id) {
            "vibe_trending" -> "Trending Today"
            "vibe_charts" -> "Top 50 India"
            "vibe_viral" -> "Viral Hits India"
            "vibe_new" -> "New Releases Hindi"
            "vibe_hindi" -> "Trending Hindi"
            "vibe_punjabi" -> "Trending Punjabi"
            "vibe_english" -> "Top 50 Global"
            "vibe_gym" -> "Workout Hits"
            "vibe_chill", "vibe_lofi" -> "Hindi Lofi"
            "vibe_party" -> "Bollywood Party Hits"
            "vibe_sad" -> "Best Of Sad Songs Hindi"
            "vibe_2000s", "vibe_90s" -> "2000s Bollywood Hits"
            else -> vibe.query.trim().ifBlank { vibe.title }
        }
    }

    private fun isExcludedCategoryPlaylistTitle(title: String): Boolean {
        val lower = title.lowercase()
        return lower.contains("jukebox") ||
            lower.contains("non stop") ||
            lower.contains("non-stop") ||
            lower.contains("ringtone")
    }

    /**
     * 2-Step Editorial Playlist Hydration for Browse & Vibes category buttons:
     * NEVER calls `/api/search/songs`.
     * - Step A: `GET /api/search/playlists?query={mappedQuery}&limit=5`
     * - Step B: Pick the top 1–2 playlists from `data.results` (skip "Jukebox", "Non Stop", "Ringtone")
     * - Step C: `GET /api/playlists?id={playlistId}&limit=40`
     * - Step D: Merge songs, deduplicate by song ID, and cache in memory for 30 minutes.
     */
    suspend fun fetchVibeTracks(vibe: BrowseVibeSpec): List<SongTrack> = withContext(Dispatchers.IO) {
        val cacheKey = "vibe_tracks_${vibe.id}"
        getFreshCached<List<SongTrack>>(cacheKey)?.let { return@withContext it }

        val mappedQuery = resolveEditorialPlaylistQuery(vibe)
        val encodedQuery = Uri.encode(mappedQuery)

        // Step A: Search editorial playlists for the mapped query
        val searchRoot = fetchFromMirrors("/search/playlists?query=$encodedQuery&limit=5")
        val resultsArr = (searchRoot?.get("data") as? JsonObject)?.get("results") as? JsonArray
        val candidatePlaylists = resultsArr
            ?.mapNotNull { el -> (el as? JsonObject)?.let { parseSaavnPlaylistSummary(it) } }
            ?.distinctBy { it.id }
            .orEmpty()

        // Step B: Pick top 1 or 2 playlists, skipping Jukebox / Non Stop / Ringtone
        val selectedPlaylists = candidatePlaylists
            .filter { it.id.isNotBlank() && !isExcludedCategoryPlaylistTitle(it.title) }
            .take(2)

        if (selectedPlaylists.isEmpty()) {
            return@withContext emptyList()
        }

        // Step C: Hydrate actual songs inside the selected playlists
        val mergedSongs = coroutineScope {
            selectedPlaylists.map { playlist ->
                async {
                    val playlistRoot = fetchFromMirrors("/playlists?id=${Uri.encode(playlist.id)}&limit=40")
                    val dataObj = playlistRoot?.get("data") as? JsonObject
                    val songsArr = dataObj?.get("songs") as? JsonArray
                    songsArr
                        ?.mapNotNull { el -> (el as? JsonObject)?.let { parseSaavnSong(it) } }
                        .orEmpty()
                }
            }.flatMap { it.await() }
        }

        // Step D: Merge, filter playable full tracks, and deduplicate by song ID
        val tracks = mergedSongs
            .filter { !it.isPreviewClip() && it.streamUrl.isNotBlank() }
            .distinctBy { it.id }

        if (tracks.isNotEmpty()) {
            putCache(cacheKey, tracks, CacheTtl.CHARTS_TRENDING_MS) // 30 minutes
        }
        tracks
    }

    /**
     * Paginated song search routed through [UnifiedSearchRepository]:
     * - Sends the user's exact, unmodified query.
     * - Queries Tier 1 (JioSaavn via staggered MirrorRouter) first.
     * - Automatically gap-fills with Tier 2 (Audius) if Tier 1 returns `< 5` songs OR top-3 title
     *   similarity is `< 0.75`, then deduplicates cross-API tracks and re-ranks locally.
     */
    suspend fun searchSongsPaginated(
        query: String,
        page: Int = 0,
        limit: Int = 40,
        allowAudiusGapFill: Boolean = true
    ): PaginatedResult<SongTrack> = withContext(Dispatchers.IO) {
        val cleaned = query.trim()
        if (cleaned.isEmpty()) return@withContext PaginatedResult()
        val apiPage = page + 1
        val cacheKey = "search_songs_p_${cleaned.lowercase()}_${apiPage}_${limit}_$allowAudiusGapFill"
        getCached<PaginatedResult<SongTrack>>(cacheKey)?.let { return@withContext it }

        val res = unifiedSearchRepository.searchSongsPaginated(
            exactQuery = cleaned,
            page = page,
            limit = limit,
            allowAudiusGapFill = allowAudiusGapFill
        )
        if (res.items.isNotEmpty()) {
            putCache(cacheKey, res, CacheTtl.SEARCH_MS)
        }
        res
    }

    suspend fun searchSongs(query: String, limit: Int = 40): List<SongTrack> {
        return searchSongsPaginated(query, page = 0, limit = limit).items
    }

    /**
     * Full-length, key-free Audius fallback API (`https://api.audius.co/v1`) mapped strictly
     * via [AudiusMapper] (never passed into JioSaavn parsers).
     */
    private fun searchAudiusUnifiedTracks(query: String, limit: Int): List<Track> {
        if (mirrorRouter.isInCooldown(audiusBaseUrl)) return emptyList()
        val start = System.currentTimeMillis()
        return try {
            val encoded = Uri.encode(query)
            val url = "$audiusBaseUrl/tracks/search?query=$encoded&app_name=Auralis"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Auralis/1.0 (Android)")
                .build()
            var isRateLimited = false
            var retryAfter: String? = null
            var isServerError = false
            val raw = fastLaunchClient.newCall(req).execute().use { resp ->
                when {
                    resp.code == 429 -> {
                        isRateLimited = true
                        retryAfter = resp.header("Retry-After")
                        null
                    }
                    resp.code in 500..599 -> {
                        isServerError = true
                        null
                    }
                    !resp.isSuccessful -> null
                    else -> resp.body?.string()
                }
            }
            val elapsed = System.currentTimeMillis() - start
            if (isRateLimited) {
                mirrorRouter.recordRateLimit429(audiusBaseUrl, retryAfter, elapsed)
                return emptyList()
            }
            if (isServerError || raw.isNullOrBlank()) {
                mirrorRouter.recordFailure(audiusBaseUrl, elapsed, applyCooldown = isServerError)
                return emptyList()
            }
            val root = json.parseToJsonElement(raw).jsonObject
            val tracks = AudiusMapper.mapTrackSearchResponse(root, audiusBaseUrl, limit)
            mirrorRouter.recordSuccess(audiusBaseUrl, elapsed)
            tracks
        } catch (e: Exception) {
            val hard = e is UnknownHostException || e is SocketTimeoutException
            mirrorRouter.recordFailure(audiusBaseUrl, System.currentTimeMillis() - start, applyCooldown = hard)
            emptyList()
        }
    }

    private fun searchAudiusFullTracks(query: String, limit: Int): List<SongTrack> {
        return searchAudiusUnifiedTracks(query, limit).map { it.toSongTrack() }
    }

    suspend fun searchAlbumsPaginated(
        query: String,
        page: Int = 0,
        limit: Int = 40
    ): PaginatedResult<AlbumSummary> = withContext(Dispatchers.IO) {
        val cleaned = query.trim()
        if (cleaned.isEmpty()) return@withContext PaginatedResult()
        val apiPage = page + 1
        val cacheKey = "search_albums_p_${cleaned.lowercase()}_${apiPage}_$limit"
        getCached<PaginatedResult<AlbumSummary>>(cacheKey)?.let { return@withContext it }

        val encoded = Uri.encode(cleaned)
        val root = fetchFromMirrors("/search/albums?query=$encoded&page=$apiPage&limit=$limit")
        val dataObj = root?.get("data")?.jsonObject
        val total = dataObj?.get("total")?.jsonPrimitive?.intOrNull ?: 0
        val list = dataObj?.get("results")?.jsonArray
            ?.mapNotNull { parseSaavnAlbumSummary(it.jsonObject) }
            ?.distinctBy { it.id }
            .orEmpty()

        val hasMore = list.size >= 8 && (total == 0 || (page + 1) * list.size < total)
        val res = PaginatedResult(
            items = list,
            total = if (total > 0) maxOf(total, list.size) else list.size,
            page = page,
            hasMore = hasMore
        )
        if (list.isNotEmpty()) putCache(cacheKey, res)
        res
    }

    suspend fun searchAlbums(query: String, limit: Int = 20): List<AlbumSummary> {
        return searchAlbumsPaginated(query, page = 0, limit = limit).items
    }

    suspend fun searchArtistsPaginated(
        query: String,
        page: Int = 0,
        limit: Int = 40
    ): PaginatedResult<ArtistSummary> = withContext(Dispatchers.IO) {
        val cleaned = query.trim()
        if (cleaned.isEmpty()) return@withContext PaginatedResult()
        val apiPage = page + 1
        val cacheKey = "search_artists_p_${cleaned.lowercase()}_${apiPage}_$limit"
        getCached<PaginatedResult<ArtistSummary>>(cacheKey)?.let { return@withContext it }

        val encoded = Uri.encode(cleaned)
        val root = fetchFromMirrors("/search/artists?query=$encoded&page=$apiPage&limit=$limit")
        val dataObj = root?.get("data")?.jsonObject
        val total = dataObj?.get("total")?.jsonPrimitive?.intOrNull ?: 0
        val list = dataObj?.get("results")?.jsonArray
            ?.mapNotNull { parseSaavnArtistSummary(it.jsonObject) }
            ?.distinctBy { it.id }
            .orEmpty()

        val hasMore = list.size >= 8 && (total == 0 || (page + 1) * list.size < total)
        val res = PaginatedResult(
            items = list,
            total = if (total > 0) maxOf(total, list.size) else list.size,
            page = page,
            hasMore = hasMore
        )
        if (list.isNotEmpty()) putCache(cacheKey, res)
        res
    }

    suspend fun searchArtists(query: String, limit: Int = 20): List<ArtistSummary> {
        return searchArtistsPaginated(query, page = 0, limit = limit).items
    }

    suspend fun searchPlaylistsPaginated(
        query: String,
        page: Int = 0,
        limit: Int = 40
    ): PaginatedResult<PlaylistSummary> = withContext(Dispatchers.IO) {
        val cleaned = query.trim()
        if (cleaned.isEmpty()) return@withContext PaginatedResult()
        val apiPage = page + 1
        val cacheKey = "search_playlists_p_${cleaned.lowercase()}_${apiPage}_$limit"
        getCached<PaginatedResult<PlaylistSummary>>(cacheKey)?.let { return@withContext it }

        val encoded = Uri.encode(cleaned)
        val root = fetchFromMirrors("/search/playlists?query=$encoded&page=$apiPage&limit=$limit")
        val dataObj = root?.get("data")?.jsonObject
        val total = dataObj?.get("total")?.jsonPrimitive?.intOrNull ?: 0
        val list = dataObj?.get("results")?.jsonArray
            ?.mapNotNull { parseSaavnPlaylistSummary(it.jsonObject) }
            ?.distinctBy { it.id }
            .orEmpty()

        val hasMore = list.size >= 8 && (total == 0 || (page + 1) * list.size < total)
        val res = PaginatedResult(
            items = list,
            total = if (total > 0) maxOf(total, list.size) else list.size,
            page = page,
            hasMore = hasMore
        )
        if (list.isNotEmpty()) putCache(cacheKey, res)
        res
    }

    suspend fun searchPlaylists(query: String, limit: Int = 20): List<PlaylistSummary> {
        return searchPlaylistsPaginated(query, page = 0, limit = limit).items
    }

    suspend fun getSongById(songId: String, bypassCache: Boolean = false): SongTrack? = withContext(Dispatchers.IO) {
        if (songId.startsWith("itunes-") || songId.startsWith("local-") || songId.startsWith("audius-")) {
            return@withContext null
        }
        val cacheKey = "song_$songId"
        if (!bypassCache) {
            getCached<SongTrack>(cacheKey)?.let { return@withContext it }
        }

        val root = fetchFromMirrors("/songs/$songId", bypassCacheUrl = bypassCache)
            ?: fetchFromMirrors("/songs?id=${Uri.encode(songId)}", bypassCacheUrl = bypassCache)
        val dataEl = root?.get("data")
        val firstObj = when (dataEl) {
            is JsonArray -> dataEl.firstOrNull()?.jsonObject
            is JsonObject -> dataEl
            else -> null
        }
        val track = firstObj?.let { parseSaavnSong(it) }?.takeIf { !it.isPreviewClip() }
        if (track != null) {
            putCache(cacheKey, track, CacheTtl.RESOLVED_URL_MS)
            cacheResolvedTrack(songId, track)
        }
        track
    }

    /**
     * Resolves a verified full-length replacement for any 30-second preview clip or truncated
     * runtime stream using cleaned `"$title $primaryArtist"` search, preferring `aac.saavncdn.com`
     * full-length tracks and caching the resolved URL by original track ID for 30 minutes.
     */
    suspend fun resolveFullLengthReplacement(track: SongTrack): SongTrack? = withContext(Dispatchers.IO) {
        if (track.isLocal) return@withContext null
        getCachedResolvedTrack(track.id)?.let { return@withContext it }

        val cleanTitle = cleanSongTitleForLyrics(track.title)
        val primaryArtist = track.artist.split(",", "&", "feat.", "ft.", ignoreCase = true)
            .firstOrNull()?.trim().orEmpty()
        val query = listOf(cleanTitle, primaryArtist).filter { it.isNotBlank() }.joinToString(" ").trim()
        if (query.isBlank()) return@withContext null

        val saavnCandidates = fetchFromMirrors("/search/songs?query=${Uri.encode(query)}&page=1&limit=15")
            ?.get("data")?.jsonObject?.get("results")?.jsonArray
            ?.mapNotNull { parseSaavnSong(it.jsonObject) }
            ?.filter { !it.isPreviewClip() && it.durationSec >= 45 && it.streamUrl.isNotBlank() && !SongTrack.isPreviewOnlyUrl(it.streamUrl) }
            .orEmpty()

        pickBestFullMatch(cleanTitle, primaryArtist, saavnCandidates)?.let {
            cacheResolvedTrack(track.id, it)
            return@withContext it
        }

        // Also try title-only query if artist formatting caused a miss
        if (cleanTitle.length >= 3 && cleanTitle != query) {
            val titleOnlyCandidates = fetchFromMirrors("/search/songs?query=${Uri.encode(cleanTitle)}&page=1&limit=15")
                ?.get("data")?.jsonObject?.get("results")?.jsonArray
                ?.mapNotNull { parseSaavnSong(it.jsonObject) }
                ?.filter { !it.isPreviewClip() && it.durationSec >= 45 && it.streamUrl.isNotBlank() && !SongTrack.isPreviewOnlyUrl(it.streamUrl) }
                .orEmpty()
            pickBestFullMatch(cleanTitle, primaryArtist, titleOnlyCandidates)?.let {
                cacheResolvedTrack(track.id, it)
                return@withContext it
            }
        }

        // 3rd backup: Audius full-length catalog
        val audiusCandidates = searchAudiusFullTracks(query, limit = 10)
            .filter { !it.isPreviewClip() && it.durationSec >= 45 }
        pickBestFullMatch(cleanTitle, primaryArtist, audiusCandidates)?.also {
            cacheResolvedTrack(track.id, it)
        }
    }

    /**
     * Refreshes a failing or truncated stream URL: checks 30m resolved cache, tries fresh
     * `/api/songs/{id}` hydration from fastest healthy mirror, then falls back to cleaned
     * `"$title $primaryArtist"` full-length replacement search (preferring `aac.saavncdn.com`).
     */
    suspend fun refreshFullStreamTrack(track: SongTrack, forceSearchReplacement: Boolean = false): SongTrack? = withContext(Dispatchers.IO) {
        if (track.isLocal) return@withContext null
        if (!forceSearchReplacement) {
            getCachedResolvedTrack(track.id)?.let { return@withContext it }
            if (!track.isPreviewClip() && !track.isAudiusTrack()) {
                getSongById(track.id, bypassCache = true)?.let { refreshed ->
                    if (refreshed.streamUrl.isNotBlank() && !refreshed.isPreviewClip()) {
                        cacheResolvedTrack(track.id, refreshed)
                        return@withContext refreshed
                    }
                }
            }
        }
        resolveFullLengthReplacement(track)
    }

    private fun pickBestFullMatch(
        cleanTitle: String,
        primaryArtist: String,
        candidates: List<SongTrack>
    ): SongTrack? {
        if (candidates.isEmpty()) return null
        val targetTitle = cleanTitle.lowercase()
        val targetArtist = primaryArtist.lowercase()

        val scored = candidates.map { cand ->
            val candTitle = cleanSongTitleForLyrics(cand.title).lowercase()
            val candArtist = cand.artist.lowercase()
            var score = 0
            if (candTitle == targetTitle) score += 60
            else if (candTitle.contains(targetTitle) || targetTitle.contains(candTitle)) score += 35
            if (targetArtist.isNotBlank()) {
                if (candArtist.contains(targetArtist)) score += 30
                else if (targetArtist.split(" ").any { it.length >= 3 && candArtist.contains(it) }) score += 15
            }
            if (cand.durationSec >= 120) score += 18
            else if (cand.durationSec >= 60) score += 10
            if (cand.streamUrl.contains("aac.saavncdn.com", ignoreCase = true)) score += 20
            if (!cand.isAudiusTrack()) score += 10 // Prefer studio Saavn master over indie cover
            cand to score
        }.maxByOrNull { it.second } ?: return null

        return if (scored.second >= 35) scored.first else null
    }

    suspend fun getSongSuggestions(songId: String, fallbackArtist: String = ""): List<SongTrack> = withContext(Dispatchers.IO) {
        val cacheKey = "suggestions_$songId"
        getCached<List<SongTrack>>(cacheKey)?.let { return@withContext it }

        if (!songId.startsWith("itunes-") && !songId.startsWith("local-") && !songId.startsWith("audius-")) {
            val root = fetchFromMirrors("/songs/$songId/suggestions?limit=25", preferEditorial = true)
            val dataArr = root?.get("data") as? JsonArray
            val list = dataArr
                ?.mapNotNull { parseSaavnSong(it.jsonObject) }
                ?.filter { !it.isPreviewClip() }
                ?.distinctBy { it.id }
                .orEmpty()
            if (list.isNotEmpty()) {
                putCache(cacheKey, list, CacheTtl.SUGGESTIONS_MS)
                return@withContext list
            }
        }
        if (fallbackArtist.isNotBlank()) {
            return@withContext searchSongs(fallbackArtist, limit = 25).filter { !it.isPreviewClip() }
        }
        emptyList()
    }

    suspend fun getAlbumDetails(albumId: String): AlbumSummary? = withContext(Dispatchers.IO) {
        val cacheKey = "album_detail_$albumId"
        getCached<AlbumSummary>(cacheKey)?.let { return@withContext it }

        val root = fetchFromMirrors("/albums?id=${Uri.encode(albumId)}")
        val dataObj = root?.get("data") as? JsonObject ?: return@withContext null
        val summary = parseSaavnAlbumSummary(dataObj) ?: return@withContext null
        val songsArr = dataObj["songs"] as? JsonArray
        val songs = songsArr
            ?.mapNotNull { parseSaavnSong(it.jsonObject) }
            ?.filter { !it.isPreviewClip() }
            ?.distinctBy { it.id }
            .orEmpty()
        val result = summary.copy(songs = songs, songCount = if (songs.isNotEmpty()) songs.size else summary.songCount)
        putCache(cacheKey, result, CacheTtl.ARTIST_ALBUM_MS)
        result
    }

    suspend fun getArtistDetails(artistId: String): ArtistSummary? = withContext(Dispatchers.IO) {
        val cacheKey = "artist_detail_$artistId"
        getCached<ArtistSummary>(cacheKey)?.let { return@withContext it }

        val root = fetchFromMirrors("/artists/${Uri.encode(artistId)}")
            ?: fetchFromMirrors("/artists?id=${Uri.encode(artistId)}")
        val dataObj = root?.get("data") as? JsonObject ?: return@withContext null
        val base = parseSaavnArtistSummary(dataObj) ?: return@withContext null
        val topSongs = (dataObj["topSongs"] as? JsonArray)
            ?.mapNotNull { parseSaavnSong(it.jsonObject) }
            ?.filter { !it.isPreviewClip() }
            ?.distinctBy { it.id }
            .orEmpty()
        val topAlbums = (dataObj["topAlbums"] as? JsonArray)
            ?.mapNotNull { parseSaavnAlbumSummary(it.jsonObject) }
            ?.distinctBy { it.id }
            .orEmpty()
        val full = base.copy(topSongs = topSongs, albums = topAlbums)
        putCache(cacheKey, full, CacheTtl.ARTIST_ALBUM_MS)
        full
    }

    /**
     * Fetches paginated songs for an artist via `/artists/{id}/songs?page={p}`
     * with automatic fallback to paginated song search by artist name.
     */
    suspend fun getArtistSongsPaginated(
        artistId: String,
        artistName: String,
        page: Int = 0
    ): PaginatedResult<SongTrack> = withContext(Dispatchers.IO) {
        val cacheKey = "artist_songs_${artistId}_${artistName.lowercase()}_$page"
        getCached<PaginatedResult<SongTrack>>(cacheKey)?.let { return@withContext it }

        if (artistId.isNotBlank() && artistId.all { it.isDigit() }) {
            val root = fetchFromMirrors("/artists/${Uri.encode(artistId)}/songs?page=$page")
            val dataObj = root?.get("data") as? JsonObject
            val total = dataObj?.get("total")?.jsonPrimitive?.intOrNull ?: 0
            val songsArr = (dataObj?.get("songs") as? JsonArray) ?: (dataObj?.get("results") as? JsonArray)
            val songs = songsArr
                ?.mapNotNull { parseSaavnSong(it.jsonObject) }
                ?.filter { !it.isPreviewClip() }
                ?.distinctBy { it.id }
                .orEmpty()
            if (songs.isNotEmpty()) {
                val hasMore = songs.size >= 8 && (total == 0 || (page + 1) * songs.size < total)
                val res = PaginatedResult(
                    items = songs,
                    total = if (total > 0) total else songs.size,
                    page = page,
                    hasMore = hasMore
                )
                putCache(cacheKey, res, CacheTtl.ARTIST_ALBUM_MS)
                return@withContext res
            }
        }

        // Fallback to paginated song search by artist name
        if (artistName.isNotBlank()) {
            val fallback = searchSongsPaginated(artistName, page = page, limit = 40)
            putCache(cacheKey, fallback)
            return@withContext fallback
        }
        PaginatedResult(page = page, hasMore = false)
    }

    /**
     * Fetches paginated albums for an artist via `/artists/{id}/albums?page={p}`
     * with automatic fallback to paginated album search by artist name.
     */
    suspend fun getArtistAlbumsPaginated(
        artistId: String,
        artistName: String,
        page: Int = 0
    ): PaginatedResult<AlbumSummary> = withContext(Dispatchers.IO) {
        val cacheKey = "artist_albums_${artistId}_${artistName.lowercase()}_$page"
        getCached<PaginatedResult<AlbumSummary>>(cacheKey)?.let { return@withContext it }

        if (artistId.isNotBlank() && artistId.all { it.isDigit() }) {
            val root = fetchFromMirrors("/artists/${Uri.encode(artistId)}/albums?page=$page")
            val dataObj = root?.get("data") as? JsonObject
            val total = dataObj?.get("total")?.jsonPrimitive?.intOrNull ?: 0
            val albumsArr = (dataObj?.get("albums") as? JsonArray) ?: (dataObj?.get("results") as? JsonArray)
            val albums = albumsArr?.mapNotNull { parseSaavnAlbumSummary(it.jsonObject) }?.distinctBy { it.id }.orEmpty()
            if (albums.isNotEmpty()) {
                val hasMore = albums.size >= 8 && (total == 0 || (page + 1) * albums.size < total)
                val res = PaginatedResult(
                    items = albums,
                    total = if (total > 0) total else albums.size,
                    page = page,
                    hasMore = hasMore
                )
                putCache(cacheKey, res, CacheTtl.ARTIST_ALBUM_MS)
                return@withContext res
            }
        }

        if (artistName.isNotBlank()) {
            val fallback = searchAlbumsPaginated(artistName, page = page, limit = 40)
            putCache(cacheKey, fallback)
            return@withContext fallback
        }
        PaginatedResult(page = page, hasMore = false)
    }

    /**
     * Requests up to 100 tracks per page for a Playlist (`/playlists?id={id}&page={p}&limit=100`).
     */
    suspend fun getPlaylistDetailsPaginated(
        playlistId: String,
        page: Int = 0,
        limit: Int = 100
    ): PlaylistSummary? = withContext(Dispatchers.IO) {
        val apiPage = page + 1
        val cacheKey = "playlist_detail_${playlistId}_${apiPage}_$limit"
        getCached<PlaylistSummary>(cacheKey)?.let { return@withContext it }

        val root = fetchFromMirrors("/playlists?id=${Uri.encode(playlistId)}&page=$apiPage&limit=$limit")
            ?: fetchFromMirrors("/playlists?id=${Uri.encode(playlistId)}&limit=$limit")
        val dataObj = root?.get("data") as? JsonObject ?: return@withContext null
        val base = parseSaavnPlaylistSummary(dataObj) ?: return@withContext null
        val songs = (dataObj["songs"] as? JsonArray)
            ?.mapNotNull { parseSaavnSong(it.jsonObject) }
            ?.filter { !it.isPreviewClip() }
            ?.distinctBy { it.id }
            .orEmpty()
        val totalSongCount = maxOf(base.songCount, songs.size)
        val full = base.copy(songs = songs, songCount = totalSongCount)
        putCache(cacheKey, full, CacheTtl.VIBES_PLAYLISTS_MS)
        full
    }

    suspend fun getPlaylistDetails(playlistId: String): PlaylistSummary? {
        return getPlaylistDetailsPaginated(playlistId, page = 0, limit = 100)
    }

    // 3-Stage Cascaded LRCLIB Synced Lyrics Fetcher
    suspend fun fetchLyrics(track: SongTrack): LyricsResult = withContext(Dispatchers.IO) {
        if (track.isLocal) {
            return@withContext LyricsResult(track.id, isSynced = false, lines = emptyList())
        }
        val cacheKey = "lyrics_${track.id}"
        getCached<LyricsResult>(cacheKey)?.let { return@withContext it }

        val cleanedTitle = cleanSongTitleForLyrics(track.title)
        val primaryArtist = track.artist.split(",", "&", "feat.", "ft.", ignoreCase = true)
            .firstOrNull()?.trim().orEmpty()
        val duration = track.durationSec

        val ua = "Auralis/1.0"
        // Call 1: /api/get?track_name={title}&artist_name={artist}&duration={sec}
        if (cleanedTitle.isNotBlank() && primaryArtist.isNotBlank() && duration > 0) {
            val url1 = "https://lrclib.net/api/get?track_name=${Uri.encode(cleanedTitle)}&artist_name=${Uri.encode(primaryArtist)}&duration=$duration"
            parseLrclibSingleResponse(track.id, executeGet(url1, ua))?.let {
                putCache(cacheKey, it)
                return@withContext it
            }
        }

        // Call 2: /api/search?q={title} {artist} (prefers first result with syncedLyrics)
        if (cleanedTitle.isNotBlank()) {
            val q = "$cleanedTitle $primaryArtist".trim()
            val url2 = "https://lrclib.net/api/search?q=${Uri.encode(q)}"
            parseLrclibSearchArrayResponse(track.id, executeGet(url2, ua))?.let {
                putCache(cacheKey, it)
                return@withContext it
            }
        }

        // Call 3: /api/search?track_name={title}
        if (cleanedTitle.isNotBlank()) {
            val url3 = "https://lrclib.net/api/search?track_name=${Uri.encode(cleanedTitle)}"
            parseLrclibSearchArrayResponse(track.id, executeGet(url3, ua))?.let {
                putCache(cacheKey, it)
                return@withContext it
            }
        }

        LyricsResult(track.id, isSynced = false, lines = emptyList())
    }

    fun cleanSongTitleForLyrics(rawTitle: String): String {
        val decoded = decodeHtmlEntities(rawTitle)
        return decoded
            .replace(Regex("\\s*\\((?:From|feat\\.|ft\\.|Remix|Original|Official|Motion Picture|Live|Version)[^)]*\\)", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s*\\[(?:From|feat\\.|ft\\.|Remix|Official)[^]]*\\]", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s*-\\s*(?:From|Remix|Live).*$", RegexOption.IGNORE_CASE), "")
            .trim()
            .ifBlank { decoded }
    }

    private fun parseLrclibSingleResponse(trackId: String, rawJson: String?): LyricsResult? {
        if (rawJson.isNullOrBlank()) return null
        return try {
            val obj = json.parseToJsonElement(rawJson).jsonObject
            extractLyricsFromObj(trackId, obj)
        } catch (_: Exception) {
            null
        }
    }

    private fun parseLrclibSearchArrayResponse(trackId: String, rawJson: String?): LyricsResult? {
        if (rawJson.isNullOrBlank()) return null
        return try {
            val arr = json.parseToJsonElement(rawJson) as? JsonArray ?: return null
            if (arr.isEmpty()) return null
            for (el in arr) {
                val obj = el.jsonObject
                val synced = obj["syncedLyrics"]?.jsonPrimitive?.contentOrNull
                if (!synced.isNullOrBlank()) {
                    extractLyricsFromObj(trackId, obj)?.let { return it }
                }
            }
            for (el in arr) {
                extractLyricsFromObj(trackId, el.jsonObject)?.let { return it }
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun extractLyricsFromObj(trackId: String, obj: JsonObject): LyricsResult? {
        val synced = obj["syncedLyrics"]?.jsonPrimitive?.contentOrNull
        val plain = obj["plainLyrics"]?.jsonPrimitive?.contentOrNull.orEmpty()
        if (!synced.isNullOrBlank()) {
            val parsedLines = parseLrcLines(synced)
            if (parsedLines.isNotEmpty()) {
                return LyricsResult(
                    trackId = trackId,
                    isSynced = true,
                    lines = parsedLines,
                    plainLyrics = plain
                )
            }
        }
        if (plain.isNotBlank()) {
            val plainLines = plain.lines()
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .mapIndexed { index, s -> LyricLine(timestampMs = index * 4000L, text = s) }
            if (plainLines.isNotEmpty()) {
                return LyricsResult(
                    trackId = trackId,
                    isSynced = false,
                    lines = plainLines,
                    plainLyrics = plain
                )
            }
        }
        return null
    }

    private val lrcRegex = Regex("\\[(\\d{1,2}):(\\d{2})(?:\\.(\\d{1,3}))?\\]\\s*(.*)")

    fun parseLrcLines(syncedLrc: String): List<LyricLine> {
        val result = mutableListOf<LyricLine>()
        for (rawLine in syncedLrc.lines()) {
            val match = lrcRegex.find(rawLine.trim()) ?: continue
            val min = match.groupValues[1].toLongOrNull() ?: 0L
            val sec = match.groupValues[2].toLongOrNull() ?: 0L
            val fracStr = match.groupValues[3]
            val millis = when (fracStr.length) {
                1 -> (fracStr.toLongOrNull() ?: 0L) * 100L
                2 -> (fracStr.toLongOrNull() ?: 0L) * 10L
                3 -> fracStr.toLongOrNull() ?: 0L
                else -> 0L
            }
            val text = decodeHtmlEntities(match.groupValues[4]).trim()
            if (text.isNotEmpty()) {
                val totalMs = (min * 60_000L) + (sec * 1_000L) + millis
                result.add(LyricLine(timestampMs = totalMs, text = text))
            }
        }
        return result.sortedBy { it.timestampMs }
    }

    // JSON Helpers for Saavn Mirrors (delegated strictly to isolated JioSaavnMapper)
    private fun parseSaavnSong(obj: JsonObject): SongTrack? {
        return JioSaavnMapper.mapSongObject(obj, mirrorRouter.sourceForHost(activeMirror))?.toSongTrack()
    }

    private fun extractSongsDeep(element: JsonElement?): List<SongTrack> {
        if (element == null) return emptyList()
        val out = mutableListOf<SongTrack>()
        when (element) {
            is JsonArray -> element.forEach { el ->
                val obj = el as? JsonObject ?: return@forEach
                val parsed = parseSaavnSong(obj)
                if (parsed != null) out.add(parsed)
                else {
                    out.addAll(extractSongsDeep(obj["songs"]))
                    out.addAll(extractSongsDeep(obj["results"]))
                }
            }
            is JsonObject -> {
                out.addAll(extractSongsDeep(element["songs"]))
                out.addAll(extractSongsDeep(element["results"]))
                out.addAll(extractSongsDeep(element["tracks"]))
                if (out.isEmpty()) parseSaavnSong(element)?.let { out.add(it) }
            }
            else -> {}
        }
        return out
    }

    private fun extractPlaylistsDeep(element: JsonElement?): List<PlaylistSummary> {
        if (element == null) return emptyList()
        val out = mutableListOf<PlaylistSummary>()
        when (element) {
            is JsonArray -> element.forEach { el ->
                val obj = el as? JsonObject ?: return@forEach
                val type = obj["type"]?.jsonPrimitive?.contentOrNull.orEmpty().lowercase()
                if (type.isBlank() || type.contains("playlist") || type.contains("chart")) {
                    parseSaavnPlaylistSummary(obj)?.let { out.add(it) }
                }
            }
            is JsonObject -> {
                out.addAll(extractPlaylistsDeep(element["playlists"]))
                out.addAll(extractPlaylistsDeep(element["results"]))
                out.addAll(extractPlaylistsDeep(element["charts"]))
            }
            else -> {}
        }
        return out
    }

    private fun extractTagNames(element: JsonElement?): List<String> {
        if (element == null) return emptyList()
        val out = mutableListOf<String>()
        when (element) {
            is JsonArray -> element.forEach { el ->
                when (el) {
                    is JsonObject -> {
                        val name = decodeHtmlEntities(
                            el["name"]?.jsonPrimitive?.contentOrNull
                                ?: el["title"]?.jsonPrimitive?.contentOrNull
                        )
                        if (name.isNotBlank()) out.add(name)
                    }
                    else -> {
                        val s = decodeHtmlEntities(el.jsonPrimitive.contentOrNull)
                        if (s.isNotBlank()) out.add(s)
                    }
                }
            }
            is JsonObject -> {
                out.addAll(extractTagNames(element["moods"]))
                out.addAll(extractTagNames(element["genres"]))
                out.addAll(extractTagNames(element["results"]))
            }
            else -> {}
        }
        return out.distinct()
    }

    private fun parseSaavnAlbumSummary(obj: JsonObject): AlbumSummary? {
        val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return null
        val title = decodeHtmlEntities(
            obj["name"]?.jsonPrimitive?.contentOrNull
                ?: obj["title"]?.jsonPrimitive?.contentOrNull
        )
        if (title.isBlank()) return null
        val artistsObj = obj["artists"] as? JsonObject
        val primaryArr = artistsObj?.get("primary") as? JsonArray
        val artist = primaryArr?.mapNotNull {
            decodeHtmlEntities(it.jsonObject["name"]?.jsonPrimitive?.contentOrNull)
        }?.joinToString(", ")?.takeIf { it.isNotBlank() }
            ?: decodeHtmlEntities(obj["artist"]?.jsonPrimitive?.contentOrNull ?: "Various Artists")

        val image = extractBestImageUrl(obj["image"])
        val year = obj["year"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val songCount = obj["songCount"]?.jsonPrimitive?.intOrNull ?: 0
        return AlbumSummary(
            id = id,
            title = title,
            artist = artist,
            artworkUrl = image,
            year = year,
            songCount = songCount
        )
    }

    private fun parseSaavnArtistSummary(obj: JsonObject): ArtistSummary? {
        val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return null
        val name = decodeHtmlEntities(
            obj["name"]?.jsonPrimitive?.contentOrNull
                ?: obj["title"]?.jsonPrimitive?.contentOrNull
        )
        if (name.isBlank()) return null
        val image = extractBestImageUrl(obj["image"])
        val role = decodeHtmlEntities(obj["role"]?.jsonPrimitive?.contentOrNull ?: "Artist")
        return ArtistSummary(
            id = id,
            name = name,
            artworkUrl = image,
            subtitle = role.replaceFirstChar { it.uppercase() }
        )
    }

    private fun parseSaavnPlaylistSummary(obj: JsonObject): PlaylistSummary? {
        val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return null
        val title = decodeHtmlEntities(
            obj["name"]?.jsonPrimitive?.contentOrNull
                ?: obj["title"]?.jsonPrimitive?.contentOrNull
        )
        if (title.isBlank()) return null
        val subtitle = decodeHtmlEntities(
            obj["description"]?.jsonPrimitive?.contentOrNull
                ?: obj["subtitle"]?.jsonPrimitive?.contentOrNull
                ?: "Featured Playlist"
        )
        val image = extractBestImageUrl(obj["image"])
        val songCount = obj["songCount"]?.jsonPrimitive?.intOrNull ?: 0
        return PlaylistSummary(
            id = id,
            title = title,
            subtitle = subtitle,
            artworkUrl = image,
            songCount = songCount
        )
    }

    private fun extractBestImageUrl(element: JsonElement?): String {
        if (element == null) return ""
        return try {
            when (element) {
                is JsonArray -> {
                    val lastObj = element.lastOrNull()?.jsonObject
                    val raw = lastObj?.get("url")?.jsonPrimitive?.contentOrNull
                        ?: lastObj?.get("link")?.jsonPrimitive?.contentOrNull
                    forceHttps(raw)
                }
                is JsonObject -> {
                    forceHttps(
                        element["url"]?.jsonPrimitive?.contentOrNull
                            ?: element["link"]?.jsonPrimitive?.contentOrNull
                    )
                }
                else -> forceHttps(element.jsonPrimitive.contentOrNull)
            }
        } catch (_: Exception) {
            ""
        }
    }

    private fun extractDownloadLinks(element: JsonElement?): List<DownloadLink> {
        if (element == null) return emptyList()
        return try {
            when (element) {
                is JsonArray -> {
                    element.mapNotNull { item ->
                        val o = item.jsonObject
                        val q = o["quality"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        val u = forceHttps(
                            o["url"]?.jsonPrimitive?.contentOrNull
                                ?: o["link"]?.jsonPrimitive?.contentOrNull
                        )
                        if (u.isNotBlank() && !SongTrack.isPreviewOnlyUrl(u)) DownloadLink(q, u) else null
                    }
                }
                else -> {
                    val u = forceHttps(element.jsonPrimitive.contentOrNull)
                    if (u.isNotBlank() && !SongTrack.isPreviewOnlyUrl(u)) listOf(DownloadLink("320kbps", u)) else emptyList()
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
