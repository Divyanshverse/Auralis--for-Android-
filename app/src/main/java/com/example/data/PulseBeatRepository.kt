package com.example.data

import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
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
    val autoPlaySimilar: Boolean = true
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
    private val db = PulseBeatDatabase.getInstance(context)
    private val dao = db.dao()

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        encodeDefaults = true
    }

    private val KEY_ACTIVE_USER = stringPreferencesKey("active_user_id")

    private fun presetKey(userId: String) = stringPreferencesKey("preset_$userId")
    private fun normKey(userId: String) = booleanPreferencesKey("norm_$userId")
    private fun crossfadeKey(userId: String) = intPreferencesKey("crossfade_$userId")
    private fun speedKey(userId: String) = floatPreferencesKey("speed_$userId")
    private fun qualityKey(userId: String) = intPreferencesKey("quality_$userId")
    private fun autoPlayKey(userId: String) = booleanPreferencesKey("autoplay_$userId")

    val defaultSearchChips = listOf(
        "Trending Hindi",
        "Blinding Lights",
        "Lofi Chill",
        "Arijit Singh"
    )

    suspend fun ensureGuestAccountInitialized() {
        val guest = dao.getAccountByCode("GUEST")
        if (guest == null) {
            dao.upsertAccount(
                UserAccountEntity(
                    userId = "GUEST",
                    displayName = "Guest Listener",
                    avatarColorHex = "#1DB954"
                )
            )
            seedDefaultSearchesForUser("GUEST")
        }
    }

    private suspend fun seedDefaultSearchesForUser(userId: String) {
        val existing = dao.getSearchHistoryNow(userId)
        if (existing.isEmpty()) {
            val baseTime = System.currentTimeMillis()
            defaultSearchChips.reversed().forEachIndexed { idx, chip ->
                dao.upsertSearchQuery(
                    SearchHistoryEntity(
                        userId = userId,
                        query = chip,
                        searchedAt = baseTime + idx * 10L
                    )
                )
            }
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
                autoPlaySimilar = prefs[autoPlayKey(userId)] ?: true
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

    // Accounts
    fun observeAccounts(): Flow<List<UserAccountEntity>> = dao.observeAccounts()

    suspend fun generateUniqueUserCode(): String {
        repeat(40) {
            val num = Random.nextInt(1000, 10000)
            val candidate = "PB-$num"
            if (dao.getAccountByCode(candidate) == null) {
                return candidate
            }
        }
        return "PB-${Random.nextInt(1000, 9999)}"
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
            if (cleaned == "GUEST") {
                return Result.failure(IllegalArgumentException("GUEST is a reserved code"))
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
        seedDefaultSearchesForUser(codeToUse)
        setActiveUser(codeToUse)
        return Result.success(entity)
    }

    suspend fun signInWithCode(code: String, password: String): Result<UserAccountEntity> {
        val cleaned = code.trim().uppercase()
        if (cleaned == "GUEST") {
            ensureGuestAccountInitialized()
            val guest = dao.getAccountByCode("GUEST")!!
            setActiveUser("GUEST")
            return Result.success(guest)
        }
        val account = dao.getAccountByCode(cleaned)
            ?: return Result.failure(IllegalArgumentException("Account code not found"))
        val valid = AuthCrypto.verifyPasswordConstantTime(password, account.passwordSalt, account.passwordHash)
        if (!valid) {
            return Result.failure(IllegalArgumentException("Invalid password for $cleaned"))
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
            list.map { entity ->
                val tracks = try {
                    json.decodeFromString<List<SongTrack>>(entity.songsJson)
                } catch (_: Exception) {
                    emptyList()
                }
                CustomPlaylistModel(
                    playlistId = entity.playlistId,
                    userId = entity.userId,
                    name = entity.name,
                    songs = tracks,
                    createdAt = entity.createdAt,
                    updatedAt = entity.updatedAt
                )
            }
        }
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

    suspend fun renamePlaylist(userId: String, playlistId: String, newName: String) {
        val entity = dao.getPlaylistById(userId, playlistId) ?: return
        val cleaned = newName.trim().ifBlank { entity.name }
        dao.updatePlaylist(entity.copy(name = cleaned, updatedAt = System.currentTimeMillis()))
    }

    suspend fun deletePlaylist(userId: String, playlistId: String) {
        dao.deletePlaylist(userId, playlistId)
    }

    suspend fun checkDuplicateInPlaylist(userId: String, playlistId: String, song: SongTrack): Boolean {
        val entity = dao.getPlaylistById(userId, playlistId) ?: return false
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
        val entity = dao.getPlaylistById(userId, playlistId) ?: return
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
        val entity = dao.getPlaylistById(userId, playlistId) ?: return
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
        val entity = dao.getPlaylistById(userId, playlistId) ?: return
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

    // Listening Stats (Wrapped)
    fun observeListeningStats(userId: String): Flow<List<ListeningStatsEntity>> {
        return dao.observeListeningStats(userId)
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
