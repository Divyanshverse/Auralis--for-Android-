package com.example.network

import android.content.Context
import android.net.Uri
import com.example.model.AlbumSummary
import com.example.model.ArtistSummary
import com.example.model.DownloadLink
import com.example.model.LyricLine
import com.example.model.LyricsResult
import com.example.model.PlaylistSummary
import com.example.model.SongTrack
import kotlinx.coroutines.Dispatchers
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
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.ConcurrentHashMap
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
        .connectTimeout(5000, TimeUnit.MILLISECONDS)
        .readTimeout(6000, TimeUnit.MILLISECONDS)
        .writeTimeout(5000, TimeUnit.MILLISECONDS)
        .cache(Cache(httpCacheDir, 15L * 1024L * 1024L)) // 15MB HTTP disk cache
        .retryOnConnectionFailure(true)
        .build()

    // 10 min TTL in-memory cache
    private data class CacheEntry<T>(val data: T, val expiresAt: Long)
    private val memoryCache = ConcurrentHashMap<String, CacheEntry<Any>>()
    private val ttlMs = 10L * 60L * 1000L

    @Suppress("UNCHECKED_CAST")
    private fun <T : Any> getCached(key: String): T? {
        val entry = memoryCache[key] ?: return null
        if (System.currentTimeMillis() > entry.expiresAt) {
            memoryCache.remove(key)
            return null
        }
        return entry.data as? T
    }

    private fun <T : Any> putCache(key: String, value: T) {
        memoryCache[key] = CacheEntry(value, System.currentTimeMillis() + ttlMs)
    }

    fun clearMemoryAndHttpCache() {
        memoryCache.clear()
        try {
            okHttpClient.cache?.evictAll()
        } catch (_: Exception) {
        }
    }

    // Mirrors in strict priority order
    private val saavnMirrors = listOf(
        "https://saavnx.vercel.app/api",
        "https://saavn.sumit.co/api"
    )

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

    private fun fetchFromMirrors(pathAndQuery: String): JsonObject? {
        for (base in saavnMirrors) {
            val raw = executeGet("$base$pathAndQuery") ?: continue
            try {
                val root = json.parseToJsonElement(raw).jsonObject
                val success = root["success"]?.jsonPrimitive?.contentOrNull
                if (success == "true" || root.containsKey("data")) {
                    return root
                }
            } catch (_: Exception) {
            }
        }
        return null
    }

    /**
     * Paginated song search (`page` is 0-based in our ViewModel; Saavn mirrors accept `page=0` or `page=1+`).
     * Note: On `saavn.sumit.co` / `saavnx.vercel.app`, `page=0` and `page=1` can sometimes return the first slice,
     * so we map logical page 0 -> API page 1, logical page 1 -> API page 2, etc., while also passing `page` cleanly
     * and deduplicating by ID in the ViewModel.
     */
    suspend fun searchSongsPaginated(
        query: String,
        page: Int = 0,
        limit: Int = 40
    ): PaginatedResult<SongTrack> = withContext(Dispatchers.IO) {
        val cleaned = query.trim()
        if (cleaned.isEmpty()) return@withContext PaginatedResult()
        val apiPage = page + 1
        val cacheKey = "search_songs_p_${cleaned.lowercase()}_${apiPage}_$limit"
        getCached<PaginatedResult<SongTrack>>(cacheKey)?.let { return@withContext it }

        val encoded = Uri.encode(cleaned)
        val root = fetchFromMirrors("/search/songs?query=$encoded&page=$apiPage&limit=$limit")
        val dataObj = root?.get("data")?.jsonObject
        val total = dataObj?.get("total")?.jsonPrimitive?.intOrNull ?: 0
        val results = dataObj?.get("results")?.jsonArray
            ?.mapNotNull { parseSaavnSong(it.jsonObject) }
            ?.filter { it.streamUrl.isNotBlank() || it.downloadLinks.isNotEmpty() }
            ?.distinctBy { it.id }
            .orEmpty()

        if (results.isNotEmpty()) {
            val loadedSoFarEstimate = (page + 1) * results.size
            val hasMore = results.size >= 8 && (total == 0 || loadedSoFarEstimate < total)
            val res = PaginatedResult(
                items = results,
                total = if (total > 0) maxOf(total, results.size) else results.size,
                page = page,
                hasMore = hasMore
            )
            putCache(cacheKey, res)
            return@withContext res
        }

        // Fallback 3: iTunes Search API (only on first page if Saavn mirrors fail)
        if (page == 0) {
            val itunesTracks = searchItunesFallback(cleaned, limit).distinctBy { it.id }
            val res = PaginatedResult(
                items = itunesTracks,
                total = itunesTracks.size,
                page = 0,
                hasMore = false
            )
            if (itunesTracks.isNotEmpty()) putCache(cacheKey, res)
            return@withContext res
        }

        PaginatedResult(page = page, hasMore = false)
    }

    suspend fun searchSongs(query: String, limit: Int = 40): List<SongTrack> {
        return searchSongsPaginated(query, page = 0, limit = limit).items
    }

    private fun searchItunesFallback(query: String, limit: Int): List<SongTrack> {
        return try {
            val encoded = Uri.encode(query)
            val raw = executeGet("https://itunes.apple.com/search?term=$encoded&entity=song&limit=$limit")
                ?: return emptyList()
            val root = json.parseToJsonElement(raw).jsonObject
            val arr = root["results"]?.jsonArray ?: return emptyList()
            arr.mapNotNull { el ->
                val obj = el.jsonObject
                val trackId = obj["trackId"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
                val previewUrl = forceHttps(obj["previewUrl"]?.jsonPrimitive?.contentOrNull)
                if (previewUrl.isBlank()) return@mapNotNull null
                val title = decodeHtmlEntities(obj["trackName"]?.jsonPrimitive?.contentOrNull)
                val artist = decodeHtmlEntities(obj["artistName"]?.jsonPrimitive?.contentOrNull)
                val album = decodeHtmlEntities(obj["collectionName"]?.jsonPrimitive?.contentOrNull)
                val rawArt = forceHttps(obj["artworkUrl100"]?.jsonPrimitive?.contentOrNull)
                val hiResArt = rawArt.replace("100x100bb", "500x500bb")
                val timeMs = obj["trackTimeMillis"]?.jsonPrimitive?.longOrNull ?: 30_000L
                val year = obj["releaseDate"]?.jsonPrimitive?.contentOrNull?.take(4).orEmpty()
                SongTrack(
                    id = "itunes-$trackId",
                    title = title.ifBlank { "Unknown Track" },
                    artist = artist.ifBlank { "Unknown Artist" },
                    album = album,
                    artworkUrl = hiResArt,
                    durationSec = (timeMs / 1000L).toInt().coerceAtLeast(15),
                    streamUrl = previewUrl,
                    downloadLinks = listOf(DownloadLink("320kbps", previewUrl)),
                    year = year
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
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

    suspend fun getSongById(songId: String): SongTrack? = withContext(Dispatchers.IO) {
        if (songId.startsWith("itunes-") || songId.startsWith("local-")) return@withContext null
        val cacheKey = "song_$songId"
        getCached<SongTrack>(cacheKey)?.let { return@withContext it }

        val root = fetchFromMirrors("/songs/$songId")
        val dataEl = root?.get("data")
        val firstObj = when (dataEl) {
            is JsonArray -> dataEl.firstOrNull()?.jsonObject
            is JsonObject -> dataEl
            else -> null
        }
        val track = firstObj?.let { parseSaavnSong(it) }
        if (track != null) putCache(cacheKey, track)
        track
    }

    suspend fun getSongSuggestions(songId: String, fallbackArtist: String = ""): List<SongTrack> = withContext(Dispatchers.IO) {
        val cacheKey = "suggestions_$songId"
        getCached<List<SongTrack>>(cacheKey)?.let { return@withContext it }

        if (!songId.startsWith("itunes-") && !songId.startsWith("local-")) {
            val root = fetchFromMirrors("/songs/$songId/suggestions?limit=25")
            val dataArr = root?.get("data") as? JsonArray
            val list = dataArr?.mapNotNull { parseSaavnSong(it.jsonObject) }?.distinctBy { it.id }.orEmpty()
            if (list.isNotEmpty()) {
                putCache(cacheKey, list)
                return@withContext list
            }
        }
        if (fallbackArtist.isNotBlank()) {
            return@withContext searchSongs(fallbackArtist, limit = 25)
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
        val songs = songsArr?.mapNotNull { parseSaavnSong(it.jsonObject) }?.distinctBy { it.id }.orEmpty()
        val result = summary.copy(songs = songs, songCount = if (songs.isNotEmpty()) songs.size else summary.songCount)
        putCache(cacheKey, result)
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
            ?.distinctBy { it.id }
            .orEmpty()
        val topAlbums = (dataObj["topAlbums"] as? JsonArray)
            ?.mapNotNull { parseSaavnAlbumSummary(it.jsonObject) }
            ?.distinctBy { it.id }
            .orEmpty()
        val full = base.copy(topSongs = topSongs, albums = topAlbums)
        putCache(cacheKey, full)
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
            val songs = songsArr?.mapNotNull { parseSaavnSong(it.jsonObject) }?.distinctBy { it.id }.orEmpty()
            if (songs.isNotEmpty()) {
                val hasMore = songs.size >= 8 && (total == 0 || (page + 1) * songs.size < total)
                val res = PaginatedResult(
                    items = songs,
                    total = if (total > 0) total else songs.size,
                    page = page,
                    hasMore = hasMore
                )
                putCache(cacheKey, res)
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
                putCache(cacheKey, res)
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
            ?.distinctBy { it.id }
            .orEmpty()
        val totalSongCount = maxOf(base.songCount, songs.size)
        val full = base.copy(songs = songs, songCount = totalSongCount)
        putCache(cacheKey, full)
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

    // JSON Helpers for Saavn Mirrors
    private fun parseSaavnSong(obj: JsonObject): SongTrack? {
        val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return null
        val title = decodeHtmlEntities(
            obj["name"]?.jsonPrimitive?.contentOrNull
                ?: obj["title"]?.jsonPrimitive?.contentOrNull
        )
        if (title.isBlank()) return null

        var artistName = ""
        var primaryArtistId = ""
        val artistsObj = obj["artists"] as? JsonObject
        val primaryArr = artistsObj?.get("primary") as? JsonArray
        if (!primaryArr.isNullOrEmpty()) {
            artistName = primaryArr.mapNotNull {
                decodeHtmlEntities(it.jsonObject["name"]?.jsonPrimitive?.contentOrNull)
            }.filter { it.isNotBlank() }.joinToString(", ")
            primaryArtistId = primaryArr.firstOrNull()?.jsonObject?.get("id")?.jsonPrimitive?.contentOrNull.orEmpty()
        }
        if (artistName.isBlank()) {
            artistName = decodeHtmlEntities(
                obj["primaryArtists"]?.jsonPrimitive?.contentOrNull
                    ?: obj["subtitle"]?.jsonPrimitive?.contentOrNull
                    ?: "Unknown Artist"
            )
        }

        val albumObj = obj["album"] as? JsonObject
        val albumName = decodeHtmlEntities(albumObj?.get("name")?.jsonPrimitive?.contentOrNull.orEmpty())
        val albumId = albumObj?.get("id")?.jsonPrimitive?.contentOrNull.orEmpty()

        val artworkUrl = extractBestImageUrl(obj["image"])
        val durationSec = obj["duration"]?.jsonPrimitive?.intOrNull
            ?: obj["duration"]?.jsonPrimitive?.contentOrNull?.toIntOrNull()
            ?: 0
        val year = obj["year"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val language = obj["language"]?.jsonPrimitive?.contentOrNull.orEmpty()

        val downloadLinks = extractDownloadLinks(obj["downloadUrl"])
        val bestStreamUrl = when {
            downloadLinks.isNotEmpty() -> {
                val order = listOf("320kbps", "160kbps", "96kbps", "48kbps")
                var picked = ""
                for (q in order) {
                    val match = downloadLinks.firstOrNull { it.quality.equals(q, ignoreCase = true) && it.url.isNotBlank() }
                    if (match != null) {
                        picked = match.url
                        break
                    }
                }
                picked.ifBlank { downloadLinks.last().url }
            }
            else -> ""
        }
        if (bestStreamUrl.isBlank()) return null

        return SongTrack(
            id = id,
            title = title,
            artist = artistName.ifBlank { "Unknown Artist" },
            artistId = primaryArtistId,
            album = albumName,
            albumId = albumId,
            artworkUrl = artworkUrl,
            durationSec = durationSec,
            streamUrl = bestStreamUrl,
            downloadLinks = downloadLinks,
            year = year,
            language = language
        )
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
                        if (u.isNotBlank()) DownloadLink(q, u) else null
                    }
                }
                else -> {
                    val u = forceHttps(element.jsonPrimitive.contentOrNull)
                    if (u.isNotBlank()) listOf(DownloadLink("320kbps", u)) else emptyList()
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
