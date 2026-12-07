package com.example.data.local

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
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val artworkType: String,
    val isBuiltIn: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "playlist_tracks", primaryKeys = ["playlistId", "trackId"])
data class PlaylistTrackCrossRef(
    val playlistId: Long,
    val trackId: String,
    val addedAt: Long = System.currentTimeMillis(),
)

data class PlaylistWithCountRow(
    val id: Long,
    val name: String,
    val artworkType: String,
    val isBuiltIn: Boolean,
    val trackCount: Int,
)

@Entity(tableName = "custom_eq_presets")
data class CustomEqPresetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val bandsCsv: String,
    val bassBoostStrength: Int,
    val virtualizerStrength: Int,
    val reverbPresetName: String,
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "recently_played")
data class RecentlyPlayedEntity(
    @PrimaryKey val trackId: String,
    val playedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "imported_tracks")
data class ImportedTrackEntity(
    @PrimaryKey val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val genre: String,
    val durationMs: Long,
    val uriString: String,
    val addedAt: Long = System.currentTimeMillis(),
    val mimeType: String? = null,
    val formatLabel: String = "AUDIO",
)

@Entity(tableName = "track_metadata_overrides")
data class TrackMetadataOverrideEntity(
    @PrimaryKey val trackId: String,
    val customTitle: String? = null,
    val customArtist: String? = null,
    val customAlbum: String? = null,
    val customArtworkUri: String? = null,
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "favorite_tracks")
data class FavoriteTrackEntity(
    @PrimaryKey val trackId: String,
    val favoritedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "track_play_stats")
data class TrackPlayStatsEntity(
    @PrimaryKey val trackId: String,
    val playCount: Int = 0,
    val totalListenMs: Long = 0L,
    val lastPlayedAt: Long = System.currentTimeMillis(),
    val lastPositionMs: Long = 0L,
)

data class ListeningSummaryRow(
    val totalPlays: Int = 0,
    val totalListenMs: Long = 0L,
)

@Entity(tableName = "track_lyrics")
data class TrackLyricsEntity(
    @PrimaryKey val trackId: String,
    val rawLrc: String,
    val updatedAt: Long = System.currentTimeMillis(),
)

@Dao
interface PlaylistDao {
    @Query(
        """
        SELECT p.id, p.name, p.artworkType, p.isBuiltIn, COUNT(pt.trackId) AS trackCount
        FROM playlists p
        LEFT JOIN playlist_tracks pt ON p.id = pt.playlistId
        GROUP BY p.id
        ORDER BY p.isBuiltIn DESC, p.createdAt ASC
        """
    )
    fun observePlaylistsWithCounts(): Flow<List<PlaylistWithCountRow>>

    @Query("SELECT trackId FROM playlist_tracks WHERE playlistId = :playlistId ORDER BY addedAt ASC")
    fun observeTrackIdsForPlaylist(playlistId: Long): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Query("UPDATE playlists SET name = :newName WHERE id = :playlistId")
    suspend fun renamePlaylist(playlistId: Long, newName: String)

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylist(playlistId: Long)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun clearPlaylistTracks(playlistId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addTrackToPlaylist(crossRef: PlaylistTrackCrossRef)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId AND trackId = :trackId")
    suspend fun removeTrackFromPlaylist(playlistId: Long, trackId: String)
}

@Dao
interface CustomEqPresetDao {
    @Query("SELECT * FROM custom_eq_presets ORDER BY updatedAt DESC")
    fun observeCustomPresets(): Flow<List<CustomEqPresetEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPreset(preset: CustomEqPresetEntity): Long

    @Query("UPDATE custom_eq_presets SET name = :newName, updatedAt = :updatedAt WHERE id = :id")
    suspend fun renamePreset(id: Long, newName: String, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM custom_eq_presets WHERE id = :id")
    suspend fun deletePreset(id: Long)

    @Query("DELETE FROM custom_eq_presets")
    suspend fun clearAll()
}

@Dao
interface RecentlyPlayedDao {
    @Query("SELECT trackId FROM recently_played ORDER BY playedAt DESC LIMIT 20")
    fun observeRecentTrackIds(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun recordPlayed(entry: RecentlyPlayedEntity)
}

@Dao
interface ImportedTrackDao {
    @Query("SELECT * FROM imported_tracks ORDER BY addedAt DESC")
    fun observeImportedTracks(): Flow<List<ImportedTrackEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertImported(track: ImportedTrackEntity)
}

@Dao
interface TrackMetadataOverrideDao {
    @Query("SELECT * FROM track_metadata_overrides")
    fun observeOverrides(): Flow<List<TrackMetadataOverrideEntity>>

    @Query("SELECT * FROM track_metadata_overrides")
    suspend fun getAllOverrides(): List<TrackMetadataOverrideEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertOverride(override: TrackMetadataOverrideEntity)

    @Query("DELETE FROM track_metadata_overrides WHERE trackId = :trackId")
    suspend fun deleteOverride(trackId: String)
}

@Dao
interface FavoriteTrackDao {
    @Query("SELECT trackId FROM favorite_tracks ORDER BY favoritedAt DESC")
    fun observeFavoriteIds(): Flow<List<String>>

    @Query("SELECT EXISTS(SELECT 1 FROM favorite_tracks WHERE trackId = :trackId)")
    suspend fun isFavorite(trackId: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addFavorite(entry: FavoriteTrackEntity)

    @Query("DELETE FROM favorite_tracks WHERE trackId = :trackId")
    suspend fun removeFavorite(trackId: String)
}

@Dao
interface TrackPlayStatsDao {
    @Query("SELECT * FROM track_play_stats ORDER BY playCount DESC, lastPlayedAt DESC")
    fun observeStats(): Flow<List<TrackPlayStatsEntity>>

    @Query("SELECT COALESCE(SUM(playCount), 0) AS totalPlays, COALESCE(SUM(totalListenMs), 0) AS totalListenMs FROM track_play_stats")
    fun observeSummary(): Flow<ListeningSummaryRow>

    @Query("SELECT * FROM track_play_stats WHERE trackId = :trackId LIMIT 1")
    suspend fun getById(trackId: String): TrackPlayStatsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: TrackPlayStatsEntity)

    @Query("UPDATE track_play_stats SET lastPositionMs = :positionMs, lastPlayedAt = :updatedAt WHERE trackId = :trackId")
    suspend fun updateLastPosition(trackId: String, positionMs: Long, updatedAt: Long): Int
}

@Dao
interface TrackLyricsDao {
    @Query("SELECT * FROM track_lyrics WHERE trackId = :trackId LIMIT 1")
    suspend fun getLyrics(trackId: String): TrackLyricsEntity?

    @Query("SELECT * FROM track_lyrics WHERE trackId = :trackId LIMIT 1")
    fun observeLyrics(trackId: String): Flow<TrackLyricsEntity?>

    @Query("SELECT * FROM track_lyrics")
    suspend fun getAllLyrics(): List<TrackLyricsEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLyrics(entry: TrackLyricsEntity)

    @Query("DELETE FROM track_lyrics WHERE trackId = :trackId")
    suspend fun deleteLyrics(trackId: String)
}

@Database(
    entities = [
        PlaylistEntity::class,
        PlaylistTrackCrossRef::class,
        CustomEqPresetEntity::class,
        RecentlyPlayedEntity::class,
        ImportedTrackEntity::class,
        TrackMetadataOverrideEntity::class,
        FavoriteTrackEntity::class,
        TrackPlayStatsEntity::class,
        TrackLyricsEntity::class,
    ],
    version = 5,
    exportSchema = false,
)
abstract class NexoDatabase : RoomDatabase() {
    abstract fun playlistDao(): PlaylistDao
    abstract fun customEqPresetDao(): CustomEqPresetDao
    abstract fun recentlyPlayedDao(): RecentlyPlayedDao
    abstract fun importedTrackDao(): ImportedTrackDao
    abstract fun trackMetadataOverrideDao(): TrackMetadataOverrideDao
    abstract fun favoriteTrackDao(): FavoriteTrackDao
    abstract fun trackPlayStatsDao(): TrackPlayStatsDao
    abstract fun trackLyricsDao(): TrackLyricsDao

    companion object {
        @Volatile
        private var INSTANCE: NexoDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE imported_tracks ADD COLUMN mimeType TEXT")
                db.execSQL("ALTER TABLE imported_tracks ADD COLUMN formatLabel TEXT NOT NULL DEFAULT 'AUDIO'")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `track_metadata_overrides` (
                        `trackId` TEXT NOT NULL,
                        `customTitle` TEXT,
                        `customArtist` TEXT,
                        `customAlbum` TEXT,
                        `customArtworkUri` TEXT,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`trackId`)
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `favorite_tracks` (
                        `trackId` TEXT NOT NULL,
                        `favoritedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`trackId`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `track_play_stats` (
                        `trackId` TEXT NOT NULL,
                        `playCount` INTEGER NOT NULL,
                        `totalListenMs` INTEGER NOT NULL,
                        `lastPlayedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`trackId`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `track_lyrics` (
                        `trackId` TEXT NOT NULL,
                        `rawLrc` TEXT NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`trackId`)
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE track_play_stats ADD COLUMN lastPositionMs INTEGER NOT NULL DEFAULT 0")
            }
        }

        fun getInstance(context: Context): NexoDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context.applicationContext).also { INSTANCE = it }
            }
        }

        private fun buildDatabase(appContext: Context): NexoDatabase {
            lateinit var db: NexoDatabase
            db = Room.databaseBuilder(
                appContext,
                NexoDatabase::class.java,
                "nexo_music.db",
            )
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                .addCallback(
                    object : Callback() {
                        override fun onCreate(sqliteDb: SupportSQLiteDatabase) {
                            super.onCreate(sqliteDb)
                            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                                seedDefaultPlaylists(db)
                            }
                        }
                    }
                )
                .build()
            return db
        }

        private suspend fun seedDefaultPlaylists(db: NexoDatabase) {
            val playlistDao = db.playlistDao()
            val recentDao = db.recentlyPlayedDao()

            val p1 = playlistDao.insertPlaylist(
                PlaylistEntity(name = "Yêu thích", artworkType = "HEART_PINK", isBuiltIn = true, createdAt = 1)
            )
            val p2 = playlistDao.insertPlaylist(
                PlaylistEntity(name = "Nhạc Chill", artworkType = "STAR_YELLOW", isBuiltIn = true, createdAt = 2)
            )
            val p3 = playlistDao.insertPlaylist(
                PlaylistEntity(name = "Buổi Sáng Vui Vẻ", artworkType = "LEAF_GREEN", isBuiltIn = true, createdAt = 3)
            )
            val p4 = playlistDao.insertPlaylist(
                PlaylistEntity(name = "Thư Giãn", artworkType = "MOON_PURPLE", isBuiltIn = true, createdAt = 4)
            )
            val p5 = playlistDao.insertPlaylist(
                PlaylistEntity(name = "Workout", artworkType = "HEADPHONES_INDIGO", isBuiltIn = true, createdAt = 5)
            )

            // Seed tracks into starter playlists so tapping any playlist shows playable songs right away
            playlistDao.addTrackToPlaylist(PlaylistTrackCrossRef(p1, "sample_better_days"))
            playlistDao.addTrackToPlaylist(PlaylistTrackCrossRef(p1, "sample_sakura_twilight"))
            playlistDao.addTrackToPlaylist(PlaylistTrackCrossRef(p2, "sample_midnight_vinyl"))
            playlistDao.addTrackToPlaylist(PlaylistTrackCrossRef(p2, "sample_better_days"))
            playlistDao.addTrackToPlaylist(PlaylistTrackCrossRef(p3, "sample_starry_meadow"))
            playlistDao.addTrackToPlaylist(PlaylistTrackCrossRef(p4, "sample_sakura_twilight"))
            playlistDao.addTrackToPlaylist(PlaylistTrackCrossRef(p5, "sample_midnight_vinyl"))

            recentDao.recordPlayed(RecentlyPlayedEntity("sample_better_days", System.currentTimeMillis() - 1000))
            recentDao.recordPlayed(RecentlyPlayedEntity("sample_sakura_twilight", System.currentTimeMillis() - 2000))
            recentDao.recordPlayed(RecentlyPlayedEntity("sample_midnight_vinyl", System.currentTimeMillis() - 3000))
            recentDao.recordPlayed(RecentlyPlayedEntity("sample_starry_meadow", System.currentTimeMillis() - 4000))
        }
    }
}
