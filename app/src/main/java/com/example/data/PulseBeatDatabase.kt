package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "user_accounts")
data class UserAccountEntity(
    @PrimaryKey val userId: String, // e.g., "GUEST" or "PB-4829"
    val displayName: String,
    val avatarColorHex: String,
    val passwordSalt: String = "",
    val passwordHash: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(tableName = "liked_songs", primaryKeys = ["userId", "songId"])
data class LikedSongEntity(
    val userId: String,
    val songId: String,
    val title: String,
    val artist: String,
    val artistId: String = "",
    val album: String = "",
    val albumId: String = "",
    val artworkUrl: String = "",
    val durationSec: Int = 0,
    val streamUrl: String = "",
    val downloadLinksJson: String = "[]",
    val isLocal: Boolean = false,
    val localUri: String = "",
    val likedAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey val playlistId: String,
    val userId: String,
    val name: String,
    val songsJson: String = "[]",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(tableName = "recent_songs", primaryKeys = ["userId", "songId"])
data class RecentSongEntity(
    val userId: String,
    val songId: String,
    val title: String,
    val artist: String,
    val artistId: String = "",
    val album: String = "",
    val albumId: String = "",
    val artworkUrl: String = "",
    val durationSec: Int = 0,
    val streamUrl: String = "",
    val downloadLinksJson: String = "[]",
    val isLocal: Boolean = false,
    val localUri: String = "",
    val playedAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(tableName = "search_history", primaryKeys = ["userId", "query"])
data class SearchHistoryEntity(
    val userId: String,
    val query: String,
    val searchedAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(tableName = "listening_stats")
data class ListeningStatsEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: String,
    val songId: String,
    val songTitle: String,
    val artistName: String,
    val artworkUrl: String,
    val durationSec: Int,
    val streamUrl: String,
    val downloadLinksJson: String = "[]",
    val listenedSeconds: Int,
    val timeWindow: String, // "MORNING", "AFTERNOON", "EVENING", "LATE_NIGHT"
    val recordedAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(tableName = "downloaded_songs", primaryKeys = ["userId", "songId"])
data class DownloadedSongEntity(
    val userId: String,
    val songId: String,
    val title: String,
    val artist: String,
    val artistId: String = "",
    val album: String = "",
    val albumId: String = "",
    val artworkUrl: String = "",
    val durationSec: Int = 0,
    val localFilePath: String,
    val fileSizeBytes: Long = 0L,
    val downloadedAt: Long = System.currentTimeMillis()
)

@Dao
interface PulseBeatDao {
    // Accounts
    @Query("SELECT * FROM user_accounts ORDER BY CASE WHEN userId = 'GUEST' THEN 0 ELSE 1 END, createdAt ASC")
    fun observeAccounts(): Flow<List<UserAccountEntity>>

    @Query("SELECT * FROM user_accounts WHERE UPPER(userId) = UPPER(:code) LIMIT 1")
    suspend fun getAccountByCode(code: String): UserAccountEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAccount(account: UserAccountEntity)

    // Liked Songs
    @Query("SELECT * FROM liked_songs WHERE userId = :userId ORDER BY likedAt DESC")
    fun observeLikedSongs(userId: String): Flow<List<LikedSongEntity>>

    @Query("SELECT * FROM liked_songs WHERE userId = :userId ORDER BY likedAt DESC")
    suspend fun getLikedSongsNow(userId: String): List<LikedSongEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLikedSong(song: LikedSongEntity)

    @Query("DELETE FROM liked_songs WHERE userId = :userId AND songId = :songId")
    suspend fun deleteLikedSong(userId: String, songId: String)

    // Playlists
    @Query("SELECT * FROM playlists WHERE userId = :userId ORDER BY updatedAt DESC")
    fun observePlaylists(userId: String): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM playlists WHERE userId = :userId ORDER BY updatedAt DESC")
    suspend fun getPlaylistsNow(userId: String): List<PlaylistEntity>

    @Query("SELECT * FROM playlists WHERE playlistId = :playlistId AND userId = :userId LIMIT 1")
    suspend fun getPlaylistById(userId: String, playlistId: String): PlaylistEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaylist(playlist: PlaylistEntity)

    @Update
    suspend fun updatePlaylist(playlist: PlaylistEntity)

    @Query("DELETE FROM playlists WHERE playlistId = :playlistId AND userId = :userId")
    suspend fun deletePlaylist(userId: String, playlistId: String)

    // Recent Songs
    @Query("SELECT * FROM recent_songs WHERE userId = :userId ORDER BY playedAt DESC LIMIT 30")
    fun observeRecentSongs(userId: String): Flow<List<RecentSongEntity>>

    @Query("SELECT * FROM recent_songs WHERE userId = :userId ORDER BY playedAt DESC LIMIT 30")
    suspend fun getRecentSongsNow(userId: String): List<RecentSongEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecentSong(song: RecentSongEntity)

    // Search History
    @Query("SELECT * FROM search_history WHERE userId = :userId ORDER BY searchedAt DESC LIMIT 12")
    fun observeSearchHistory(userId: String): Flow<List<SearchHistoryEntity>>

    @Query("SELECT * FROM search_history WHERE userId = :userId ORDER BY searchedAt DESC LIMIT 12")
    suspend fun getSearchHistoryNow(userId: String): List<SearchHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSearchQuery(entry: SearchHistoryEntity)

    @Query("DELETE FROM search_history WHERE userId = :userId AND query = :query")
    suspend fun deleteSearchQuery(userId: String, query: String)

    @Query("DELETE FROM search_history WHERE userId = :userId")
    suspend fun clearSearchHistory(userId: String)

    // Listening Stats
    @Query("SELECT * FROM listening_stats WHERE userId = :userId ORDER BY recordedAt DESC")
    fun observeListeningStats(userId: String): Flow<List<ListeningStatsEntity>>

    @Query("SELECT * FROM listening_stats WHERE userId = :userId ORDER BY recordedAt DESC")
    suspend fun getListeningStatsNow(userId: String): List<ListeningStatsEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertListeningStat(stat: ListeningStatsEntity)

    // Downloaded Songs
    @Query("SELECT * FROM downloaded_songs WHERE userId = :userId ORDER BY downloadedAt DESC")
    fun observeDownloadedSongs(userId: String): Flow<List<DownloadedSongEntity>>

    @Query("SELECT * FROM downloaded_songs WHERE userId = :userId ORDER BY downloadedAt DESC")
    suspend fun getDownloadedSongsNow(userId: String): List<DownloadedSongEntity>

    @Query("SELECT * FROM downloaded_songs WHERE songId = :songId LIMIT 1")
    suspend fun getAnyDownloadForSongId(songId: String): DownloadedSongEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDownloadedSong(song: DownloadedSongEntity)

    @Query("DELETE FROM downloaded_songs WHERE userId = :userId AND songId = :songId")
    suspend fun deleteDownloadedSong(userId: String, songId: String)
}

@Database(
    entities = [
        UserAccountEntity::class,
        LikedSongEntity::class,
        PlaylistEntity::class,
        RecentSongEntity::class,
        SearchHistoryEntity::class,
        ListeningStatsEntity::class,
        DownloadedSongEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class PulseBeatDatabase : RoomDatabase() {
    abstract fun dao(): PulseBeatDao

    companion object {
        @Volatile
        private var INSTANCE: PulseBeatDatabase? = null

        fun getInstance(context: Context): PulseBeatDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    PulseBeatDatabase::class.java,
                    "pulsebeat_room.db"
                ).fallbackToDestructiveMigration().build().also { INSTANCE = it }
            }
        }
    }
}
