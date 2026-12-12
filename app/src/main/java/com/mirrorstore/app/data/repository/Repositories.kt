package com.mirrorstore.app.data.repository

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import com.mirrorstore.app.core.util.AndroidVersionCompat
import com.mirrorstore.app.data.local.dao.FavoriteAppDao
import com.mirrorstore.app.data.local.dao.InstalledAppDao
import com.mirrorstore.app.data.local.dao.PageCacheDao
import com.mirrorstore.app.data.local.dao.SearchHistoryDao
import com.mirrorstore.app.data.local.entity.FavoriteAppEntity
import com.mirrorstore.app.data.local.entity.InstalledAppEntity
import com.mirrorstore.app.data.local.entity.SearchHistoryEntity
import com.mirrorstore.app.data.preferences.SettingsDataStore
import com.mirrorstore.app.domain.model.AppSummary
import com.mirrorstore.app.domain.model.InstalledApp
import com.mirrorstore.app.domain.source.ApkSource
import com.mirrorstore.app.installer.ApkVerifier
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import okhttp3.Cache
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class InstalledAppsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val installedAppDao: InstalledAppDao,
    private val apkVerifier: ApkVerifier,
    private val apkSource: ApkSource,
    private val settingsDataStore: SettingsDataStore
) {

    fun observeInstalledApps(): Flow<List<InstalledApp>> =
        installedAppDao.observeUserApps().map { rows -> rows.map { it.toDomain() } }

    fun observeUpdatableApps(): Flow<List<InstalledApp>> =
        installedAppDao.observeUpdatableApps().map { rows -> rows.map { it.toDomain() } }

    suspend fun getInstalledApp(packageName: String): InstalledApp? =
        installedAppDao.getByPackageName(packageName)?.toDomain()

    suspend fun removePackageRecord(packageName: String) {
        installedAppDao.deletePackage(packageName)
    }

    suspend fun syncInstalledApps() = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val packages: List<PackageInfo> = if (AndroidVersionCompat.isAndroid13OrAbove) {
            pm.getInstalledPackages(
                PackageManager.PackageInfoFlags.of(
                    PackageManager.GET_SIGNING_CERTIFICATES.toLong()
                )
            )
        } else if (AndroidVersionCompat.hasSigningInfo) {
            @Suppress("DEPRECATION")
            pm.getInstalledPackages(PackageManager.GET_SIGNING_CERTIFICATES)
        } else {
            @Suppress("DEPRECATION")
            pm.getInstalledPackages(PackageManager.GET_SIGNATURES)
        }

        val existingMap = installedAppDao.getUserAppsSnapshot().associateBy { it.packageName }

        val entities = packages.mapNotNull { pkg ->
            val appInfo = pkg.applicationInfo ?: return@mapNotNull null
            val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0

            val label = runCatching { pm.getApplicationLabel(appInfo).toString() }
                .getOrDefault(pkg.packageName)

            val installerPkg = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                runCatching { pm.getInstallSourceInfo(pkg.packageName).installingPackageName }.getOrNull()
            } else {
                @Suppress("DEPRECATION")
                runCatching { pm.getInstallerPackageName(pkg.packageName) }.getOrNull()
            }

            val prev = existingMap[pkg.packageName]
            val currentVerName = pkg.versionName ?: "1.0"
            val preservedUpdate = prev?.availableUpdateVersion?.takeIf { it != currentVerName }

            InstalledAppEntity(
                packageName = pkg.packageName,
                appName = label,
                versionName = currentVerName,
                versionCode = apkVerifier.extractVersionCodeCompat(pkg),
                signingCertSha256 = apkVerifier.extractSigningCertSha256(pkg),
                installerPackageName = installerPkg,
                isSystemApp = isSystem,
                lastUpdatedEpochMs = pkg.lastUpdateTime,
                availableUpdateVersion = preservedUpdate,
                availableUpdatePageUrl = if (preservedUpdate != null) prev.availableUpdatePageUrl else null
            )
        }

        installedAppDao.upsertAll(entities)
    }

    /**
     * Checks installed user apps against the active [ApkSource] politely (capped batch size
     * with host rate-limiting) and marks available updates in Room.
     */
    suspend fun checkForUpdates(maxAppsToCheck: Int = 25): Int = withContext(Dispatchers.IO) {
        syncInstalledApps()
        val prefs = settingsDataStore.preferencesFlow.first()
        val userApps = installedAppDao.getUserAppsSnapshot().take(maxAppsToCheck)
        var updatesFound = 0

        for (app in userApps) {
            val latest = apkSource.checkLatestVersion(
                packageName = app.packageName,
                appName = app.appName,
                includeBetaAlpha = prefs.allowBetaAlphaVersions
            ).getOrNull() ?: continue

            val isNewer = isRemoteVersionNewer(
                installedVersionName = app.versionName,
                installedVersionCode = app.versionCode,
                remoteVersionName = latest.versionName,
                remoteVersionCode = latest.versionCode
            )

            if (isNewer) {
                updatesFound++
                installedAppDao.markUpdateAvailable(
                    packageName = app.packageName,
                    newVersion = latest.versionName,
                    pageUrl = latest.versionPageUrl
                )
            } else {
                installedAppDao.markUpdateAvailable(app.packageName, null, null)
            }
        }
        updatesFound
    }

    internal fun isRemoteVersionNewer(
        installedVersionName: String,
        installedVersionCode: Long,
        remoteVersionName: String,
        remoteVersionCode: Long
    ): Boolean {
        if (remoteVersionCode > 100L && installedVersionCode > 100L && remoteVersionCode != installedVersionCode) {
            return remoteVersionCode > installedVersionCode
        }
        if (installedVersionName == remoteVersionName) return false

        val leftParts = installedVersionName.split('.', '-').mapNotNull { it.toIntOrNull() }
        val rightParts = remoteVersionName.split('.', '-').mapNotNull { it.toIntOrNull() }
        val maxLen = maxOf(leftParts.size, rightParts.size)
        for (i in 0 until maxLen) {
            val l = leftParts.getOrElse(i) { 0 }
            val r = rightParts.getOrElse(i) { 0 }
            if (r != l) return r > l
        }
        return false
    }

    private fun InstalledAppEntity.toDomain(): InstalledApp = InstalledApp(
        packageName = packageName,
        appName = appName,
        versionName = versionName,
        versionCode = versionCode,
        signingCertSha256 = signingCertSha256,
        installerPackageName = installerPackageName,
        isSystemApp = isSystemApp,
        lastUpdatedEpochMs = lastUpdatedEpochMs,
        availableUpdateVersion = availableUpdateVersion,
        availableUpdatePageUrl = availableUpdatePageUrl
    )
}

@Singleton
class StoreUserDataRepository @Inject constructor(
    private val favoriteAppDao: FavoriteAppDao,
    private val searchHistoryDao: SearchHistoryDao,
    private val pageCacheDao: PageCacheDao,
    private val okHttpCache: Cache?
) {
    fun observeFavorites(): Flow<List<AppSummary>> =
        favoriteAppDao.observeAll().map { rows ->
            rows.map {
                AppSummary(
                    id = it.appId,
                    packageName = it.packageName,
                    name = it.name,
                    developer = it.developer,
                    iconUrl = it.iconUrl,
                    versionName = it.versionName,
                    sizeLabel = it.sizeLabel,
                    rating = it.rating,
                    pageUrl = it.pageUrl
                )
            }
        }

    fun observeIsFavorite(packageName: String): Flow<Boolean> =
        favoriteAppDao.observeIsFavorite(packageName)

    suspend fun toggleFavorite(summary: AppSummary, currentlyFavorite: Boolean) {
        if (currentlyFavorite) {
            favoriteAppDao.remove(summary.packageName)
        } else {
            favoriteAppDao.upsert(
                FavoriteAppEntity(
                    packageName = summary.packageName,
                    appId = summary.id,
                    name = summary.name,
                    developer = summary.developer,
                    iconUrl = summary.iconUrl,
                    versionName = summary.versionName,
                    sizeLabel = summary.sizeLabel,
                    rating = summary.rating,
                    pageUrl = summary.pageUrl,
                    addedAtEpochMs = System.currentTimeMillis()
                )
            )
        }
    }

    fun observeSearchHistory(): Flow<List<String>> =
        searchHistoryDao.observeRecent().map { rows -> rows.map { it.query } }

    suspend fun recordSearch(query: String) {
        val clean = query.trim()
        if (clean.length >= 2) {
            searchHistoryDao.upsert(
                SearchHistoryEntity(query = clean, searchedAtEpochMs = System.currentTimeMillis())
            )
        }
    }

    suspend fun deleteSearchQuery(query: String) {
        searchHistoryDao.deleteQuery(query)
    }

    suspend fun clearSearchHistory() {
        searchHistoryDao.clearAll()
    }

    suspend fun estimateTotalCacheBytes(): Long = withContext(Dispatchers.IO) {
        val dbBytes = pageCacheDao.estimateSizeBytes()
        val httpBytes = runCatching { okHttpCache?.size() ?: 0L }.getOrDefault(0L)
        dbBytes + httpBytes
    }

    suspend fun clearAllCaches() = withContext(Dispatchers.IO) {
        pageCacheDao.clearAll()
        runCatching { okHttpCache?.evictAll() }
    }
}
