package com.example.network.adapters

import com.example.model.DownloadLink
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * Optional isolated mapper for Jamendo API track payloads (for Lo-Fi/Study/Focus vibes).
 * Rejects missing audio URLs and short clips under 45 seconds.
 */
object JamendoMapper {

    fun mapTracksResponse(root: JsonObject?, limit: Int = 20): List<Track> {
        val arr = root?.get("results") as? JsonArray ?: return emptyList()
        return arr.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            mapTrackObject(obj)
        }.take(limit)
    }

    fun mapTrackObject(obj: JsonObject): Track? {
        val sourceId = obj["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: return null
        val durationSec = obj["duration"]?.jsonPrimitive?.intOrNull
            ?: obj["duration"]?.jsonPrimitive?.contentOrNull?.toIntOrNull()
            ?: 0
        if (durationSec < 45) return null
        val durationMs = durationSec * 1000L

        val rawTitle = Track.decodeHtmlEntities(obj["name"]?.jsonPrimitive?.contentOrNull)
        if (rawTitle.isBlank()) return null

        val artist = Track.decodeHtmlEntities(obj["artist_name"]?.jsonPrimitive?.contentOrNull)
            .ifBlank { "Independent Artist" }
        val album = Track.decodeHtmlEntities(obj["album_name"]?.jsonPrimitive?.contentOrNull)
            .ifBlank { "Jamendo" }
        val artworkUrl = Track.forceHttps(
            obj["album_image"]?.jsonPrimitive?.contentOrNull
                ?: obj["image"]?.jsonPrimitive?.contentOrNull
        )
        val audioUrl = Track.forceHttps(obj["audio"]?.jsonPrimitive?.contentOrNull)
        if (audioUrl.isBlank()) return null

        val releaseYear = obj["releasedate"]?.jsonPrimitive?.contentOrNull?.take(4).orEmpty()
        val playCount = obj["stats"]?.let { it as? JsonObject }
            ?.get("listened_all")?.jsonPrimitive?.longOrNull ?: 0L

        return Track(
            id = "jamendo-$sourceId",
            source = TrackSource.JAMENDO,
            sourceId = sourceId,
            title = rawTitle,
            cleanTitle = Track.normalizeCleanTitle(rawTitle),
            primaryArtist = Track.extractPrimaryArtist(artist).ifBlank { artist },
            allArtists = artist,
            album = album,
            durationMs = durationMs,
            artworkUrl = artworkUrl,
            streamUrl = audioUrl,
            bitrateKbps = 192,
            playCount = playCount,
            releaseYear = releaseYear,
            isVerifiedFullTrack = durationMs >= 45_000L,
            downloadLinks = listOf(DownloadLink("160kbps", audioUrl))
        )
    }
}
