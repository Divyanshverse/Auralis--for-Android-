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
    val playCount: Long = 0L,
    val isLocal: Boolean = false,
    val localUri: String = ""
) {
    fun resolveUrlForQuality(preferredKbps: Int): String {
        if (isLocal && localUri.isNotBlank()) return localUri
        val safeLinks = downloadLinks.filter { it.url.isNotBlank() && !isPreviewOnlyUrl(it.url) }
        if (safeLinks.isNotEmpty()) {
            val targetOrder = when (preferredKbps) {
                96 -> listOf("96kbps", "48kbps", "160kbps", "320kbps")
                160 -> listOf("160kbps", "320kbps", "96kbps", "48kbps")
                else -> listOf("320kbps", "160kbps", "96kbps", "48kbps")
            }
            for (q in targetOrder) {
                val found = safeLinks.firstOrNull { it.quality.equals(q, ignoreCase = true) }
                if (found != null) return found.url
            }
            return safeLinks.last().url
        }
        return if (streamUrl.isNotBlank() && !isPreviewOnlyUrl(streamUrl)) streamUrl else ""
    }

    /**
     * Returns true if this non-local track is a 30-second preview clip (any known preview CDN/suffix
     * or truncated non-local duration under 36 seconds).
     */
    fun isPreviewClip(): Boolean {
        if (isLocal) return false
        if (id.startsWith("itunes-", ignoreCase = true)) return true
        if (streamUrl.isNotBlank() && isPreviewOnlyUrl(streamUrl)) return true
        if (downloadLinks.isNotEmpty() && downloadLinks.none { it.url.isNotBlank() && !isPreviewOnlyUrl(it.url) }) {
            return true
        }
        return durationSec in 1..35
    }

    fun isAudiusTrack(): Boolean = id.startsWith("audius-", ignoreCase = true)

    companion object {
        private val PREVIEW_URL_PATTERNS = listOf(
            "preview.saavncdn.com",
            "_96_p.mp4",
            "audio-ssl.itunes.apple.com",
            "cdnt-preview.dzcdn.net",
            "p.scdn.co",
            "itunes.apple.com",
            "/preview/"
        )

        fun isPreviewOnlyUrl(url: String?): Boolean {
            if (url.isNullOrBlank()) return false
            val lower = url.lowercase()
            if (PREVIEW_URL_PATTERNS.any { lower.contains(it) }) return true
            if (lower.contains("mzstatic.com") && lower.contains("preview")) return true
            return false
        }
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
    val tracks: List<SongTrack>,
    val secondaryArtworkUrl: String = "",
    val isBlend: Boolean = false,
    val blendArtists: List<String> = emptyList()
)

enum class DiscoveryLanguage(
    val key: String,
    val label: String,
    val defaultArtists: List<String>,
    val vibeKeyword: String
) {
    HINDI("hindi", "Hindi", listOf("Arijit Singh", "Pritam", "Shreya Ghoshal", "Atif Aslam", "Vishal Mishra"), "Hindi"),
    ENGLISH("english", "English", listOf("The Weeknd", "Dua Lipa", "Bruno Mars", "Billie Eilish", "Coldplay"), "English Pop"),
    PUNJABI("punjabi", "Punjabi", listOf("Diljit Dosanjh", "AP Dhillon", "Karan Aujla", "Shubh", "Sidhu Moose Wala"), "Punjabi"),
    BHOJPURI("bhojpuri", "Bhojpuri", listOf("Pawan Singh", "Khesari Lal Yadav", "Neelkamal Singh", "Shilpi Raj"), "Bhojpuri"),
    TAMIL("tamil", "Tamil", listOf("Anirudh Ravichander", "AR Rahman", "Yuvan Shankar Raja", "Sid Sriram"), "Tamil"),
    TELUGU("telugu", "Telugu", listOf("Devi Sri Prasad", "Thaman S", "Sid Sriram", "Anirudh"), "Telugu"),
    HARYANVI("haryanvi", "Haryanvi", listOf("Masoom Sharma", "Gulzaar Chhaniwala", "Khasa Aala Chahar", "Sapna Choudhary"), "Haryanvi"),
    LOFI_INDIE("lofi_indie", "Indie & Lofi", listOf("Prateek Kuhad", "Anuv Jain", "Ritviz", "The Local Train"), "Indie Lofi")
}

enum class DiscoveryMood(
    val key: String,
    val label: String,
    val shelfTitle: String,
    val shelfSubtitle: String,
    val queryVariants: List<String>
) {
    CHILL(
        "chill", "Chill",
        "Laid-Back Chill & Unwind", "Soft grooves, warm synths & effortless flow",
        listOf("chill vibes songs", "late evening mellow hits", "soft aesthetic songs", "easy listening favorites")
    ),
    WORKOUT(
        "workout", "Workout",
        "Gym & High Energy Boost", "Driving basslines & adrenaline anthems",
        listOf("workout pump songs", "high energy gym hits", "beast mode party tracks", "running upbeat hits")
    ),
    ROMANTIC(
        "romantic", "Romantic",
        "Love & Soulful Melodies", "Heartfelt vocals & timeless chemistry",
        listOf("romantic love songs", "soulful melody hits", "dreamy acoustic love", "modern romantic ballads")
    ),
    SAD(
        "sad", "Sad",
        "Heartbreak & Late-Night Feels", "Raw emotion, piano lines & quiet reflection",
        listOf("sad heartbreak songs", "emotional acoustic ballads", "lonely midnight melodies", "broken heart classics")
    ),
    PARTY(
        "party", "Party",
        "Weekend Party & Dancefloor", "Crowd-pleasers, club drops & high tempo",
        listOf("party dancefloor hits", "club banger songs", "weekend DJ mix", "upbeat celebration tracks")
    ),
    DRIVE(
        "drive", "Drive",
        "Open Road & Night Drive", "Cruising beats made for highways & city lights",
        listOf("night drive songs", "highway roadtrip playlist", "car bass cruising hits", "sunset drive vibes")
    ),
    FOCUS(
        "focus", "Focus",
        "Deep Focus & Study Flow", "Minimal distractions & steady instrumental warmth",
        listOf("lofi study beats", "deep focus instrumental", "ambient chillhop mix", "coding focus music")
    ),
    ACOUSTIC(
        "acoustic", "Acoustic",
        "Unplugged & Acoustic Sessions", "Stripped-back guitars & intimate studio takes",
        listOf("unplugged acoustic hits", "raw vocal live sessions", "indie acoustic favorites", "guitar cover chill")
    )
}

enum class TimeOfDaySlot(
    val key: String,
    val badge: String,
    val title: String,
    val subtitle: String,
    val queryKeywords: List<String>
) {
    MORNING(
        "morning", "MORNING", "Morning Boost", "Fresh energy & uplifting starts",
        listOf("morning fresh hits", "feel good acoustic morning", "sunrise uplifting songs")
    ),
    AFTERNOON(
        "afternoon", "AFTERNOON", "Afternoon Groove", "Steady rhythms & sunny melodies",
        listOf("afternoon groove hits", "upbeat workday playlist", "fresh trending pop")
    ),
    EVENING(
        "evening", "EVENING", "Evening Unwind", "Golden-hour drives & mellow vocals",
        listOf("evening chill drive", "sunset melody songs", "golden hour indie")
    ),
    LATE_NIGHT(
        "late_night", "LATE NIGHT", "Late Night Sessions", "Atmospheric lofi & quiet midnight cuts",
        listOf("late night lofi vibes", "midnight soulful songs", "after hours ambient")
    )
}

data class TimeOfDayMixData(
    val slot: TimeOfDaySlot,
    val isCurrentNow: Boolean,
    val subtitle: String,
    val tracks: List<SongTrack>
)

data class DiscoverWeeklyData(
    val title: String,
    val subtitle: String,
    val seedSummary: String,
    val rotationLabel: String,
    val tracks: List<SongTrack>
)

data class ArtistRadioData(
    val artistId: String,
    val artistName: String,
    val artworkUrl: String,
    val subtitle: String
)

enum class VibeGroup(val title: String, val subtitle: String) {
    TRENDING_CHARTS("Trending & Charts", "Live editorial picks & viral movers"),
    LANGUAGES_REGIONS("Languages & Regions", "Regional hits without locking your feed"),
    MOODS_ACTIVITIES("Moods & Activities", "Soundtracks for every moment"),
    GENRES_ERAS("Genres & Eras", "Scenes, sub-genres & timeless classics")
}

enum class VibeSourceType {
    TRENDING_SONGS,
    CHARTS,
    MOOD_SEARCH,
    GENRE_SEARCH,
    TOPIC_SEARCH
}

data class BrowseVibeSpec(
    val id: String,
    val title: String,
    val subtitle: String,
    val group: VibeGroup,
    val sourceType: VibeSourceType,
    val query: String,
    val startColorHex: Long,
    val endColorHex: Long
)

val BrowseVibeSpecs: List<BrowseVibeSpec> = listOf(
    // Trending & Charts (4)
    BrowseVibeSpec("vibe_trending", "Trending Now", "Hottest full tracks right now", VibeGroup.TRENDING_CHARTS, VibeSourceType.TRENDING_SONGS, "Trending Today", 0x551DB954L, 0x2210582EL),
    BrowseVibeSpec("vibe_viral", "Viral Hits", "Reels & breakout favorites", VibeGroup.TRENDING_CHARTS, VibeSourceType.CHARTS, "Viral Hits India", 0x55EF4444L, 0x22991B1BL),
    BrowseVibeSpec("vibe_charts", "Top Charts", "Weekly chart leaders", VibeGroup.TRENDING_CHARTS, VibeSourceType.CHARTS, "Top 50 India", 0x553B82F6L, 0x221D4ED8L),
    BrowseVibeSpec("vibe_new", "New Releases", "Fresh drops this week", VibeGroup.TRENDING_CHARTS, VibeSourceType.TOPIC_SEARCH, "New Releases Hindi", 0x5510B981L, 0x22047857L),

    // Languages & Regions (7)
    BrowseVibeSpec("vibe_hindi", "Hindi", "Bollywood & new wave", VibeGroup.LANGUAGES_REGIONS, VibeSourceType.TOPIC_SEARCH, "Trending Hindi", 0x55F97316L, 0x229A3412L),
    BrowseVibeSpec("vibe_punjabi", "Punjabi", "Fresh Punjabi hits & bass", VibeGroup.LANGUAGES_REGIONS, VibeSourceType.TOPIC_SEARCH, "Trending Punjabi", 0x55EAB308L, 0x22854D0EL),
    BrowseVibeSpec("vibe_english", "English", "Global pop & charts", VibeGroup.LANGUAGES_REGIONS, VibeSourceType.TOPIC_SEARCH, "Top 50 Global", 0x556366F1L, 0x223730A3L),
    BrowseVibeSpec("vibe_bhojpuri", "Bhojpuri", "Trending Bhojpuri beats", VibeGroup.LANGUAGES_REGIONS, VibeSourceType.TOPIC_SEARCH, "Bhojpuri Hits", 0x55EC4899L, 0x229D174DL),
    BrowseVibeSpec("vibe_haryanvi", "Haryanvi", "High-energy Haryanvi jams", VibeGroup.LANGUAGES_REGIONS, VibeSourceType.TOPIC_SEARCH, "Haryanvi Hits", 0x5514B8A6L, 0x22115E59L),
    BrowseVibeSpec("vibe_dhh", "Desi Hip-Hop", "Bars, trap & underground", VibeGroup.LANGUAGES_REGIONS, VibeSourceType.GENRE_SEARCH, "Desi Hip Hop", 0x55A855F7L, 0x226B21A8L),
    BrowseVibeSpec("vibe_south", "South Hits", "Tamil, Telugu & Malayalam", VibeGroup.LANGUAGES_REGIONS, VibeSourceType.TOPIC_SEARCH, "Top Tamil Telugu Hits", 0x5506B6D4L, 0x22155E75L),

    // Moods & Activities (6)
    BrowseVibeSpec("vibe_gym", "Gym", "Heavy bass & PR energy", VibeGroup.MOODS_ACTIVITIES, VibeSourceType.MOOD_SEARCH, "Workout Hits", 0x55DC2626L, 0x227F1D1DL),
    BrowseVibeSpec("vibe_chill", "Chill", "Easy grooves & unwind", VibeGroup.MOODS_ACTIVITIES, VibeSourceType.MOOD_SEARCH, "Hindi Lofi", 0x550EA5E9L, 0x220369A1L),
    BrowseVibeSpec("vibe_lofi", "Lo-Fi / Study", "Focus beats & late nights", VibeGroup.MOODS_ACTIVITIES, VibeSourceType.MOOD_SEARCH, "Hindi Lofi", 0x558B5CF6L, 0x225B21B6L),
    BrowseVibeSpec("vibe_party", "Party", "Club drops & dancefloor", VibeGroup.MOODS_ACTIVITIES, VibeSourceType.MOOD_SEARCH, "Bollywood Party Hits", 0x55F43F5EL, 0x229F1239L),
    BrowseVibeSpec("vibe_sad", "Sad", "Heartbreak & midnight feels", VibeGroup.MOODS_ACTIVITIES, VibeSourceType.MOOD_SEARCH, "Best Of Sad Songs Hindi", 0x5564748BL, 0x22334155L),
    BrowseVibeSpec("vibe_roadtrip", "Road Trip", "Highways & open skies", VibeGroup.MOODS_ACTIVITIES, VibeSourceType.MOOD_SEARCH, "Bollywood Road Trip", 0x55F59E0BL, 0x22B45309L),

    // Genres & Eras (5)
    BrowseVibeSpec("vibe_indie", "Indie India", "Fresh acoustic & alt cuts", VibeGroup.GENRES_ERAS, VibeSourceType.GENRE_SEARCH, "Indie India", 0x5522C55EL, 0x22166534L),
    BrowseVibeSpec("vibe_phonk", "Phonk", "Drift bass & dark synths", VibeGroup.GENRES_ERAS, VibeSourceType.GENRE_SEARCH, "Phonk Hits", 0x557C3AEDL, 0x224C1D95L),
    BrowseVibeSpec("vibe_sufi", "Sufi", "Soulful qawwali & mystique", VibeGroup.GENRES_ERAS, VibeSourceType.GENRE_SEARCH, "Sufi Hits", 0x55D97706L, 0x2292400EL),
    BrowseVibeSpec("vibe_2000s", "2000s Bollywood", "Iconic Y2K soundtracks", VibeGroup.GENRES_ERAS, VibeSourceType.TOPIC_SEARCH, "2000s Bollywood Hits", 0x55FB7185L, 0x22881337L),
    BrowseVibeSpec("vibe_90s", "90s Classics", "Evergreen golden melodies", VibeGroup.GENRES_ERAS, VibeSourceType.TOPIC_SEARCH, "2000s Bollywood Hits", 0x5538BDF8L, 0x220C4A6EL)
)


