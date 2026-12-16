package com.kynarec.kmusic.data.db

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.kynarec.kmusic.data.db.dao.AlbumDao
import com.kynarec.kmusic.data.db.dao.ArtistDao
import com.kynarec.kmusic.data.db.dao.GithubDao
import com.kynarec.kmusic.data.db.dao.PersistedQueueDao
import com.kynarec.kmusic.data.db.dao.PlaylistDao
import com.kynarec.kmusic.data.db.dao.SearchQueryDao
import com.kynarec.kmusic.data.db.dao.SongDao
import com.kynarec.kmusic.data.db.entities.Album
import com.kynarec.kmusic.data.db.entities.Artist
import com.kynarec.kmusic.data.db.entities.GitHubRelease
import com.kynarec.kmusic.data.db.entities.PersistedQueueItem
import com.kynarec.kmusic.data.db.entities.Playlist
import com.kynarec.kmusic.data.db.entities.SearchQuery
import com.kynarec.kmusic.data.db.entities.Song
import com.kynarec.kmusic.data.db.entities.SongAlbumMap
import com.kynarec.kmusic.data.db.entities.SongPlaylistMap

@Database(
    entities = [
        Song::class,
        PersistedQueueItem::class,
        SearchQuery::class,
        Playlist::class,
        SongPlaylistMap::class,
        Album::class,
        SongAlbumMap::class,
        Artist::class,
        GitHubRelease::class
    ],
    autoMigrations = [
        AutoMigration(from = 12, to = 13)
    ],
    version = KmusicDatabase.CURRENT_VERSION
)
@TypeConverters(Converters::class)
abstract class KmusicDatabase : RoomDatabase() {
    abstract fun songDao(): SongDao
    abstract fun persistedQueueDao(): PersistedQueueDao
    abstract fun searchQueryDao(): SearchQueryDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun albumDao(): AlbumDao
    abstract fun artistDao(): ArtistDao
    abstract fun githubDao(): GithubDao

    companion object {
        const val DATABASE_NAME = "kmusic.db"
        const val CURRENT_VERSION = 13
        const val MIN_SUPPORTED_IMPORT_VERSION = 10

        @Volatile private var INSTANCE: KmusicDatabase? = null

        fun buildDatabase(context: Context, dbName: String = DATABASE_NAME): KmusicDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                KmusicDatabase::class.java,
                dbName
            )
                //                    .addMigrations(MIGRATION_1_2)
                .addMigrations(MIGRATION_10_11)
                .addMigrations(MIGRATION_11_12)
                .fallbackToDestructiveMigration(false)
                .build()
        }

        fun getDatabase(context: Context): KmusicDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context, DATABASE_NAME).also { INSTANCE = it }
            }
        }

        fun closeDatabase() {
            synchronized(this) {
                INSTANCE?.close()
                INSTANCE = null
            }
        }

        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // 1. Create the new table with 'DEFAULT 0' for position
                db.execSQL("""
            CREATE TABLE IF NOT EXISTS `SongPlaylistMap_new` (
                `songId` TEXT NOT NULL, 
                `playlistId` INTEGER NOT NULL, 
                `position` INTEGER NOT NULL DEFAULT 0, 
                PRIMARY KEY(`songId`, `playlistId`), 
                FOREIGN KEY(`songId`) REFERENCES `Song`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , 
                FOREIGN KEY(`playlistId`) REFERENCES `Playlist`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE 
            )
        """.trimIndent())

                // 2. Copy the data
                db.execSQL("""
            INSERT INTO `SongPlaylistMap_new` (songId, playlistId, position)
            SELECT songId, playlistId, position FROM `SongPlaylistMap`
        """.trimIndent())

                // 3. Drop the old table
                db.execSQL("DROP TABLE `SongPlaylistMap`")

                // 4. Rename the new table
                db.execSQL("ALTER TABLE `SongPlaylistMap_new` RENAME TO `SongPlaylistMap`")

                // 5. Re-create indices (Room identifies indices by specific names)
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_SongPlaylistMap_songId` ON `SongPlaylistMap` (`songId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_SongPlaylistMap_playlistId` ON `SongPlaylistMap` (`playlistId`)")
            }
        }

        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE Playlist ADD COLUMN isEditable INTEGER NOT NULL DEFAULT 1"
                )
                db.execSQL(
                    "ALTER TABLE Playlist ADD COLUMN isYoutubePlaylist INTEGER NOT NULL DEFAULT 0"
                )
            }
        }
    }

}
