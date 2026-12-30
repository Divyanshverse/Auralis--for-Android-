package com.example.network.adapters

import android.net.Uri
import com.example.model.DownloadLink
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * Strict, isolated mapper for Audius Discovery Node API JSON responses
 * (`/v1/tracks/search` and `/v1/tracks/{id}/stream`).
 * Safely handles nullable artwork and converts duration seconds to milliseconds (`duration * 1000L`).
 */
object AudiusMapper {

    fun mapTrackSearchResponse(
        root: JsonObject?,
        audiusBaseUrl: String,
        limit: Int = 25,
        appName: String = "Auralis"
    ): List<Track> {
        val arr = root?.get("data") as? JsonArray ?: return emptyList()
        return arr.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            mapTrackObject(obj, audiusBaseUrl, appName)
        }.take(limit)
    }

    fun mapTrackObject(
        obj: JsonObject,
        audiusBaseUrl: String,
        appName: String = "Auralis"
    ): Track? {
        val sourceId = obj["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: return null
        val durationSec = obj["duration"]?.jsonPrimitive?.intOrNull
            ?: obj["duration"]?.jsonPrimitive?.contentOrNull?.toIntOrNull()
            ?: 0
        // Filter strictly for full tracks (>= 45s) so clips/teasers never appear
        if (durationSec < 45) return null
        val durationMs = durationSec * 1000L

        val rawTitle = Track.decodeHtmlEntities(obj["title"]?.jsonPrimitive?.contentOrNull)
        if (rawTitle.isBlank()) return null

        val userObj = obj["user"] as? JsonObject
        val artist = Track.decodeHtmlEntities(
            userObj?.get("name")?.jsonPrimitive?.contentOrNull
                ?: userObj?.get("handle")?.jsonPrimitive?.contentOrNull
                ?: "Independent Artist"
        ).ifBlank { "Independent Artist" }

        val artistId = userObj?.get("id")?.jsonPrimitive?.contentOrNull.orEmpty()
        val artworkObj = obj["artwork"] as? JsonObject
        val artworkUrl = Track.forceHttps(
            artworkObj?.get("480x480")?.jsonPrimitive?.contentOrNull
                ?: artworkObj?.get("1000x1000")?.jsonPrimitive?.contentOrNull
                ?: artworkObj?.get("150x150")?.jsonPrimitive?.contentOrNull
        )
        val playCount = obj["play_count"]?.jsonPrimitive?.longOrNull
            ?: obj["playCount"]?.jsonPrimitive?.longOrNull
            ?: 0L
        val releaseYear = obj["release_date"]?.jsonPrimitive?.contentOrNull?.take(4).orEmpty()
        val streamUrl = "$audiusBaseUrl/tracks/${Uri.encode(sourceId)}/stream?app_name=${Uri.encode(appName)}"

        return Track(
            id = "audius-$sourceId",
            source = TrackSource.AUDIUS,
            sourceId = sourceId,
            title = rawTitle,
            cleanTitle = Track.normalizeCleanTitle(rawTitle),
            primaryArtist = Track.extractPrimaryArtist(artist).ifBlank { artist },
            allArtists = artist,
            album = "Audius",
            durationMs = durationMs,
            artworkUrl = artworkUrl,
            streamUrl = streamUrl,
            bitrateKbps = 320,
            playCount = playCount,
            releaseYear = releaseYear,
            isVerifiedFullTrack = durationMs >= 45_000L,
            artistId = artistId,
            downloadLinks = listOf(DownloadLink("320kbps", streamUrl))
        )
    }
}
