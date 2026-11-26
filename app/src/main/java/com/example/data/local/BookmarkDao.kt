package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface BookmarkDao {

    // Автори в закладках
    @Query("SELECT * FROM bookmarked_creators ORDER BY savedAt DESC")
    fun observeBookmarkedCreators(): Flow<List<BookmarkedCreatorEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM bookmarked_creators WHERE LOWER(username) = LOWER(:username))")
    fun observeIsCreatorBookmarked(username: String): Flow<Boolean>

    @Query("SELECT * FROM bookmarked_creators WHERE LOWER(username) = LOWER(:username) LIMIT 1")
    suspend fun getCreator(username: String): BookmarkedCreatorEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCreator(creator: BookmarkedCreatorEntity)

    @Query("DELETE FROM bookmarked_creators WHERE LOWER(username) = LOWER(:username)")
    suspend fun deleteCreator(username: String)

    // Відео в закладках
    @Query("SELECT * FROM bookmarked_media ORDER BY savedAt DESC")
    fun observeBookmarkedMedia(): Flow<List<BookmarkedMediaEntity>>

    @Query("SELECT gifId FROM bookmarked_media")
    fun observeBookmarkedMediaIds(): Flow<List<String>>

    @Query("SELECT * FROM bookmarked_media WHERE gifId = :gifId LIMIT 1")
    suspend fun getMedia(gifId: String): BookmarkedMediaEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMedia(media: BookmarkedMediaEntity)

    @Query("DELETE FROM bookmarked_media WHERE gifId = :gifId")
    suspend fun deleteMedia(gifId: String)

    // Теги в закладках
    @Query("SELECT * FROM bookmarked_tags ORDER BY savedAt DESC")
    fun observeBookmarkedTags(): Flow<List<BookmarkedTagEntity>>

    @Query("SELECT tagName FROM bookmarked_tags")
    fun observeBookmarkedTagNames(): Flow<List<String>>

    @Query("SELECT * FROM bookmarked_tags WHERE LOWER(tagName) = LOWER(:tagName) LIMIT 1")
    suspend fun getTag(tagName: String): BookmarkedTagEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTag(tag: BookmarkedTagEntity)

    @Query("DELETE FROM bookmarked_tags WHERE LOWER(tagName) = LOWER(:tagName)")
    suspend fun deleteTag(tagName: String)

    // Постійна історія завантажених відео (зберігається навіть після очищення списку завантажень)
    @Query("SELECT gifId FROM downloaded_history")
    fun observeDownloadedHistoryGifIds(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun recordDownloadedHistory(entry: DownloadedHistoryEntity)

    @Query("DELETE FROM downloaded_history WHERE gifId = :gifId")
    suspend fun removeDownloadedHistory(gifId: String)
}
