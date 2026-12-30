package com.example.network

import com.example.model.SongTrack

/**
 * Local search re-ranker and title normalization helper.
 * Promotes exact/prefix matches, recent releases (unless user asks for retro/year),
 * and high play counts while penalizing junk compilations and modified edits.
 */
object SearchRanker {

    private val RETRO_HINT_REGEX = Regex(
        "\\b(old|retro|classic|classics|evergreen|nostalgia|golden|90s|80s|70s|2000s|00s|(?:19|20)\\d{2})\\b",
        RegexOption.IGNORE_CASE
    )

    private val PENALIZED_TITLE_TERMS = listOf(
        "jukebox",
        "non stop",
        "non-stop",
        "ringtone",
        "karaoke",
        "8d audio",
        "slowed"
    )

    private val CLEAN_TITLE_SUFFIX_REGEX = Regex(
        "\\s*[\\(\\[](?:from|feat\\.|ft\\.|original|motion picture|official|lyric|audio|video|full song|version)[^\\)\\]]*[\\)\\]]",
        RegexOption.IGNORE_CASE
    )

    private val CLEAN_DASH_REGEX = Regex(
        "\\s*-\\s*(?:from|remastered|live|radio edit|version).*$",
        RegexOption.IGNORE_CASE
    )

    fun normalizeTitleForDedupe(rawTitle: String): String {
        return rawTitle
            .replace(CLEAN_TITLE_SUFFIX_REGEX, "")
            .replace(CLEAN_DASH_REGEX, "")
            .lowercase()
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun isRetroOrSpecificYearQuery(query: String): Boolean {
        return RETRO_HINT_REGEX.containsMatchIn(query)
    }

    /**
     * Local re-ranker applied to manual search song results:
     * - +50 if song title or artist starts with the user's query.
     * - +20 if `year >= 2023`.
     * - -15 if `year <= 2018` (ONLY if query has no year or retro keywords).
     * - -60 if title contains "Jukebox", "Non Stop", "Ringtone", "Karaoke", "8D Audio", or "Slowed"
     *   (unless the user explicitly typed that term).
     */
    fun rankSongs(query: String, songs: List<SongTrack>): List<SongTrack> {
        if (songs.size <= 1) return songs
        val qLower = query.trim().lowercase()
        if (qLower.isEmpty()) return songs

        val wantsRetroOrYear = isRetroOrSpecificYearQuery(qLower)

        return songs
            .filter { !it.isPreviewClip() }
            .map { track ->
                val score = scoreTrack(
                    track = track,
                    qLower = qLower,
                    wantsRetroOrYear = wantsRetroOrYear
                )
                track to score
            }
            .sortedByDescending { it.second }
            .map { it.first }
    }

    private fun scoreTrack(
        track: SongTrack,
        qLower: String,
        wantsRetroOrYear: Boolean
    ): Int {
        val titleLower = track.title.trim().lowercase()
        val artistLower = track.artist.trim().lowercase()
        var score = 0

        // +50 if song title or artist starts with the user's query
        if (titleLower.startsWith(qLower) || artistLower.startsWith(qLower)) {
            score += 50
        }

        // Recency weighting
        val releaseYear = track.year.trim().take(4).toIntOrNull()
        if (releaseYear != null) {
            if (releaseYear >= 2023) {
                score += 20
            } else if (releaseYear <= 2018 && !wantsRetroOrYear) {
                score -= 15
            }
        }

        // -60 if title contains unwanted compilation/edit terms unless explicitly typed
        val qNormalized = qLower.replace("-", " ")
        val hasPenalizedTerm = PENALIZED_TITLE_TERMS.any { term ->
            val termNormalized = term.replace("-", " ")
            titleLower.contains(term) && !qLower.contains(term) && !qNormalized.contains(termNormalized)
        }
        if (hasPenalizedTerm) {
            score -= 60
        }

        return score
    }
}
