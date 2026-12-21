package com.example.data

import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AudioQualityOption
import com.example.model.DownloadLink
import com.example.model.SongTrack
import com.example.model.SoundPreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.Calendar
import java.util.UUID
import kotlin.random.Random

private val Context.dataStore by preferencesDataStore(name = "pulsebeat_prefs")

data class UserAudioPreferences(
    val activeUserId: String = "GUEST",
    val soundPreset: SoundPreset = SoundPreset.FLAT,
    val volumeNormalization: Boolean = false,
    val crossfadeSeconds: Int = 2,
    val playbackSpeed: Float = 1.0f,
    val audioQuality: AudioQualityOption = AudioQualityOption.HIGH,
    val autoPlaySimilar: Boolean = true,
    val selectedLanguages: Set<String> = emptySet(),
    val selectedMoods: Set<String> = emptySet(),
    val discoveryRotationSalt: Int = 0
)

@Serializable
data class CustomPlaylistModel(
    val playlistId: String,
    val userId: String,
    val name: String,
    val songs: List<SongTrack>,
    val createdAt: Long,
    val updatedAt: Long
)

@Serializable
data class PulseBeatBackupPayload(
    val version: Int = 1,
    val userId: String,
    val exportedAt: Long = System.currentTimeMillis(),
    val likedSongs: List<LikedSongEntity> = emptyList(),
    val playlists: List<PlaylistEntity> = emptyList(),
    val recentSongs: List<RecentSongEntity> = emptyList(),
    val searchHistory: List<SearchHistoryEntity> = emptyList(),
    val listeningStats: List<ListeningStatsEntity> = emptyList()
)

class PulseBeatRepository(private val context: Context) {
    companion object {
        const val MASTER_ADMIN_ID = "ADMIN-BLAZE"
        const val MASTER_ADMIN_DEFAULT_PASS = "Blaze@2026"
        private val MASTER_ADMIN_ALIASES = setOf("ADMIN-BLAZE", "MASTER", "NOMERCYBLAZE", "ADMIN")

        fun isMasterAdmin(userId: String?): Boolean {
            return userId != null && userId.trim().uppercase() in MASTER_ADMIN_ALIASES
        }
    }

    private val db = PulseBeatDatabase.getInstance(context)
    private val dao = db.dao()

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        encodeDefaults = true
    }

    private val KEY_ACTIVE_USER = stringPreferencesKey("active_user_id")
    private val KEY_FRESH_RESET_V3 = booleanPreferencesKey("fresh_reset_v3_done")
    private val KEY_ADMIN_SALT = stringPreferencesKey("master_admin_salt")
    private val KEY_ADMIN_HASH = stringPreferencesKey("master_admin_hash")

    private fun presetKey(userId: String) = stringPreferencesKey("preset_$userId")
    private fun normKey(userId: String) = booleanPreferencesKey("norm_$userId")
    private fun crossfadeKey(userId: String) = intPreferencesKey("crossfade_$userId")
    private fun speedKey(userId: String) = floatPreferencesKey("speed_$userId")
    private fun qualityKey(userId: String) = intPreferencesKey("quality_$userId")
    private fun autoPlayKey(userId: String) = booleanPreferencesKey("autoplay_$userId")
    private fun tasteLanguagesKey(userId: String) = stringSetPreferencesKey("taste_langs_$userId")
    private fun tasteMoodsKey(userId: String) = stringSetPreferencesKey("taste_moods_$userId")
    private fun rotationSaltKey(userId: String) = intPreferencesKey("rotation_salt_$userId")

    suspend fun ensureGuestAccountInitialized() {
        // Perform one-time fresh state reset for v3 so no legacy/dummy data or pre-created admin profile remains
        val prefs = context.dataStore.data.first()
        if (prefs[KEY_FRESH_RESET_V3] != true) {
            resetAllAppDataToFresh()
            context.dataStore.edit {
                it[KEY_FRESH_RESET_V3] = true
                it[KEY_ACTIVE_USER] = "GUEST"
            }
        }

        // Delete any legacy ADMIN-BLAZE row from user_accounts table so it never shows as a separate profile
        val guest = dao.getAccountByCode("GUEST")
        if (guest == null) {
            dao.upsertAccount(
                UserAccountEntity(
                    userId = "GUEST",
                    displayName = "Guest Listener",
                    avatarColorHex = "#1DB954"
                )
            )
        }
    }

    /**
     * Resets all analytics, playlists, liked songs, recent songs, search history, feedback tickets,
     * and custom profiles back to a 100% fresh app install state.
     */
    suspend fun resetAllAppDataToFresh() = withContext(Dispatchers.IO) {
        dao.clearAllLikedSongs()
        dao.clearAllPlaylists()
        dao.clearAllRecentSongs()
        dao.clearAllSearchHistory()
        dao.clearAllListeningStats()
        dao.clearAllDownloadedSongs()
        dao.clearAllFeedbackReports()
        dao.deleteAllCustomAccounts()
        dao.upsertAccount(
            UserAccountEntity(
                userId = "GUEST",
                displayName = "Guest Listener",
                avatarColorHex = "#1DB954"
            )
        )
        context.dataStore.edit { prefs ->
            val keysToRemove = prefs.asMap().keys.filter { key ->
                key.name != KEY_ADMIN_SALT.name &&
                    key.name != KEY_ADMIN_HASH.name &&
                    key.name != KEY_FRESH_RESET_V3.name
            }
            keysToRemove.forEach { prefs.remove(it) }
            prefs[KEY_ACTIVE_USER] = "GUEST"
        }
    }

    val activeUserIdFlow: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[KEY_ACTIVE_USER] ?: "GUEST"
    }

    fun observeUserPreferences(userId: String): Flow<UserAudioPreferences> {
        return context.dataStore.data.map { prefs ->
            val presetName = prefs[presetKey(userId)] ?: SoundPreset.FLAT.name
            val preset = SoundPreset.entries.firstOrNull { it.name == presetName } ?: SoundPreset.FLAT
            val kbps = prefs[qualityKey(userId)] ?: AudioQualityOption.HIGH.kbps
            val quality = AudioQualityOption.entries.firstOrNull { it.kbps == kbps } ?: AudioQualityOption.HIGH
            UserAudioPreferences(
                activeUserId = prefs[KEY_ACTIVE_USER] ?: "GUEST",
                soundPreset = preset,
                volumeNormalization = prefs[normKey(userId)] ?: false,
                crossfadeSeconds = (prefs[crossfadeKey(userId)] ?: 2).coerceIn(0, 12),
                playbackSpeed = prefs[speedKey(userId)] ?: 1.0f,
                audioQuality = quality,
                autoPlaySimilar = prefs[autoPlayKey(userId)] ?: true,
                selectedLanguages = prefs[tasteLanguagesKey(userId)] ?: emptySet(),
                selectedMoods = prefs[tasteMoodsKey(userId)] ?: emptySet(),
                discoveryRotationSalt = prefs[rotationSaltKey(userId)] ?: 0
            )
        }
    }

    suspend fun setActiveUser(userId: String) {
        context.dataStore.edit { it[KEY_ACTIVE_USER] = userId }
    }

    suspend fun updateSoundPreset(userId: String, preset: SoundPreset) {
        context.dataStore.edit { it[presetKey(userId)] = preset.name }
    }

    suspend fun updateVolumeNormalization(userId: String, enabled: Boolean) {
        context.dataStore.edit { it[normKey(userId)] = enabled }
    }

    suspend fun updateCrossfadeSeconds(userId: String, seconds: Int) {
        context.dataStore.edit { it[crossfadeKey(userId)] = seconds.coerceIn(0, 12) }
    }

    suspend fun updatePlaybackSpeed(userId: String, speed: Float) {
        context.dataStore.edit { it[speedKey(userId)] = speed }
    }

    suspend fun updateAudioQuality(userId: String, option: AudioQualityOption) {
        context.dataStore.edit { it[qualityKey(userId)] = option.kbps }
    }

    suspend fun updateAutoPlaySimilar(userId: String, enabled: Boolean) {
        context.dataStore.edit { it[autoPlayKey(userId)] = enabled }
    }

    suspend fun toggleTasteLanguage(userId: String, languageKey: String): Set<String> {
        var updated: Set<String> = emptySet()
        context.dataStore.edit { prefs ->
            val current = prefs[tasteLanguagesKey(userId)] ?: emptySet()
            updated = if (languageKey in current) current - languageKey else current + languageKey
            prefs[tasteLanguagesKey(userId)] = updated
        }
        return updated
    }

    suspend fun toggleTasteMood(userId: String, moodKey: String): Set<String> {
        var updated: Set<String> = emptySet()
        context.dataStore.edit { prefs ->
            val current = prefs[tasteMoodsKey(userId)] ?: emptySet()
            updated = if (moodKey in current) current - moodKey else current + moodKey
            prefs[tasteMoodsKey(userId)] = updated
        }
        return updated
    }

    suspend fun setTasteProfile(userId: String, languages: Set<String>, moods: Set<String>) {
        context.dataStore.edit { prefs ->
            prefs[tasteLanguagesKey(userId)] = languages
            prefs[tasteMoodsKey(userId)] = moods
        }
    }

    suspend fun incrementDiscoveryRotationSalt(userId: String): Int {
        var next = 0
        context.dataStore.edit { prefs ->
            next = (prefs[rotationSaltKey(userId)] ?: 0) + 1
            prefs[rotationSaltKey(userId)] = next
        }
        return next
    }

    suspend fun getRecentCooldownSongs(userId: String, limit: Int = 60): List<RecentSongEntity> {
        return dao.getRecentCooldownSongs(userId, limit)
    }

    // Accounts (Supports unlimited multi-user accounts on the device, 10–50+ profiles)
    fun observeAccounts(): Flow<List<UserAccountEntity>> = dao.observeAccounts()

    suspend fun generateUniqueUserCode(): String {
        repeat(100) {
            val num = Random.nextInt(1000, 10000)
            val candidate = "PB-$num"
            if (dao.getAccountByCode(candidate) == null) {
                return candidate
            }
        }
        return "PB-${Random.nextInt(10000, 99999)}"
    }

    suspend fun createAccount(
        displayName: String,
        password: String,
        avatarColorHex: String,
        customCode: String?
    ): Result<UserAccountEntity> {
        val trimmedName = displayName.trim()
        if (trimmedName.length < 2) {
            return Result.failure(IllegalArgumentException("Display Name must be at least 2 characters"))
        }
        if (password.length < 4) {
            return Result.failure(IllegalArgumentException("Password must be at least 4 characters"))
        }
        val codeToUse = if (!customCode.isNullOrBlank()) {
            val cleaned = customCode.trim().uppercase()
            if (cleaned == "GUEST" || cleaned in MASTER_ADMIN_ALIASES) {
                return Result.failure(IllegalArgumentException("$cleaned is a reserved code"))
            }
            if (cleaned.length < 3) {
                return Result.failure(IllegalArgumentException("Custom code must be at least 3 characters"))
            }
            if (dao.getAccountByCode(cleaned) != null) {
                return Result.failure(IllegalArgumentException("Code $cleaned is already taken"))
            }
            cleaned
        } else {
            generateUniqueUserCode()
        }

        val salt = AuthCrypto.generateSaltBase64()
        val hash = AuthCrypto.hashPassword(password, salt)
        val entity = UserAccountEntity(
            userId = codeToUse,
            displayName = trimmedName,
            avatarColorHex = avatarColorHex,
            passwordSalt = salt,
            passwordHash = hash
        )
        dao.upsertAccount(entity)
        setActiveUser(codeToUse)
        return Result.success(entity)
    }

    private suspend fun verifyMasterAdminPassword(password: String): Boolean {
        val prefs = context.dataStore.data.first()
        val customSalt = prefs[KEY_ADMIN_SALT]
        val customHash = prefs[KEY_ADMIN_HASH]
        return if (!customSalt.isNullOrBlank() && !customHash.isNullOrBlank()) {
            AuthCrypto.verifyPasswordConstantTime(password, customSalt, customHash)
        } else {
            password == MASTER_ADMIN_DEFAULT_PASS
        }
    }

    /**
     * Standard Sign-In flow:
     * - Regular users sign in with their PB-XXXX code + password.
     * - Entering the Master Admin ID (`ADMIN-BLAZE` / `NOMERCYBLAZE` / `MASTER`) + password (`Blaze@2026`)
     *   in this exact same Sign-In form logs directly into Master Admin mode without creating a separate
     *   visible profile card in the public Profiles list.
     */
    suspend fun signInWithCode(code: String, password: String): Result<UserAccountEntity> {
        val rawCleaned = code.trim().uppercase()
        if (rawCleaned == "GUEST") {
            ensureGuestAccountInitialized()
            val guest = dao.getAccountByCode("GUEST")!!
            setActiveUser("GUEST")
            return Result.success(guest)
        }

        // Stealth Master Admin login through the standard Sign-In screen
        if (rawCleaned in MASTER_ADMIN_ALIASES) {
            if (!verifyMasterAdminPassword(password)) {
                return Result.failure(IllegalArgumentException("Invalid password for $rawCleaned"))
            }
            setActiveUser(MASTER_ADMIN_ID)
            return Result.success(
                UserAccountEntity(
                    userId = MASTER_ADMIN_ID,
                    displayName = "Admin (@nomercyblaze)",
                    avatarColorHex = "#1DB954"
                )
            )
        }

        val account = dao.getAccountByCode(rawCleaned)
            ?: return Result.failure(IllegalArgumentException("Account code not found"))
        val valid = AuthCrypto.verifyPasswordConstantTime(password, account.passwordSalt, account.passwordHash)
        if (!valid) {
            return Result.failure(IllegalArgumentException("Invalid password for $rawCleaned"))
        }
        setActiveUser(account.userId)
        return Result.success(account)
    }

    suspend fun changePassword(userId: String, currentPass: String, newPass: String): Result<Unit> {
        if (userId == "GUEST") {
            return Result.failure(IllegalArgumentException("Guest profile does not use a password"))
        }
        if (newPass.length < 4) {
            return Result.failure(IllegalArgumentException("New password must be at least 4 characters"))
        }
        if (isMasterAdmin(userId)) {
            if (!verifyMasterAdminPassword(currentPass)) {
                return Result.failure(IllegalArgumentException("Current password is incorrect"))
            }
            val newSalt = AuthCrypto.generateSaltBase64()
            val newHash = AuthCrypto.hashPassword(newPass, newSalt)
            context.dataStore.edit {
                it[KEY_ADMIN_SALT] = newSalt
                it[KEY_ADMIN_HASH] = newHash
            }
            return Result.success(Unit)
        }

        val account = dao.getAccountByCode(userId)
            ?: return Result.failure(IllegalArgumentException("Account not found"))
        if (!AuthCrypto.verifyPasswordConstantTime(currentPass, account.passwordSalt, account.passwordHash)) {
            return Result.failure(IllegalArgumentException("Current password is incorrect"))
        }
        val newSalt = AuthCrypto.generateSaltBase64()
        val newHash = AuthCrypto.hashPassword(newPass, newSalt)
        dao.upsertAccount(account.copy(passwordSalt = newSalt, passwordHash = newHash))
        return Result.success(Unit)
    }

    // Liked Songs
    fun observeLikedSongs(userId: String): Flow<List<SongTrack>> {
        return dao.observeLikedSongs(userId).map { list ->
            list.map { it.toSongTrack() }
        }
    }

    fun observeAllLikedSongEntities(): Flow<List<LikedSongEntity>> {
        return dao.observeAllLikedSongs()
    }

    suspend fun toggleLikeSong(userId: String, song: SongTrack): Boolean {
        val current = dao.getLikedSongsNow(userId)
        val exists = current.any { it.songId == song.id }
        if (exists) {
            dao.deleteLikedSong(userId, song.id)
            return false
        } else {
            dao.insertLikedSong(song.toLikedEntity(userId))
            return true
        }
    }

    // Recent Songs
    fun observeRecentSongs(userId: String): Flow<List<SongTrack>> {
        return dao.observeRecentSongs(userId).map { list ->
            list.map { it.toSongTrack() }
        }
    }

    suspend fun recordRecentSong(userId: String, song: SongTrack) {
        dao.upsertRecentSong(song.toRecentEntity(userId))
    }

    // Search History
    fun observeSearchHistory(userId: String): Flow<List<String>> {
        return dao.observeSearchHistory(userId).map { list ->
            list.map { it.query }
        }
    }

    suspend fun addSearchQuery(userId: String, query: String) {
        val trimmed = query.trim()
        if (trimmed.length >= 2) {
            dao.upsertSearchQuery(SearchHistoryEntity(userId = userId, query = trimmed))
        }
    }

    suspend fun removeSearchQuery(userId: String, query: String) {
        dao.deleteSearchQuery(userId, query)
    }

    suspend fun clearSearchHistory(userId: String) {
        dao.clearSearchHistory(userId)
    }

    // Playlists
    fun observePlaylists(userId: String): Flow<List<CustomPlaylistModel>> {
        return dao.observePlaylists(userId).map { list ->
            list.map { entity -> entity.toCustomPlaylistModel() }
        }
    }

    fun observeAllUsersPlaylists(): Flow<List<CustomPlaylistModel>> {
        return dao.observeAllPlaylists().map { list ->
            list.map { entity -> entity.toCustomPlaylistModel() }
        }
    }

    private fun PlaylistEntity.toCustomPlaylistModel(): CustomPlaylistModel {
        val tracks = try {
            json.decodeFromString<List<SongTrack>>(songsJson)
        } catch (_: Exception) {
            emptyList()
        }
        return CustomPlaylistModel(
            playlistId = playlistId,
            userId = userId,
            name = name,
            songs = tracks,
            createdAt = createdAt,
            updatedAt = updatedAt
        )
    }

    suspend fun createPlaylist(userId: String, name: String, initialSong: SongTrack? = null): CustomPlaylistModel {
        val cleaned = name.trim().ifBlank { "My Playlist" }
        val id = "pl_${UUID.randomUUID().toString().take(8)}"
        val initialList = if (initialSong != null) listOf(initialSong) else emptyList()
        val now = System.currentTimeMillis()
        val entity = PlaylistEntity(
            playlistId = id,
            userId = userId,
            name = cleaned,
            songsJson = json.encodeToString(initialList),
            createdAt = now,
            updatedAt = now
        )
        dao.upsertPlaylist(entity)
        return CustomPlaylistModel(id, userId, cleaned, initialList, now, now)
    }

    private suspend fun resolvePlaylistForUserOrAdmin(userId: String, playlistId: String): PlaylistEntity? {
        return if (isMasterAdmin(userId)) {
            dao.getAnyPlaylistById(playlistId)
        } else {
            dao.getPlaylistById(userId, playlistId)
        }
    }

    suspend fun renamePlaylist(userId: String, playlistId: String, newName: String) {
        val entity = resolvePlaylistForUserOrAdmin(userId, playlistId) ?: return
        val cleaned = newName.trim().ifBlank { entity.name }
        dao.updatePlaylist(entity.copy(name = cleaned, updatedAt = System.currentTimeMillis()))
    }

    suspend fun deletePlaylist(userId: String, playlistId: String) {
        if (isMasterAdmin(userId)) {
            dao.deleteAnyPlaylistById(playlistId)
        } else {
            dao.deletePlaylist(userId, playlistId)
        }
    }

    suspend fun checkDuplicateInPlaylist(userId: String, playlistId: String, song: SongTrack): Boolean {
        val entity = resolvePlaylistForUserOrAdmin(userId, playlistId) ?: return false
        val songs = try {
            json.decodeFromString<List<SongTrack>>(entity.songsJson)
        } catch (_: Exception) {
            emptyList()
        }
        return songs.any {
            it.id == song.id ||
                (it.title.equals(song.title, ignoreCase = true) && it.artist.equals(song.artist, ignoreCase = true))
        }
    }

    suspend fun addSongToPlaylist(userId: String, playlistId: String, song: SongTrack) {
        val entity = resolvePlaylistForUserOrAdmin(userId, playlistId) ?: return
        val songs = try {
            json.decodeFromString<List<SongTrack>>(entity.songsJson).toMutableList()
        } catch (_: Exception) {
            mutableListOf()
        }
        songs.add(song)
        dao.updatePlaylist(
            entity.copy(
                songsJson = json.encodeToString(songs),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun removeSongFromPlaylist(userId: String, playlistId: String, index: Int) {
        val entity = resolvePlaylistForUserOrAdmin(userId, playlistId) ?: return
        val songs = try {
            json.decodeFromString<List<SongTrack>>(entity.songsJson).toMutableList()
        } catch (_: Exception) {
            return
        }
        if (index in songs.indices) {
            songs.removeAt(index)
            dao.updatePlaylist(
                entity.copy(
                    songsJson = json.encodeToString(songs),
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun moveSongInPlaylist(userId: String, playlistId: String, fromIndex: Int, toIndex: Int) {
        val entity = resolvePlaylistForUserOrAdmin(userId, playlistId) ?: return
        val songs = try {
            json.decodeFromString<List<SongTrack>>(entity.songsJson).toMutableList()
        } catch (_: Exception) {
            return
        }
        if (fromIndex in songs.indices && toIndex in songs.indices && fromIndex != toIndex) {
            val item = songs.removeAt(fromIndex)
            songs.add(toIndex, item)
            dao.updatePlaylist(
                entity.copy(
                    songsJson = json.encodeToString(songs),
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    // Listening Stats (Wrapped & Global Analytics)
    fun observeListeningStats(userId: String): Flow<List<ListeningStatsEntity>> {
        return dao.observeListeningStats(userId)
    }

    fun observeAllListeningStats(): Flow<List<ListeningStatsEntity>> {
        return dao.observeAllListeningStats()
    }

    suspend fun recordListeningSession(userId: String, song: SongTrack, listenedSeconds: Int) {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val window = when (hour) {
            in 6..11 -> "MORNING"
            in 12..17 -> "AFTERNOON"
            in 18..22 -> "EVENING"
            else -> "LATE_NIGHT"
        }
        dao.insertListeningStat(
            ListeningStatsEntity(
                userId = userId,
                songId = song.id,
                songTitle = song.title,
                artistName = song.artist,
                artworkUrl = song.artworkUrl,
                durationSec = song.durationSec,
                streamUrl = song.streamUrl,
                downloadLinksJson = json.encodeToString(song.downloadLinks),
                listenedSeconds = listenedSeconds,
                timeWindow = window
            )
        )
    }

    // Offline Downloads
    fun observeDownloadedSongs(userId: String): Flow<List<DownloadedSongEntity>> {
        return dao.observeDownloadedSongs(userId)
    }

    fun observeAllDownloadedSongs(): Flow<List<DownloadedSongEntity>> {
        return dao.observeAllDownloadedSongs()
    }

    suspend fun getOfflineFileForSong(songId: String): File? {
        val file = File(File(context.filesDir, "offline_audio"), "$songId.mp4")
        if (file.exists() && file.length() > 1024L) {
            return file
        }
        val entity = dao.getAnyDownloadForSongId(songId) ?: return null
        val entityFile = File(entity.localFilePath)
        return if (entityFile.exists() && entityFile.length() > 1024L) entityFile else null
    }

    suspend fun saveDownloadedSongRecord(userId: String, song: SongTrack, file: File) {
        dao.upsertDownloadedSong(
            DownloadedSongEntity(
                userId = userId,
                songId = song.id,
                title = song.title,
                artist = song.artist,
                artistId = song.artistId,
                album = song.album,
                albumId = song.albumId,
                artworkUrl = song.artworkUrl,
                durationSec = song.durationSec,
                localFilePath = file.absolutePath,
                fileSizeBytes = file.length()
            )
        )
    }

    suspend fun removeDownloadedSong(userId: String, songId: String) {
        dao.deleteDownloadedSong(userId, songId)
        val file = File(File(context.filesDir, "offline_audio"), "$songId.mp4")
        if (file.exists()) {
            file.delete()
        }
    }

    // Feedback Reports (Master Admin Inbox)
    fun observeAllFeedbackReports(): Flow<List<FeedbackReportEntity>> {
        return dao.observeAllFeedbackReports()
    }

    suspend fun submitFeedbackReport(
        userId: String,
        userName: String,
        category: String,
        message: String
    ) {
        val cleanMsg = message.trim()
        if (cleanMsg.isBlank()) return
        dao.insertFeedbackReport(
            FeedbackReportEntity(
                userId = userId,
                userName = userName,
                category = category,
                message = cleanMsg,
                status = "OPEN"
            )
        )
    }

    suspend fun updateFeedbackReportStatus(reportId: Long, newStatus: String) {
        dao.updateFeedbackStatus(reportId, newStatus)
    }

    suspend fun deleteFeedbackReport(reportId: Long) {
        dao.deleteFeedbackReport(reportId)
    }

    // Backup & Restore JSON
    suspend fun exportBackupJson(userId: String): String = withContext(Dispatchers.IO) {
        val payload = PulseBeatBackupPayload(
            userId = userId,
            likedSongs = dao.getLikedSongsNow(userId),
            playlists = dao.getPlaylistsNow(userId),
            recentSongs = dao.getRecentSongsNow(userId),
            searchHistory = dao.getSearchHistoryNow(userId),
            listeningStats = dao.getListeningStatsNow(userId)
        )
        json.encodeToString(payload)
    }

    suspend fun importBackupJson(targetUserId: String, rawJson: String): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val payload = json.decodeFromString<PulseBeatBackupPayload>(rawJson)
            var count = 0
            payload.likedSongs.forEach {
                dao.insertLikedSong(it.copy(userId = targetUserId))
                count++
            }
            payload.playlists.forEach {
                dao.upsertPlaylist(it.copy(userId = targetUserId))
                count++
            }
            payload.recentSongs.forEach {
                dao.upsertRecentSong(it.copy(userId = targetUserId))
                count++
            }
            payload.searchHistory.forEach {
                dao.upsertSearchQuery(it.copy(userId = targetUserId))
            }
            payload.listeningStats.forEach {
                dao.insertListeningStat(it.copy(id = 0, userId = targetUserId))
            }
            Result.success(count)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Local MediaStore Audio Scanner
    suspend fun scanLocalDeviceAudio(): List<SongTrack> = withContext(Dispatchers.IO) {
        val results = mutableListOf<SongTrack>()
        try {
            val projection = arrayOf(
                MediaStore.Audio.Media._ID,
                MediaStore.Audio.Media.TITLE,
                MediaStore.Audio.Media.ARTIST,
                MediaStore.Audio.Media.ALBUM,
                MediaStore.Audio.Media.ALBUM_ID,
                MediaStore.Audio.Media.DURATION,
                MediaStore.Audio.Media.IS_MUSIC
            )
            val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"
            val sortOrder = "${MediaStore.Audio.Media.DATE_ADDED} DESC"
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                null,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)

                while (cursor.moveToNext()) {
                    val mediaId = cursor.getLong(idCol)
                    val title = cursor.getString(titleCol)?.takeIf { it.isNotBlank() } ?: "Unknown Track"
                    val rawArtist = cursor.getString(artistCol)
                    val artist = if (rawArtist.isNullOrBlank() || rawArtist == "<unknown>") "Local Artist" else rawArtist
                    val album = cursor.getString(albumCol) ?: "On-Device Audio"
                    val albumId = cursor.getLong(albumIdCol)
                    val durationMs = cursor.getLong(durationCol)
                    if (durationMs < 5_000L) continue

                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        mediaId
                    ).toString()
                    val artworkUri = ContentUris.withAppendedId(
                        android.net.Uri.parse("content://media/external/audio/albumart"),
                        albumId
                    ).toString()

                    results.add(
                        SongTrack(
                            id = "local-$mediaId",
                            title = title,
                            artist = artist,
                            album = album,
                            artworkUrl = artworkUri,
                            durationSec = (durationMs / 1000L).toInt(),
                            streamUrl = contentUri,
                            isLocal = true,
                            localUri = contentUri
                        )
                    )
                }
            }
        } catch (_: Exception) {
        }
        results
    }

    private fun SongTrack.toLikedEntity(userId: String) = LikedSongEntity(
        userId = userId,
        songId = id,
        title = title,
        artist = artist,
        artistId = artistId,
        album = album,
        albumId = albumId,
        artworkUrl = artworkUrl,
        durationSec = durationSec,
        streamUrl = streamUrl,
        downloadLinksJson = json.encodeToString(downloadLinks),
        isLocal = isLocal,
        localUri = localUri
    )

    private fun SongTrack.toRecentEntity(userId: String) = RecentSongEntity(
        userId = userId,
        songId = id,
        title = title,
        artist = artist,
        artistId = artistId,
        album = album,
        albumId = albumId,
        artworkUrl = artworkUrl,
        durationSec = durationSec,
        streamUrl = streamUrl,
        downloadLinksJson = json.encodeToString(downloadLinks),
        isLocal = isLocal,
        localUri = localUri,
        playedAt = System.currentTimeMillis()
    )

    private fun LikedSongEntity.toSongTrack(): SongTrack {
        val links = try {
            json.decodeFromString<List<DownloadLink>>(downloadLinksJson)
        } catch (_: Exception) {
            emptyList()
        }
        return SongTrack(
            id = songId,
            title = title,
            artist = artist,
            artistId = artistId,
            album = album,
            albumId = albumId,
            artworkUrl = artworkUrl,
            durationSec = durationSec,
            streamUrl = streamUrl,
            downloadLinks = links,
            isLocal = isLocal,
            localUri = localUri
        )
    }

    private fun RecentSongEntity.toSongTrack(): SongTrack {
        val links = try {
            json.decodeFromString<List<DownloadLink>>(downloadLinksJson)
        } catch (_: Exception) {
            emptyList()
        }
        return SongTrack(
            id = songId,
            title = title,
            artist = artist,
            artistId = artistId,
            album = album,
            albumId = albumId,
            artworkUrl = artworkUrl,
            durationSec = durationSec,
            streamUrl = streamUrl,
            downloadLinks = links,
            isLocal = isLocal,
            localUri = localUri
        )
    }

    fun downloadedEntityToSongTrack(entity: DownloadedSongEntity): SongTrack {
        val fileUri = File(entity.localFilePath).toURI().toString()
        return SongTrack(
            id = entity.songId,
            title = entity.title,
            artist = entity.artist,
            artistId = entity.artistId,
            album = entity.album,
            albumId = entity.albumId,
            artworkUrl = entity.artworkUrl,
            durationSec = entity.durationSec,
            streamUrl = fileUri,
            isLocal = false,
            localUri = fileUri
        )
    }

    fun statEntityToSongTrack(entity: ListeningStatsEntity): SongTrack {
        val links = try {
            json.decodeFromString<List<DownloadLink>>(entity.downloadLinksJson)
        } catch (_: Exception) {
            emptyList()
        }
        return SongTrack(
            id = entity.songId,
            title = entity.songTitle,
            artist = entity.artistName,
            artworkUrl = entity.artworkUrl,
            durationSec = entity.durationSec,
            streamUrl = entity.streamUrl,
            downloadLinks = links
        )
    }
}
