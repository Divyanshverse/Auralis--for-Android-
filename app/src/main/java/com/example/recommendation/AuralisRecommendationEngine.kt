package com.example.recommendation

import com.example.data.ListeningStatsEntity
import com.example.data.RecentSongEntity
import com.example.model.DiscoveryLanguage
import com.example.model.DiscoveryMood
import com.example.model.SongTrack
import com.example.model.TimeOfDaySlot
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
        limit: Int = 10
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

        return scores.entries
            .sortedByDescending { it.value }
            .take(limit)
            .mapNotNull { displayNames[it.key] }
    }

    fun buildCooldownIds(
        recentEntities: List<RecentSongEntity>,
        earlySkippedIds: Set<String>,
        nowMs: Long = System.currentTimeMillis()
    ): Set<String> {
        val ids = LinkedHashSet<String>()
        recentEntities.forEachIndexed { index, entity ->
            val ageMs = nowMs - entity.playedAt
            if (ageMs <= COOLDOWN_WINDOW_MS || index < 20) {
                ids.add(entity.songId)
            }
        }
        ids.addAll(earlySkippedIds)
        return ids
    }

    /**
     * Filters duplicates and recently played cooldown tracks, applies deterministic daily rotation,
     * and interleaves tracks so the same primary artist never plays consecutively when variety exists.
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

        // 1. Deduplicate by track ID and normalized title+artist
        val seenIds = HashSet<String>()
        val seenSignatures = HashSet<String>()
        val unique = mutableListOf<SongTrack>()
        for (track in tracks) {
            if (track.id in excludeIds) continue
            val sig = "${track.title.trim().lowercase()}|${normalizeArtist(track.artist).lowercase()}"
            if (seenIds.add(track.id) && seenSignatures.add(sig)) {
                unique.add(track)
            }
        }
        if (unique.isEmpty()) return emptyList()

        val rng = Random(seed)
        val freshPool = unique.filter { it.id !in cooldownIds && it.id !in earlySkippedIds }.shuffled(rng)
        val cooldownPool = unique.filter { it.id in cooldownIds && it.id !in earlySkippedIds }.shuffled(rng)
        val skippedFallback = unique.filter { it.id in earlySkippedIds }.shuffled(rng)

        val interleavedFresh = roundRobinByArtist(freshPool)
        val result = mutableListOf<SongTrack>()
        result.addAll(interleavedFresh)

        // Soft backfill if strict cooldown filtering left fewer than 8 songs (e.g. niche search)
        if (result.size < minOf(10, maxResults) && cooldownPool.isNotEmpty()) {
            val need = maxResults - result.size
            result.addAll(roundRobinByArtist(cooldownPool).take(need))
        }
        if (result.size < minOf(5, maxResults) && skippedFallback.isNotEmpty()) {
            val need = minOf(8, maxResults) - result.size
            result.addAll(skippedFallback.take(need))
        }

        return result.take(maxResults)
    }

    private fun roundRobinByArtist(tracks: List<SongTrack>): List<SongTrack> {
        if (tracks.size <= 2) return tracks
        val buckets = LinkedHashMap<String, ArrayDeque<SongTrack>>()
        for (t in tracks) {
            val key = normalizeArtist(t.artist).lowercase().ifBlank { t.id }
            buckets.getOrPut(key) { ArrayDeque() }.addLast(t)
        }
        val out = mutableListOf<SongTrack>()
        var lastArtistKey = ""
        while (buckets.isNotEmpty()) {
            val entries = buckets.entries.toList()
            var pickedKey: String? = null
            // Prefer an artist different from the previously emitted one
            for ((k, _) in entries) {
                if (k != lastArtistKey) {
                    pickedKey = k
                    break
                }
            }
            if (pickedKey == null) {
                pickedKey = entries.first().key
            }
            val queue = buckets[pickedKey] ?: break
            out.add(queue.removeFirst())
            lastArtistKey = pickedKey
            if (queue.isEmpty()) {
                buckets.remove(pickedKey)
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
