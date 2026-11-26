package com.example.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

class DownloadTypeConverters {
    @TypeConverter
    fun fromStatus(status: DownloadStatus): String = status.name

    @TypeConverter
    fun toStatus(value: String): DownloadStatus =
        runCatching { DownloadStatus.valueOf(value) }.getOrDefault(DownloadStatus.FAILED)

    @TypeConverter
    fun fromQuality(quality: DownloadQuality): String = quality.name

    @TypeConverter
    fun toQuality(value: String): DownloadQuality =
        runCatching { DownloadQuality.valueOf(value) }.getOrDefault(DownloadQuality.HD)
}

@Database(
    entities = [
        DownloadEntity::class,
        BookmarkedCreatorEntity::class,
        BookmarkedMediaEntity::class,
        BookmarkedTagEntity::class,
        DownloadedHistoryEntity::class
    ],
    version = 2,
    exportSchema = false
)
@TypeConverters(DownloadTypeConverters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun downloadDao(): DownloadDao
    abstract fun bookmarkDao(): BookmarkDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `bookmarked_creators` (
                        `username` TEXT NOT NULL,
                        `displayName` TEXT NOT NULL,
                        `avatarUrl` TEXT,
                        `verified` INTEGER NOT NULL,
                        `savedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`username`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `bookmarked_media` (
                        `gifId` TEXT NOT NULL,
                        `authorUsername` TEXT NOT NULL,
                        `authorDisplayName` TEXT NOT NULL,
                        `authorAvatarUrl` TEXT,
                        `authorVerified` INTEGER NOT NULL,
                        `hdUrl` TEXT,
                        `sdUrl` TEXT,
                        `posterUrl` TEXT,
                        `thumbnailUrl` TEXT,
                        `durationSec` REAL NOT NULL,
                        `hasAudio` INTEGER NOT NULL,
                        `width` INTEGER NOT NULL,
                        `height` INTEGER NOT NULL,
                        `views` INTEGER NOT NULL,
                        `likes` INTEGER NOT NULL,
                        `tagsCsv` TEXT NOT NULL,
                        `isImage` INTEGER NOT NULL,
                        `savedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`gifId`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `bookmarked_tags` (
                        `tagName` TEXT NOT NULL,
                        `savedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`tagName`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `downloaded_history` (
                        `gifId` TEXT NOT NULL,
                        `lastQuality` TEXT NOT NULL,
                        `downloadedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`gifId`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO `downloaded_history` (`gifId`, `lastQuality`, `downloadedAt`)
                    SELECT `gifId`, `quality`, `updatedAt` FROM `downloads` WHERE `status` = 'COMPLETED'
                    """.trimIndent()
                )
            }
        }
    }
}
