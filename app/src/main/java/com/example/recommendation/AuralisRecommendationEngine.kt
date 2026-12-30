package com.example.recommendation

import com.example.data.ListeningStatsEntity
import com.example.data.RecentSongEntity
import com.example.data.TasteWeightsSnapshot
import com.example.model.DiscoveryLanguage
import com.example.model.DiscoveryMood
import com.example.model.SongTrack
import com.example.model.TimeOfDaySlot
import com.example.network.SearchRanker
import java.util.Calendar
import kotlin.random.Random

data class MixPlanSpec(
    val badge: String,
    val title: String,
    val subtitle: String,
    val seedArtist: String,
    val primaryQuery: String,
    val secondaryQuery: String? = null,
    val isBlend: Boolean = false,
    val blendArtists: List<String> = emptyList(),
    val pageIndex: Int = 0
)

data class ShelfPlanSpec(
    val id: String,
    val title: String,
    val subtitle: String,
    val query: String,
    val pageIndex: Int = 0
)

data class ArtistRadioSpec(
    val artistId: String,
    val artistName: String,
    val subtitle: String
)

data class DiscoverWeeklyPlan(
    val queries: List<Pair<String, Int>>, // Pair(query, pageIndex)
    val seedSummary: String
)

object AuralisRecommendationEngine {

    private const val COOLDOWN_WINDOW_MS = 72L * 60L * 60L * 1000L // 72 hours
    private const val LAST_PLAYED_EXCLUSION_COUNT = 30
    private const val ARTIST_WINDOW_SIZE = 4 // Max 1 track per primary artist in any 4-song window

    fun currentTimeOfDaySlot(hourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)): TimeOfDaySlot {
        return when (hourOfDay) {
            in 5..11 -> TimeOfDaySlot.MORNING
            in 12..16 -> TimeOfDaySlot.AFTERNOON
            in 17..20 -> TimeOfDaySlot.EVENING
            else -> TimeOfDaySlot.LATE_NIGHT
        }
    }

    fun dailySeed(rotationSalt: Int = 0, calendar: Calendar = Calendar.getInstance()): Int {
        val year = calendar.get(Calendar.YEAR)
        val day = calendar.get(Calendar.DAY_OF_YEAR)
        return (year * 1000 + day) + (rotationSalt * 37)
    }

    fun rotationLabel(rotationSalt: Int): String {
        return if (rotationSalt > 0) "Fresh Spin #$rotationSalt" else "Rotates Daily"
    }

    fun resolveActiveLanguages(selectedKeys: Set<String>): List<DiscoveryLanguage> {
        val selected = DiscoveryLanguage.entries.filter { it.key in selectedKeys }
        if (selected.isNotEmpty()) return selected
        // Balanced starter pool when a fresh profile has not selected chips yet
        return listOf(
            DiscoveryLanguage.HINDI,
            DiscoveryLanguage.ENGLISH,
            DiscoveryLanguage.PUNJABI,
            DiscoveryLanguage.LOFI_INDIE
        )
    }

    fun resolveActiveMoods(selectedKeys: Set<String>): List<DiscoveryMood> {
        val selected = DiscoveryMood.entries.filter { it.key in selectedKeys }
        return selected
    }

    fun normalizeArtist(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        return raw.split(",", "&", "feat.", "ft.", ignoreCase = true)
            .firstOrNull()?.trim().orEmpty()
    }

    private fun isValidArtistName(name: String): Boolean {
        val cleaned = name.trim()
        return cleaned.length >= 2 &&
            !cleaned.equals("Unknown Artist", ignoreCase = true) &&
            !cleaned.equals("Various Artists", ignoreCase = true)
    }

    /**
     * Weighted artist affinity combining real continuous listening seconds (boosted for the active
     * time-of-day window), liked songs, and recent plays.
     */
    fun computeWeightedTopArtists(
        stats: List<ListeningStatsEntity>,
        liked: List<SongTrack>,
        recent: List<SongTrack>,
        activeSlot: TimeOfDaySlot = currentTimeOfDaySlot(),
        limit: Int = 10,
        tasteWeights: TasteWeightsSnapshot = TasteWeightsSnapshot()
    ): List<String> {
        val scores = linkedMapOf<String, Double>()
        val displayNames = mutableMapOf<String, String>()

        fun addScore(rawArtist: String, points: Double) {
            val primary = normalizeArtist(rawArtist)
            if (!isValidArtistName(primary)) return
            val key = primary.lowercase()
            displayNames.putIfAbsent(key, primary)
            scores[key] = (scores[key] ?: 0.0) + points
        }

        stats.forEach { entry ->
            val timeBoost = if (entry.timeWindow.equals(activeSlot.name, ignoreCase = true)) 1.5 else 1.0
            addScore(entry.artistName, entry.listenedSeconds.coerceAtLeast(10) * timeBoost)
        }
        liked.forEachIndexed { idx, track ->
            val recencyBoost = (1.0 - (idx * 0.02)).coerceAtLeast(0.4)
            addScore(track.artist, 180.0 * recencyBoost)
        }
        recent.forEachIndexed { idx, track ->
            val recencyBoost = (1.0 - (idx * 0.03)).coerceAtLeast(0.25)
            addScore(track.artist, 45.0 * recencyBoost)
        }
        // Apply flexible local taste weights (+3 played >60%/liked, +2 search click, -3 early skip <20s)
        tasteWeights.artistWeights.forEach { (artistKey, weight) ->
            if (artistKey.length >= 2 && artistKey != "unknown artist") {
                displayNames.putIfAbsent(artistKey, artistKey.split(" ").joinToString(" ") { it.replaceFirstChar { c -> c.uppercase() } })
                scores[artistKey] = (scores[artistKey] ?: 0.0) + (weight * 40.0)
            }
        }

        return scores.entries
            .filter { it.value >= 0.0 }
            .sortedByDescending { it.value }
            .take(limit)
            .mapNotNull { displayNames[it.key] }
    }

    fun buildCooldownIds(
        recentEntities: List<RecentSongEntity>,
        earlySkippedIds: Set<String>,
        nowMs: Long = System.currentTimeMillis(),
        persistedSkipCooldowns: Map<String, Long> = emptyMap()
    ): Set<String> {
        val ids = LinkedHashSet<String>()
        recentEntities.forEachIndexed { index, entity ->
            val ageMs = nowMs - entity.playedAt
            // Strictly exclude the last 30 played tracks + any played inside the 72h window
            if (index < LAST_PLAYED_EXCLUSION_COUNT || ageMs <= COOLDOWN_WINDOW_MS) {
                ids.add(entity.songId)
            }
        }
        persistedSkipCooldowns.forEach { (trackId, expiresAt) ->
            if (expiresAt > nowMs) ids.add(trackId)
        }
        ids.addAll(earlySkippedIds)
        return ids
    }

    /**
     * Mixes ~70% taste-weighted suggestion candidates with ~30% fresh trending tracks.
     * Language preferences act as soft scoring weights rather than hard locks.
     * Deduplicates normalized titles, excludes last 30 played tracks, and enforces
     * max 1 track per primary artist in any 4-song window.
     */
    fun blendTasteAndTrending(
        tasteCandidates: List<SongTrack>,
        trendingCandidates: List<SongTrack>,
        cooldownIds: Set<String>,
        earlySkippedIds: Set<String>,
        tasteWeights: TasteWeightsSnapshot,
        preferredLanguages: Set<String>,
        seed: Int,
        maxResults: Int = 20,
        excludeIds: Set<String> = emptySet()
    ): List<SongTrack> {
        val rng = Random(seed)
        val seenIds = HashSet<String>()
        val seenNormTitles = HashSet<String>()
        seenIds.addAll(excludeIds)

        fun scoreSoftly(track: SongTrack): Double {
            var score = rng.nextDouble(0.0, 2.5)
            val artistKey = normalizeArtist(track.artist).lowercase()
            val langKey = track.language.trim().lowercase()
            score += (tasteWeights.artistWeights[artistKey] ?: 0) * 1.4
            score += (tasteWeights.languageWeights[langKey] ?: 0) * 0.6
            if (langKey.isNotBlank() && preferredLanguages.any { it.equals(langKey, ignoreCase = true) }) {
                score += 2.0 // Soft boost only — never a hard lock
            }
            if (track.playCount > 0L) {
                score += kotlin.math.log10((track.playCount + 1L).toDouble()) * 0.5
            }
            return score
        }

        val freshTaste = tasteCandidates
            .filter { !it.isPreviewClip() && it.id !in excludeIds && it.id !in cooldownIds && it.id !in earlySkippedIds }
            .map { track ->
                val s = scoreSoftly(track)
                track to (if (s.isFinite()) s else 0.0)
            }
            .sortedByDescending { it.second }
            .map { it.first }
            .distinctBy { SearchRanker.normalizeTitleForDedupe(it.title).ifBlank { it.id } }

        val freshTrending = trendingCandidates
            .filter { !it.isPreviewClip() && it.id !in excludeIds && it.id !in cooldownIds && it.id !in earlySkippedIds }
            .shuffled(rng)
            .distinctBy { SearchRanker.normalizeTitleForDedupe(it.title).ifBlank { it.id } }

        val targetTasteCount = (maxResults * 0.70).toInt().coerceAtLeast(1)
        val targetTrendingCount = (maxResults - targetTasteCount).coerceAtLeast(1)

        val combined = mutableListOf<SongTrack>()
        var ti = 0
        var fi = 0
        // Interleave roughly 7 taste : 3 trending ratio
        while (combined.size < maxResults * 2 && (ti < freshTaste.size || fi < freshTrending.size)) {
            repeat(2) {
                if (ti < freshTaste.size && ti < targetTasteCount * 2) {
                    val c = freshTaste[ti++]
                    val norm = SearchRanker.normalizeTitleForDedupe(c.title).ifBlank { c.id }
                    if (seenIds.add(c.id) && seenNormTitles.add(norm)) combined.add(c)
                }
            }
            if (fi < freshTrending.size && fi < targetTrendingCount * 2) {
                val c = freshTrending[fi++]
                val norm = SearchRanker.normalizeTitleForDedupe(c.title).ifBlank { c.id }
                if (seenIds.add(c.id) && seenNormTitles.add(norm)) combined.add(c)
            }
            if (ti >= targetTasteCount * 2 && fi >= targetTrendingCount * 2) break
        }

        // Backfill from remaining non-cooldown candidates if still short
        if (combined.size < maxResults) {
            for (c in (freshTaste + freshTrending)) {
                val norm = SearchRanker.normalizeTitleForDedupe(c.title).ifBlank { c.id }
                if (seenIds.add(c.id) && seenNormTitles.add(norm)) {
                    combined.add(c)
                    if (combined.size >= maxResults * 2) break
                }
            }
        }

        val spaced = enforceArtistWindow(combined, windowSize = ARTIST_WINDOW_SIZE)
        if (spaced.size >= minOf(6, maxResults)) return spaced.take(maxResults)

        // Soft fallback if strict cooldown left very few songs
        val fallback = interleaveAndDedupe(
            tracks = tasteCandidates + trendingCandidates,
            cooldownIds = cooldownIds,
            earlySkippedIds = earlySkippedIds,
            seed = seed,
            maxResults = maxResults,
            excludeIds = excludeIds
        )
        return fallback
    }

    /**
     * Filters duplicates (normalized title + artist) and recently played cooldown tracks,
     * applies deterministic daily rotation, and enforces max 1 track per primary artist in any
     * 4-song window (outside Artist pages).
     */
    fun interleaveAndDedupe(
        tracks: List<SongTrack>,
        cooldownIds: Set<String>,
        earlySkippedIds: Set<String>,
        seed: Int,
        maxResults: Int = 24,
        excludeIds: Set<String> = emptySet()
    ): List<SongTrack> {
        if (tracks.isEmpty()) return emptyList()

        // 1. Deduplicate by track ID and normalized title
        val seenIds = HashSet<String>()
        val seenTitles = HashSet<String>()
        val unique = mutableListOf<SongTrack>()
        for (track in tracks) {
            if (track.isPreviewClip()) continue
            if (track.id in excludeIds) continue
            val normTitle = SearchRanker.normalizeTitleForDedupe(track.title)
            val sig = if (normTitle.length >= 2) normTitle else "${track.title.trim().lowercase()}|${normalizeArtist(track.artist).lowercase()}"
            if (seenIds.add(track.id) && seenTitles.add(sig)) {
                unique.add(track)
            }
        }
        if (unique.isEmpty()) return emptyList()

        val rng = Random(seed)
        val freshPool = unique.filter { it.id !in cooldownIds && it.id !in earlySkippedIds }.shuffled(rng)
        val cooldownPool = unique.filter { it.id in cooldownIds && it.id !in earlySkippedIds }.shuffled(rng)
        val skippedFallback = unique.filter { it.id in earlySkippedIds }.shuffled(rng)

        val interleavedFresh = enforceArtistWindow(freshPool, windowSize = ARTIST_WINDOW_SIZE)
        val result = mutableListOf<SongTrack>()
        result.addAll(interleavedFresh)

        // Soft backfill if strict cooldown filtering left fewer than 8 songs
        if (result.size < minOf(10, maxResults) && cooldownPool.isNotEmpty()) {
            val need = maxResults - result.size
            result.addAll(enforceArtistWindow(cooldownPool, windowSize = ARTIST_WINDOW_SIZE).take(need))
        }
        if (result.size < minOf(5, maxResults) && skippedFallback.isNotEmpty()) {
            val need = minOf(8, maxResults) - result.size
            result.addAll(skippedFallback.take(need))
        }

        return result.take(maxResults)
    }

    /**
     * Caps each primary artist at max 1 track in any sliding [windowSize]-song window (4 songs)
     * whenever enough distinct artists are available.
     */
    private fun enforceArtistWindow(tracks: List<SongTrack>, windowSize: Int = ARTIST_WINDOW_SIZE): List<SongTrack> {
        if (tracks.size <= 2) return tracks
        val remaining = tracks.toMutableList()
        val out = mutableListOf<SongTrack>()
        val recentArtistKeys = ArrayDeque<String>()

        while (remaining.isNotEmpty()) {
            // Find first candidate whose primary artist is NOT inside the last (windowSize - 1) emitted tracks
            var pickedIdx = remaining.indexOfFirst { cand ->
                val key = normalizeArtist(cand.artist).lowercase().ifBlank { cand.id }
                key !in recentArtistKeys
            }
            if (pickedIdx == -1) {
                // Relax gently: avoid immediate consecutive repeat first
                val lastKey = recentArtistKeys.lastOrNull()
                pickedIdx = remaining.indexOfFirst { cand ->
                    val key = normalizeArtist(cand.artist).lowercase().ifBlank { cand.id }
                    key != lastKey
                }
            }
            if (pickedIdx == -1) pickedIdx = 0

            val chosen = remaining.removeAt(pickedIdx)
            val chosenKey = normalizeArtist(chosen.artist).lowercase().ifBlank { chosen.id }
            out.add(chosen)
            recentArtistKeys.addLast(chosenKey)
            while (recentArtistKeys.size >= windowSize) {
                recentArtistKeys.removeFirst()
            }
        }
        return out
    }

    fun planDailyMixSpecs(
        stats: List<ListeningStatsEntity>,
        liked: List<SongTrack>,
        recent: List<SongTrack>,
        selectedLanguages: Set<String>,
        selectedMoods: Set<String>,
        seed: Int
    ): List<MixPlanSpec> {
        val activeLangs = resolveActiveLanguages(selectedLanguages)
        val activeMoods = resolveActiveMoods(selectedMoods)
        val topArtists = computeWeightedTopArtists(stats, liked, recent, limit = 8)

        val fallbackArtists = activeLangs
            .flatMap { it.defaultArtists }
            .distinct()
            .shuffled(Random(seed))

        val artistPool = (topArtists + fallbackArtists).distinct()
        val pageOffset = (seed and 1)

        val specs = mutableListOf<MixPlanSpec>()

        // Cards 1-3: Multi-Artist Blend Mixes (combining 2 distinct artists)
        for (i in 0 until 3) {
            val first = artistPool.getOrNull(i * 2) ?: fallbackArtists.firstOrNull() ?: "Arijit Singh"
            val second = artistPool.getOrNull(i * 2 + 1)
                ?.takeIf { !it.equals(first, ignoreCase = true) }
                ?: fallbackArtists.firstOrNull { !it.equals(first, ignoreCase = true) }
                ?: "Pritam"
            val isPersonal = i == 0 && topArtists.size >= 2
            val subtitle = if (isPersonal) {
                "Blended from your top listening rotation"
            } else {
                "Fresh cuts blending $first & $second"
            }
            specs.add(
                MixPlanSpec(
                    badge = "BLEND #${i + 1}",
                    title = "$first × $second",
                    subtitle = subtitle,
                    seedArtist = first,
                    primaryQuery = first,
                    secondaryQuery = second,
                    isBlend = true,
                    blendArtists = listOf(first, second),
                    pageIndex = (seed + i) % 2
                )
            )
        }

        // Cards 4-6: Mood & Language Daily Mixes rotated daily
        val mixMoods = if (activeMoods.isNotEmpty()) {
            (activeMoods + DiscoveryMood.entries.filter { it !in activeMoods }.shuffled(Random(seed))).take(3)
        } else {
            DiscoveryMood.entries.shuffled(Random(seed + 11)).take(3)
        }

        mixMoods.forEachIndexed { idx, mood ->
            val lang = activeLangs[idx % activeLangs.size]
            val variant = mood.queryVariants[(seed + idx).mod(mood.queryVariants.size)]
            specs.add(
                MixPlanSpec(
                    badge = "MIX #${idx + 4}",
                    title = "${lang.label} ${mood.label}",
                    subtitle = "${mood.shelfSubtitle} · Daily pick",
                    seedArtist = lang.defaultArtists.firstOrNull() ?: mood.label,
                    primaryQuery = "${lang.vibeKeyword} $variant",
                    secondaryQuery = lang.defaultArtists[(seed + idx).mod(lang.defaultArtists.size)],
                    isBlend = false,
                    pageIndex = (pageOffset + idx) % 2
                )
            )
        }

        return specs
    }

    fun planTimeOfDayMixQueries(
        selectedLanguages: Set<String>,
        seed: Int
    ): List<Triple<TimeOfDaySlot, String, String>> {
        val current = currentTimeOfDaySlot()
        val orderedSlots = listOf(current) + TimeOfDaySlot.entries.filter { it != current }
        val activeLangs = resolveActiveLanguages(selectedLanguages)

        return orderedSlots.mapIndexed { idx, slot ->
            val lang = activeLangs[(seed + idx).mod(activeLangs.size)]
            val kw = slot.queryKeywords[(seed + idx).mod(slot.queryKeywords.size)]
            val query = "${lang.vibeKeyword} $kw"
            val subtitle = "${lang.label} · ${slot.subtitle}"
            Triple(slot, query, subtitle)
        }
    }

    fun planDiscoverWeekly(
        stats: List<ListeningStatsEntity>,
        liked: List<SongTrack>,
        recent: List<SongTrack>,
        selectedLanguages: Set<String>,
        selectedMoods: Set<String>,
        seed: Int
    ): DiscoverWeeklyPlan {
        val activeLangs = resolveActiveLanguages(selectedLanguages)
        val activeMoods = resolveActiveMoods(selectedMoods)
        val topArtists = computeWeightedTopArtists(stats, liked, recent, limit = 4)
        val rng = Random(seed + 101)

        val deepQueries = mutableListOf<Pair<String, Int>>()
        val seedNames = mutableListOf<String>()

        if (topArtists.isNotEmpty()) {
            val pickArtist = topArtists[rng.nextInt(topArtists.size)]
            deepQueries.add(pickArtist to (1 + rng.nextInt(2))) // Deep page 2 or 3
            seedNames.add(pickArtist)
        }

        val primaryLang = activeLangs[rng.nextInt(activeLangs.size)]
        val secondaryLang = activeLangs.getOrNull((activeLangs.indexOf(primaryLang) + 1) % activeLangs.size) ?: primaryLang
        val moodHint = (if (activeMoods.isNotEmpty()) activeMoods else DiscoveryMood.entries)
            .let { it[rng.nextInt(it.size)] }

        deepQueries.add("${primaryLang.vibeKeyword} indie underrated gems" to (rng.nextInt(2)))
        deepQueries.add("${secondaryLang.vibeKeyword} ${moodHint.queryVariants[rng.nextInt(moodHint.queryVariants.size)]}" to (1 + rng.nextInt(2)))
        seedNames.add(primaryLang.label)
        if (moodHint.label !in seedNames) seedNames.add(moodHint.label)

        val summary = "Hidden cuts inspired by ${seedNames.take(3).joinToString(", ")}"
        return DiscoverWeeklyPlan(queries = deepQueries.distinct(), seedSummary = summary)
    }

    fun planCuratedPlaylistQueries(
        selectedLanguages: Set<String>,
        selectedMoods: Set<String>,
        seed: Int
    ): List<String> {
        val activeLangs = resolveActiveLanguages(selectedLanguages)
        val activeMoods = resolveActiveMoods(selectedMoods)
        val currentSlot = currentTimeOfDaySlot()

        val q1 = "${activeLangs[0].vibeKeyword} hits"
        val moodWord = (activeMoods.firstOrNull()?.label ?: currentSlot.title)
        val q2 = "${activeLangs.getOrElse(1) { activeLangs[0] }.vibeKeyword} $moodWord"
        val fallbackMood = DiscoveryMood.entries[(seed).mod(DiscoveryMood.entries.size)].label
        val q3 = "${activeLangs.last().vibeKeyword} $fallbackMood"
        return listOf(q1, q2, q3).distinct()
    }

    fun planArtistRadioSpecs(
        stats: List<ListeningStatsEntity>,
        liked: List<SongTrack>,
        recent: List<SongTrack>,
        selectedLanguages: Set<String>,
        seed: Int
    ): List<ArtistRadioSpec> {
        val topArtists = computeWeightedTopArtists(stats, liked, recent, limit = 4)
        val likedArtistIdMap = (liked + recent)
            .filter { it.artistId.isNotBlank() }
            .associate { normalizeArtist(it.artist).lowercase() to it.artistId }

        val activeLangs = resolveActiveLanguages(selectedLanguages)
        val fallback = activeLangs
            .flatMap { lang -> lang.defaultArtists.map { it to "${lang.label} Radio" } }
            .distinctBy { it.first.lowercase() }
            .shuffled(Random(seed + 7))

        val result = mutableListOf<ArtistRadioSpec>()
        val usedNames = HashSet<String>()

        for (artist in topArtists) {
            if (usedNames.add(artist.lowercase())) {
                result.add(
                    ArtistRadioSpec(
                        artistId = likedArtistIdMap[artist.lowercase()].orEmpty(),
                        artistName = artist,
                        subtitle = "Based on your listens"
                    )
                )
            }
        }
        for ((name, label) in fallback) {
            if (result.size >= 6) break
            if (usedNames.add(name.lowercase())) {
                result.add(
                    ArtistRadioSpec(
                        artistId = "",
                        artistName = name,
                        subtitle = label
                    )
                )
            }
        }
        return result
    }

    fun planMoodActivityShelves(
        selectedLanguages: Set<String>,
        selectedMoods: Set<String>,
        seed: Int
    ): List<ShelfPlanSpec> {
        val activeLangs = resolveActiveLanguages(selectedLanguages)
        val chosenMoods = resolveActiveMoods(selectedMoods)
        val remainingMoods = DiscoveryMood.entries.filter { it !in chosenMoods }.shuffled(Random(seed + 23))
        val orderedMoods = (chosenMoods + remainingMoods).take(5)

        return orderedMoods.mapIndexed { idx, mood ->
            val lang = activeLangs[(seed + idx).mod(activeLangs.size)]
            val variant = mood.queryVariants[(seed + idx * 3).mod(mood.queryVariants.size)]
            val isPickedByUser = mood in chosenMoods
            val title = if (isPickedByUser) "${mood.shelfTitle} · ${lang.label}" else "${mood.shelfTitle}"
            val subtitle = if (isPickedByUser) {
                "Picked for your taste · ${mood.shelfSubtitle}"
            } else {
                "${lang.label} edition · ${mood.shelfSubtitle}"
            }
            ShelfPlanSpec(
                id = "shelf_${mood.key}",
                title = title,
                subtitle = subtitle,
                query = "${lang.vibeKeyword} $variant",
                pageIndex = (seed + idx) % 2
            )
        }
    }
}
