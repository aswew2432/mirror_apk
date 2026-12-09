package com.mirrorstore.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.mirrorstore.app.data.local.entity.DownloadEntity
import com.mirrorstore.app.data.local.entity.FavoriteAppEntity
import com.mirrorstore.app.data.local.entity.InstalledAppEntity
import com.mirrorstore.app.data.local.entity.PageCacheEntity
import com.mirrorstore.app.data.local.entity.SearchHistoryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads ORDER BY updatedAtEpochMs DESC")
    fun observeAll(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE packageName = :packageName ORDER BY updatedAtEpochMs DESC LIMIT 1")
    fun observeLatestForPackage(packageName: String): Flow<DownloadEntity?>

    @Query("SELECT * FROM downloads WHERE downloadId = :downloadId LIMIT 1")
    suspend fun getById(downloadId: String): DownloadEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DownloadEntity)

    @Query("UPDATE downloads SET status = :status, downloadedBytes = :downloadedBytes, totalBytes = :totalBytes, updatedAtEpochMs = :updatedAt WHERE downloadId = :downloadId")
    suspend fun updateProgress(
        downloadId: String,
        status: String,
        downloadedBytes: Long,
        totalBytes: Long,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("UPDATE downloads SET status = :status, failureReason = :reason, updatedAtEpochMs = :updatedAt WHERE downloadId = :downloadId")
    suspend fun updateStatus(
        downloadId: String,
        status: String,
        reason: String? = null,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("DELETE FROM downloads WHERE downloadId = :downloadId")
    suspend fun deleteById(downloadId: String)

    @Query("DELETE FROM downloads")
    suspend fun clearAll()
}

@Dao
interface InstalledAppDao {
    @Query("SELECT * FROM installed_apps WHERE isSystemApp = 0 ORDER BY appName COLLATE NOCASE ASC")
    fun observeUserApps(): Flow<List<InstalledAppEntity>>

    @Query("SELECT * FROM installed_apps WHERE availableUpdateVersion IS NOT NULL ORDER BY appName COLLATE NOCASE ASC")
    fun observeUpdatableApps(): Flow<List<InstalledAppEntity>>

    @Query("SELECT * FROM installed_apps WHERE isSystemApp = 0")
    suspend fun getUserAppsSnapshot(): List<InstalledAppEntity>

    @Query("SELECT * FROM installed_apps WHERE packageName = :packageName LIMIT 1")
    suspend fun getByPackageName(packageName: String): InstalledAppEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(apps: List<InstalledAppEntity>)

    @Query("UPDATE installed_apps SET availableUpdateVersion = :newVersion, availableUpdatePageUrl = :pageUrl WHERE packageName = :packageName")
    suspend fun markUpdateAvailable(packageName: String, newVersion: String?, pageUrl: String?)

    @Query("DELETE FROM installed_apps WHERE packageName = :packageName")
    suspend fun deletePackage(packageName: String)
}

@Dao
interface FavoriteAppDao {
    @Query("SELECT * FROM favorites ORDER BY addedAtEpochMs DESC")
    fun observeAll(): Flow<List<FavoriteAppEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE packageName = :packageName)")
    fun observeIsFavorite(packageName: String): Flow<Boolean>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: FavoriteAppEntity)

    @Query("DELETE FROM favorites WHERE packageName = :packageName")
    suspend fun remove(packageName: String)
}

@Dao
interface SearchHistoryDao {
    @Query("SELECT * FROM search_history ORDER BY searchedAtEpochMs DESC LIMIT 20")
    fun observeRecent(): Flow<List<SearchHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: SearchHistoryEntity)

    @Query("DELETE FROM search_history WHERE query = :query")
    suspend fun deleteQuery(query: String)

    @Query("DELETE FROM search_history")
    suspend fun clearAll()
}

@Dao
interface PageCacheDao {
    @Query("SELECT * FROM page_cache WHERE cacheKey = :key LIMIT 1")
    suspend fun getEntry(key: String): PageCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putEntry(entry: PageCacheEntity)

    @Query("SELECT COALESCE(SUM(LENGTH(payloadJson)), 0) FROM page_cache")
    suspend fun estimateSizeBytes(): Long

    @Query("DELETE FROM page_cache WHERE expiresAtEpochMs < :now")
    suspend fun pruneExpired(now: Long = System.currentTimeMillis())

    @Query("DELETE FROM page_cache")
    suspend fun clearAll()
}
