package com.example.model

import kotlinx.serialization.Serializable

@Serializable
data class DownloadLink(
    val quality: String = "",
    val url: String = ""
)

@Serializable
data class SongTrack(
    val id: String,
    val title: String,
    val artist: String,
    val artistId: String = "",
    val album: String = "",
    val albumId: String = "",
    val artworkUrl: String = "",
    val durationSec: Int = 0,
    val streamUrl: String = "",
    val downloadLinks: List<DownloadLink> = emptyList(),
    val year: String = "",
    val language: String = "",
    val isLocal: Boolean = false,
    val localUri: String = ""
) {
    fun resolveUrlForQuality(preferredKbps: Int): String {
        if (isLocal && localUri.isNotBlank()) return localUri
        if (downloadLinks.isEmpty()) return streamUrl
        val targetOrder = when (preferredKbps) {
            96 -> listOf("96kbps", "48kbps", "160kbps", "320kbps")
            160 -> listOf("160kbps", "320kbps", "96kbps", "48kbps")
            else -> listOf("320kbps", "160kbps", "96kbps", "48kbps")
        }
        for (q in targetOrder) {
            val found = downloadLinks.firstOrNull { it.quality.equals(q, ignoreCase = true) && it.url.isNotBlank() }
            if (found != null) return found.url
        }
        return downloadLinks.lastOrNull { it.url.isNotBlank() }?.url ?: streamUrl
    }
}

@Serializable
data class AlbumSummary(
    val id: String,
    val title: String,
    val artist: String,
    val artworkUrl: String = "",
    val year: String = "",
    val songCount: Int = 0,
    val songs: List<SongTrack> = emptyList()
)

@Serializable
data class ArtistSummary(
    val id: String,
    val name: String,
    val artworkUrl: String = "",
    val subtitle: String = "Artist",
    val topSongs: List<SongTrack> = emptyList(),
    val albums: List<AlbumSummary> = emptyList()
)

@Serializable
data class PlaylistSummary(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val artworkUrl: String = "",
    val songCount: Int = 0,
    val songs: List<SongTrack> = emptyList()
)

data class LyricLine(
    val timestampMs: Long,
    val text: String
)

data class LyricsResult(
    val trackId: String,
    val isSynced: Boolean,
    val lines: List<LyricLine>,
    val plainLyrics: String = ""
)

enum class RepeatModeState {
    OFF, ALL, ONE
}

enum class SoundPreset(val label: String, val bandGainsDb: IntArray, val bassBoostStrength: Short) {
    FLAT("Default (Flat)", intArrayOf(0, 0, 0, 0, 0), 0),
    BASS_BOOST("Bass Boost", intArrayOf(8, 6, 1, 0, 1), 700),
    POP("Pop", intArrayOf(-1, 3, 5, 2, -1), 250),
    ROCK("Rock", intArrayOf(5, 3, -2, 3, 5), 400),
    VOCAL("Vocal", intArrayOf(-2, 1, 6, 4, 0), 100),
    LATE_NIGHT("Late Night", intArrayOf(4, 2, -1, 2, 4), 350)
}

enum class AudioQualityOption(val label: String, val subtitle: String, val kbps: Int) {
    DATA_SAVER("Data Saver", "96kbps · Less mobile data", 96),
    NORMAL("Normal", "160kbps · Balanced clarity", 160),
    HIGH("High Quality", "320kbps · Studio master crispness", 320)
}

enum class SleepTimerOption(val label: String, val minutes: Int, val endOfTrack: Boolean = false) {
    OFF("Off", 0),
    MIN_15("15m", 15),
    MIN_30("30m", 30),
    MIN_60("60m", 60),
    END_OF_TRACK("End of Track", 0, endOfTrack = true)
}

enum class ShareCardTheme(
    val title: String,
    val topColorHex: Int,
    val midColorHex: Int,
    val bottomColorHex: Int,
    val accentHex: Int
) {
    SPOTIFY_EMERALD("Spotify Emerald", 0xFF1DB954.toInt(), 0xFF0A361C.toInt(), 0xFF090909.toInt(), 0xFF1DB954.toInt()),
    MIDNIGHT_INDIGO("Midnight Indigo", 0xFF3B82F6.toInt(), 0xFF172554.toInt(), 0xFF090909.toInt(), 0xFF60A5FA.toInt()),
    SUNSET_ROSE("Sunset Rose", 0xFFEC4899.toInt(), 0xFF4C0519.toInt(), 0xFF090909.toInt(), 0xFFF472B6.toInt()),
    GOLDEN_VINYL("Golden Vinyl", 0xFFF59E0B.toInt(), 0xFF451A03.toInt(), 0xFF090909.toInt(), 0xFFFBBF24.toInt())
}

enum class PlaylistSortOrder(val label: String) {
    DATE_ADDED("Date Added"),
    TITLE("Title"),
    ARTIST("Artist")
}

data class DailyMixCardData(
    val index: Int,
    val badge: String,
    val title: String,
    val subtitle: String,
    val seedArtist: String,
    val tracks: List<SongTrack>
)
