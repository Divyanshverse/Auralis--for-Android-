package com.example.network

import android.net.Uri
import com.example.model.SongTrack
import com.example.network.adapters.JioSaavnMapper
import com.example.network.adapters.Track
import com.example.network.adapters.TrackSource
import kotlin.math.max
import kotlin.math.min

/**
 * Cross-API Search Aggregation & Deduplication Engine.
 * 1) Sends the user's EXACT, unmodified query (never stuffs multiple artists).
 * 2) Queries Tier 1 (JioSaavn via staggered MirrorRouter) first.
 * 3) Automatically gap-fills with Tier 2 (Audius) when Tier 1 returns `< 5` songs OR none
 *    of the top 3 results has a title similarity `>= 0.75` to the query.
 * 4) Optionally blends Tier 3 (Jamendo) for Lo-Fi/Study/Focus vibes when configured.
 * 5) Deduplicates cross-API tracks by normalized title + primary artist, keeping the highest
 *    quality verified full-length master, then re-ranks locally.
 */
class UnifiedSearchRepository(
    private val mirrorRouter: MirrorRouter,
    private val audiusSearcher: suspend (String, Int) -> List<Track>,
    private val jamendoSearcher: (suspend (String, Int) -> List<Track>)? = null
) {
    suspend fun searchTracks(
        exactQuery: String,
        page: Int = 0,
        limit: Int = 40,
        allowAudiusGapFill: Boolean = true
    ): Pair<List<Track>, Int> {
        val query = exactQuery.trim()
        if (query.isEmpty()) return emptyList<Track>() to 0
        val apiPage = page + 1

        // Tier 1: JioSaavn (staggered primary -> backup mirror with 450ms hedge + coalescing)
        val routed = mirrorRouter.fetchStaggeredJson(
            pathAndQuery = "/search/songs?query=${Uri.encode(query)}&page=$apiPage&limit=$limit"
        )
        val (tier1Tracks, tier1Total) = if (routed != null) {
            JioSaavnMapper.mapSearchSongs(routed.root, routed.source)
        } else {
            emptyList<Track>() to 0
        }

        val aggregated = mutableListOf<Track>()
        aggregated.addAll(tier1Tracks)

        // Tier 2: Automatic Audius gap-fill on page 0
        // - For explicit user search: gap-fill if Tier 1 returns < 5 songs OR top-3 title similarity < 0.75
        // - For Home mood/vibe shelves: only fall back to Audius if Tier 1 returned 0 songs
        if (page == 0) {
            val needsAudiusGapFill = if (allowAudiusGapFill) {
                val top3BestSimilarity = tier1Tracks.take(3).maxOfOrNull { track ->
                    maxOf(
                        computeTitleSimilarity(query, track.cleanTitle),
                        computeTitleSimilarity(query, track.title)
                    )
                } ?: 0.0
                tier1Tracks.size < MIN_TIER1_RESULTS || top3BestSimilarity < MIN_TITLE_SIMILARITY
            } else {
                tier1Tracks.isEmpty()
            }

            if (needsAudiusGapFill) {
                val audiusTracks = audiusSearcher(query, limit)
                aggregated.addAll(audiusTracks)
            }

            // Tier 3 (optional): Jamendo for Lo-Fi / Study / Focus vibes if configured
            if (jamendoSearcher != null && isFocusOrLofiQuery(query)) {
                val jamendoTracks = jamendoSearcher.invoke(query, min(limit, 15))
                aggregated.addAll(jamendoTracks)
            }
        }

        val deduped = deduplicateTracks(aggregated)
        val songMap = deduped.associateBy { it.id }
        val rankedIds = SearchRanker.rankSongs(query, deduped.map { it.toSongTrack() }).map { it.id }
        val rankedTracks = rankedIds.mapNotNull { songMap[it] }
        val total = max(tier1Total, rankedTracks.size)
        return rankedTracks to total
    }

    suspend fun searchSongsPaginated(
        exactQuery: String,
        page: Int = 0,
        limit: Int = 40,
        allowAudiusGapFill: Boolean = true
    ): PaginatedResult<SongTrack> {
        val (tracks, total) = searchTracks(
            exactQuery = exactQuery,
            page = page,
            limit = limit,
            allowAudiusGapFill = allowAudiusGapFill
        )
        val songs = tracks.map { it.toSongTrack() }.filter { !it.isPreviewClip() }
        val loadedEstimate = (page + 1) * songs.size
        val hasMore = songs.size >= 8 && (total == 0 || loadedEstimate < total) &&
            tracks.any { it.source == TrackSource.JIOSAAVN_PRIMARY || it.source == TrackSource.JIOSAAVN_MIRROR }
        return PaginatedResult(
            items = songs,
            total = if (total > 0) max(total, songs.size) else songs.size,
            page = page,
            hasMore = hasMore
        )
    }

    fun deduplicateTracks(tracks: List<Track>): List<Track> {
        if (tracks.size <= 1) return tracks
        val bestByKey = LinkedHashMap<String, Track>()
        for (track in tracks) {
            val normTitle = SearchRanker.normalizeTitleForDedupe(track.cleanTitle)
                .ifBlank { SearchRanker.normalizeTitleForDedupe(track.title) }
            val normArtist = track.primaryArtist.lowercase()
                .replace(Regex("[^a-z0-9\\s]"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            val key = "$normTitle|$normArtist"
            val existing = bestByKey[key]
            if (existing == null || trackQualityScore(track) > trackQualityScore(existing)) {
                bestByKey[key] = track
            }
        }
        return bestByKey.values.toList()
    }

    private fun trackQualityScore(track: Track): Int {
        var score = 0
        if (track.isVerifiedFullTrack) score += 100
        if (track.source == TrackSource.JIOSAAVN_PRIMARY) score += 40
        if (track.source == TrackSource.JIOSAAVN_MIRROR) score += 35
        if (track.source == TrackSource.AUDIUS) score += 20
        if (track.streamUrl.contains("aac.saavncdn.com", ignoreCase = true)) score += 25
        score += (track.bitrateKbps / 16)
        if (track.artworkUrl.isNotBlank()) score += 5
        if (track.playCount > 0L) score += 4
        return score
    }

    private fun isFocusOrLofiQuery(query: String): Boolean {
        val lower = query.lowercase()
        return lower.contains("lofi") ||
            lower.contains("lo-fi") ||
            lower.contains("study") ||
            lower.contains("focus") ||
            lower.contains("instrumental") ||
            lower.contains("ambient")
    }

    /**
     * Computes similarity in `[0.0, 1.0]` combining normalized Levenshtein distance
     * and prefix/token overlap so subtle spelling variations still match cleanly.
     */
    fun computeTitleSimilarity(rawQuery: String, rawTitle: String): Double {
        val a = SearchRanker.normalizeTitleForDedupe(rawQuery)
        val b = SearchRanker.normalizeTitleForDedupe(rawTitle)
        if (a.isEmpty() || b.isEmpty()) return 0.0
        if (a == b) return 1.0
        if (b.startsWith(a) && a.length >= 4) return 0.9
        if (b.contains(a) && a.length >= 5) return 0.8

        val distance = levenshteinDistance(a, b)
        val maxLen = max(a.length, b.length).toDouble()
        val levScore = (1.0 - (distance / maxLen)).coerceIn(0.0, 1.0)

        val tokensA = a.split(" ").filter { it.length >= 2 }.toSet()
        val tokensB = b.split(" ").filter { it.length >= 2 }.toSet()
        val tokenScore = if (tokensA.isNotEmpty() && tokensB.isNotEmpty()) {
            tokensA.intersect(tokensB).size.toDouble() / tokensA.size.toDouble()
        } else 0.0

        return max(levScore, tokenScore * 0.88)
    }

    private fun levenshteinDistance(a: String, b: String): Int {
        val n = a.length
        val m = b.length
        if (n == 0) return m
        if (m == 0) return n
        var prev = IntArray(m + 1) { it }
        var curr = IntArray(m + 1)
        for (i in 1..n) {
            curr[0] = i
            for (j in 1..m) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = min(min(curr[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost)
            }
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[m]
    }

    companion object {
        const val MIN_TIER1_RESULTS = 5
        const val MIN_TITLE_SIMILARITY = 0.75
    }
}
