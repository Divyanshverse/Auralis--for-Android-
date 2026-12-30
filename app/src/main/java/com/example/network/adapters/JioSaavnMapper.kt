package com.example.network.adapters

import com.example.model.DownloadLink
import com.example.model.SongTrack
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * Strict, isolated mapper for JioSaavn-compatible mirror JSON payloads
 * (`/api/search/songs`, `/api/songs/{id}`, `/api/playlists`, `/api/songs/{id}/suggestions`).
 * Rejects preview-only CDN URLs and short preview clips (< 36s).
 */
object JioSaavnMapper {

    fun mapSongObject(obj: JsonObject, source: TrackSource): Track? {
        val rawId = obj["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
        val rawTitle = Track.decodeHtmlEntities(
            obj["name"]?.jsonPrimitive?.contentOrNull
                ?: obj["title"]?.jsonPrimitive?.contentOrNull
        )
        if (rawTitle.isBlank()) return null

        var allArtists = ""
        var primaryArtistId = ""
        val artistsObj = obj["artists"] as? JsonObject
        val primaryArr = artistsObj?.get("primary") as? JsonArray
        if (!primaryArr.isNullOrEmpty()) {
            allArtists = primaryArr.mapNotNull { el ->
                (el as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull
                    ?.let { Track.decodeHtmlEntities(it) }
            }.filter { it.isNotBlank() }.joinToString(", ")
            primaryArtistId = (primaryArr.firstOrNull() as? JsonObject)
                ?.get("id")?.jsonPrimitive?.contentOrNull.orEmpty()
        }
        if (allArtists.isBlank()) {
            allArtists = Track.decodeHtmlEntities(
                obj["primaryArtists"]?.jsonPrimitive?.contentOrNull
                    ?: obj["subtitle"]?.jsonPrimitive?.contentOrNull
                    ?: "Unknown Artist"
            )
        }
        val primaryArtist = Track.extractPrimaryArtist(allArtists).ifBlank { "Unknown Artist" }

        val albumObj = obj["album"] as? JsonObject
        val albumName = Track.decodeHtmlEntities(albumObj?.get("name")?.jsonPrimitive?.contentOrNull.orEmpty())
        val albumId = albumObj?.get("id")?.jsonPrimitive?.contentOrNull.orEmpty()

        val artworkUrl = extractBestImageUrl(obj["image"])
        val durationSec = obj["duration"]?.jsonPrimitive?.intOrNull
            ?: obj["duration"]?.jsonPrimitive?.contentOrNull?.toIntOrNull()
            ?: 0
        val durationMs = durationSec.coerceAtLeast(0) * 1000L
        val year = obj["year"]?.jsonPrimitive?.contentOrNull.orEmpty().take(4)
        val language = obj["language"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val playCount = obj["playCount"]?.jsonPrimitive?.longOrNull
            ?: obj["playCount"]?.jsonPrimitive?.contentOrNull?.toLongOrNull()
            ?: obj["play_count"]?.jsonPrimitive?.longOrNull
            ?: obj["play_count"]?.jsonPrimitive?.contentOrNull?.toLongOrNull()
            ?: 0L

        val safeLinks = extractDownloadLinks(obj["downloadUrl"])
        if (safeLinks.isEmpty()) return null

        val (bestStreamUrl, bestBitrate) = pickHighestSafeStream(safeLinks)
        if (bestStreamUrl.isBlank() || SongTrack.isPreviewOnlyUrl(bestStreamUrl)) return null

        // Reject known truncated preview durations
        if (durationMs in 1L..35_999L) return null

        val isVerifiedFull = durationMs >= 60_000L &&
            !SongTrack.isPreviewOnlyUrl(bestStreamUrl) &&
            (bestStreamUrl.contains("aac.saavncdn.com", ignoreCase = true) || bestBitrate >= 96)

        return Track(
            id = rawId,
            source = source,
            sourceId = rawId,
            title = rawTitle,
            cleanTitle = Track.normalizeCleanTitle(rawTitle),
            primaryArtist = primaryArtist,
            allArtists = allArtists.ifBlank { primaryArtist },
            album = albumName,
            durationMs = durationMs,
            artworkUrl = artworkUrl,
            streamUrl = bestStreamUrl,
            bitrateKbps = bestBitrate,
            playCount = playCount,
            releaseYear = year,
            isVerifiedFullTrack = isVerifiedFull,
            artistId = primaryArtistId,
            albumId = albumId,
            language = language,
            downloadLinks = safeLinks
        )
    }

    fun mapSearchSongs(root: JsonObject?, source: TrackSource): Pair<List<Track>, Int> {
        val dataObj = root?.get("data") as? JsonObject ?: return emptyList<Track>() to 0
        val total = dataObj["total"]?.jsonPrimitive?.intOrNull ?: 0
        val results = dataObj["results"] as? JsonArray ?: return emptyList<Track>() to total
        val tracks = results.mapNotNull { el ->
            (el as? JsonObject)?.let { mapSongObject(it, source) }
        }.distinctBy { it.id }
        return tracks to total
    }

    fun mapSingleSong(root: JsonObject?, source: TrackSource): Track? {
        val dataEl = root?.get("data") ?: return null
        val firstObj = when (dataEl) {
            is JsonArray -> dataEl.firstOrNull() as? JsonObject
            is JsonObject -> dataEl
            else -> null
        } ?: return null
        return mapSongObject(firstObj, source)
    }

    fun mapPlaylistSongs(dataObj: JsonObject?, source: TrackSource): List<Track> {
        val songsArr = dataObj?.get("songs") as? JsonArray ?: return emptyList()
        return songsArr.mapNotNull { el ->
            (el as? JsonObject)?.let { mapSongObject(it, source) }
        }.distinctBy { it.id }
    }

    fun mapSuggestions(root: JsonObject?, source: TrackSource): List<Track> {
        val arr = root?.get("data") as? JsonArray ?: return emptyList()
        return arr.mapNotNull { el ->
            (el as? JsonObject)?.let { mapSongObject(it, source) }
        }.distinctBy { it.id }
    }

    fun extractBestImageUrl(element: JsonElement?): String {
        if (element == null) return ""
        return try {
            when (element) {
                is JsonArray -> {
                    val lastObj = element.lastOrNull()?.jsonObject
                    val raw = lastObj?.get("url")?.jsonPrimitive?.contentOrNull
                        ?: lastObj?.get("link")?.jsonPrimitive?.contentOrNull
                    Track.forceHttps(raw)
                }
                is JsonObject -> {
                    Track.forceHttps(
                        element["url"]?.jsonPrimitive?.contentOrNull
                            ?: element["link"]?.jsonPrimitive?.contentOrNull
                    )
                }
                else -> Track.forceHttps(element.jsonPrimitive.contentOrNull)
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
                        val o = item as? JsonObject ?: return@mapNotNull null
                        val q = o["quality"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        val u = Track.forceHttps(
                            o["url"]?.jsonPrimitive?.contentOrNull
                                ?: o["link"]?.jsonPrimitive?.contentOrNull
                        )
                        if (u.isNotBlank() && !SongTrack.isPreviewOnlyUrl(u)) DownloadLink(q, u) else null
                    }
                }
                else -> {
                    val u = Track.forceHttps(element.jsonPrimitive.contentOrNull)
                    if (u.isNotBlank() && !SongTrack.isPreviewOnlyUrl(u)) {
                        listOf(DownloadLink("320kbps", u))
                    } else {
                        emptyList()
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun pickHighestSafeStream(safeLinks: List<DownloadLink>): Pair<String, Int> {
        val order = listOf("320kbps" to 320, "160kbps" to 160, "96kbps" to 96, "48kbps" to 48)
        for ((qLabel, kbps) in order) {
            val aacMatch = safeLinks.firstOrNull {
                it.quality.equals(qLabel, ignoreCase = true) && it.url.contains("aac.saavncdn.com", ignoreCase = true)
            }
            if (aacMatch != null) return aacMatch.url to kbps
            val genericMatch = safeLinks.firstOrNull { it.quality.equals(qLabel, ignoreCase = true) }
            if (genericMatch != null) return genericMatch.url to kbps
        }
        val last = safeLinks.last()
        val parsedKbps = Regex("(\\d{2,3})").find(last.quality)?.groupValues?.get(1)?.toIntOrNull() ?: 160
        return last.url to parsedKbps
    }
}
