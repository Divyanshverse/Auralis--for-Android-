package com.example.network.adapters

import com.example.model.DownloadLink
import com.example.model.SongTrack

enum class TrackSource {
    JIOSAAVN_PRIMARY,
    JIOSAAVN_MIRROR,
    AUDIUS,
    JAMENDO
}

/**
 * Unified internal track model shared across provider adapters, deduplication,
 * caching, and Media3 playback resolution.
 */
data class Track(
    val id: String,
    val source: TrackSource,
    val sourceId: String,
    val title: String,
    val cleanTitle: String,
    val primaryArtist: String,
    val allArtists: String,
    val album: String,
    val durationMs: Long,
    val artworkUrl: String,
    val streamUrl: String,
    val bitrateKbps: Int,
    val playCount: Long,
    val releaseYear: String,
    val isVerifiedFullTrack: Boolean,
    val artistId: String = "",
    val albumId: String = "",
    val language: String = "",
    val downloadLinks: List<DownloadLink> = emptyList()
) {
    fun toSongTrack(): SongTrack {
        val safeLinks = downloadLinks.filter { it.url.isNotBlank() && !SongTrack.isPreviewOnlyUrl(it.url) }
            .ifEmpty {
                if (streamUrl.isNotBlank() && !SongTrack.isPreviewOnlyUrl(streamUrl)) {
                    listOf(DownloadLink("${bitrateKbps.coerceAtLeast(96)}kbps", streamUrl))
                } else {
                    emptyList()
                }
            }
        return SongTrack(
            id = id,
            title = title,
            artist = allArtists.ifBlank { primaryArtist }.ifBlank { "Unknown Artist" },
            artistId = artistId,
            album = album,
            albumId = albumId,
            artworkUrl = artworkUrl,
            durationSec = (durationMs / 1000L).toInt().coerceAtLeast(0),
            streamUrl = streamUrl,
            downloadLinks = safeLinks,
            year = releaseYear,
            language = language,
            playCount = playCount
        )
    }

    companion object {
        private val CLEAN_SUFFIX_REGEX = Regex(
            "\\s*[\\(\\[](?:from|feat\\.|ft\\.|original|motion picture|official|lyric|audio|video|full song|version|remix|live)[^\\)\\]]*[\\)\\]]",
            RegexOption.IGNORE_CASE
        )
        private val CLEAN_DASH_REGEX = Regex(
            "\\s*-\\s*(?:from|remastered|live|radio edit|version|remix).*$",
            RegexOption.IGNORE_CASE
        )

        fun normalizeCleanTitle(rawTitle: String): String {
            val cleaned = rawTitle
                .replace(CLEAN_SUFFIX_REGEX, "")
                .replace(CLEAN_DASH_REGEX, "")
                .trim()
            return cleaned.ifBlank { rawTitle.trim() }
        }

        fun extractPrimaryArtist(allArtists: String): String {
            return allArtists
                .split(",", "&", "feat.", "ft.", " x ", ignoreCase = true)
                .firstOrNull()
                ?.trim()
                .orEmpty()
                .ifBlank { allArtists.trim() }
        }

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
    }
}
