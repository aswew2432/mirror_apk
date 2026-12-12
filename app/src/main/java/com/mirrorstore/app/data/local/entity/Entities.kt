package com.mirrorstore.app.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "downloads")
data class DownloadEntity(
    @PrimaryKey val downloadId: String,
    val packageName: String,
    val appName: String,
    val iconUrl: String,
    val versionName: String,
    val versionCode: Long,
    val packageType: String,
    val variantArchitecture: String,
    val sourcePageUrl: String,
    val directDownloadUrl: String?,
    val localFilePath: String?,
    val downloadedBytes: Long,
    val totalBytes: Long,
    val expectedSha256: String?,
    val expectedMd5: String?,
    val status: String,
    val failureReason: String?,
    val updatedAtEpochMs: Long
)

@Entity(tableName = "installed_apps")
data class InstalledAppEntity(
    @PrimaryKey val packageName: String,
    val appName: String,
    val versionName: String,
    val versionCode: Long,
    val signingCertSha256: String?,
    val installerPackageName: String?,
    val isSystemApp: Boolean,
    val lastUpdatedEpochMs: Long,
    val availableUpdateVersion: String?,
    val availableUpdatePageUrl: String?
)

@Entity(tableName = "favorites")
data class FavoriteAppEntity(
    @PrimaryKey val packageName: String,
    val appId: String,
    val name: String,
    val developer: String,
    val iconUrl: String,
    val versionName: String,
    val sizeLabel: String,
    val rating: Float,
    val pageUrl: String,
    val addedAtEpochMs: Long
)

@Entity(tableName = "search_history")
data class SearchHistoryEntity(
    @PrimaryKey val query: String,
    val searchedAtEpochMs: Long
)

@Entity(tableName = "page_cache")
data class PageCacheEntity(
    @PrimaryKey val cacheKey: String,
    val payloadJson: String,
    val cachedAtEpochMs: Long,
    val expiresAtEpochMs: Long
)
