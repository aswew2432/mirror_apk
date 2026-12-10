package com.mirrorstore.app.download

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.mirrorstore.app.data.local.dao.DownloadDao
import com.mirrorstore.app.data.local.entity.DownloadEntity
import com.mirrorstore.app.data.preferences.SettingsDataStore
import com.mirrorstore.app.domain.model.ApkVariant
import com.mirrorstore.app.domain.model.AppDetail
import com.mirrorstore.app.domain.model.DownloadStatus
import com.mirrorstore.app.domain.model.DownloadTask
import com.mirrorstore.app.domain.model.PackageType
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Coordinates queuing, pausing, resuming, retrying, and cleaning up APK / APKM downloads
 * backed by Room + WorkManager.
 */
@Singleton
class MirrorDownloadManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val downloadDao: DownloadDao,
    private val settingsDataStore: SettingsDataStore
) {
    private val workManager: WorkManager
        get() = WorkManager.getInstance(context)

    fun observeAllDownloads(): Flow<List<DownloadTask>> {
        return downloadDao.observeAll().map { list -> list.map { it.toDomain() } }
    }

    fun observeLatestForPackage(packageName: String): Flow<DownloadTask?> {
        return downloadDao.observeLatestForPackage(packageName).map { it?.toDomain() }
    }

    suspend fun enqueueDownload(
        app: AppDetail,
        variant: ApkVariant,
        preResolvedDirectUrl: String? = null
    ): String {
        val downloadId = "${app.packageName}:${variant.versionName}:${variant.variantId}"
        val entity = DownloadEntity(
            downloadId = downloadId,
            packageName = app.packageName,
            appName = app.name,
            iconUrl = app.iconUrl,
            versionName = variant.versionName,
            versionCode = variant.versionCode,
            packageType = variant.packageType.name,
            variantArchitecture = variant.architecture,
            sourcePageUrl = variant.variantPageUrl,
            directDownloadUrl = preResolvedDirectUrl,
            localFilePath = null,
            downloadedBytes = 0L,
            totalBytes = variant.sizeBytes,
            expectedSha256 = variant.sha256,
            expectedMd5 = variant.md5,
            status = DownloadStatus.QUEUED.name,
            failureReason = null,
            updatedAtEpochMs = System.currentTimeMillis()
        )
        downloadDao.upsert(entity)
        scheduleWorker(downloadId)
        return downloadId
    }

    /**
     * Called automatically when the interactive in-app `WebView`'s `DownloadListener`
     * intercepts an APK / APKM binary link (`download.php?id=...` or `*.apk` / `*.apkm`).
     * Immediately hands the direct URL + authenticated WebKit cookies to [ApkDownloadWorker]
     * so downloading & `PackageInstaller` session installation proceed automatically.
     */
    suspend fun resumeWithDirectUrl(downloadId: String, resolvedDirectUrl: String) {
        val current = downloadDao.getById(downloadId) ?: return
        downloadDao.upsert(
            current.copy(
                directDownloadUrl = resolvedDirectUrl,
                status = DownloadStatus.QUEUED.name,
                failureReason = null,
                updatedAtEpochMs = System.currentTimeMillis()
            )
        )
        scheduleWorker(downloadId)
    }

    suspend fun pauseDownload(downloadId: String) {
        val current = downloadDao.getById(downloadId) ?: return
        downloadDao.updateProgress(
            downloadId = downloadId,
            status = DownloadStatus.PAUSED.name,
            downloadedBytes = current.downloadedBytes,
            totalBytes = current.totalBytes
        )
        workManager.cancelUniqueWork(uniqueWorkName(downloadId))
    }

    suspend fun resumeDownload(downloadId: String) {
        val current = downloadDao.getById(downloadId) ?: return
        downloadDao.updateStatus(downloadId, DownloadStatus.QUEUED.name, reason = null)
        scheduleWorker(current.downloadId)
    }

    suspend fun cancelDownload(downloadId: String) {
        val current = downloadDao.getById(downloadId)
        workManager.cancelUniqueWork(uniqueWorkName(downloadId))
        current?.localFilePath?.let { path -> runCatching { File(path).delete() } }
        downloadDao.updateStatus(downloadId, DownloadStatus.CANCELLED.name, reason = null)
    }

    suspend fun deleteDownloadRecord(downloadId: String) {
        val current = downloadDao.getById(downloadId)
        workManager.cancelUniqueWork(uniqueWorkName(downloadId))
        current?.localFilePath?.let { path -> runCatching { File(path).delete() } }
        downloadDao.deleteById(downloadId)
    }

    private suspend fun scheduleWorker(downloadId: String) {
        val prefs = settingsDataStore.preferencesFlow.first()
        val networkConstraint = if (prefs.wifiOnlyDownloads) {
            NetworkType.UNMETERED
        } else {
            NetworkType.CONNECTED
        }

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(networkConstraint)
            .build()

        val request = OneTimeWorkRequestBuilder<ApkDownloadWorker>()
            .setConstraints(constraints)
            .setInputData(workDataOf(ApkDownloadWorker.KEY_DOWNLOAD_ID to downloadId))
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
            .addTag(TAG_APK_DOWNLOAD)
            .build()

        workManager.enqueueUniqueWork(
            uniqueWorkName(downloadId),
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    private fun uniqueWorkName(downloadId: String): String = "apk_dl_$downloadId"

    private fun DownloadEntity.toDomain(): DownloadTask = DownloadTask(
        downloadId = downloadId,
        packageName = packageName,
        appName = appName,
        iconUrl = iconUrl,
        versionName = versionName,
        versionCode = versionCode,
        packageType = runCatching { PackageType.valueOf(packageType) }.getOrDefault(PackageType.APK),
        variantArchitecture = variantArchitecture,
        sourcePageUrl = sourcePageUrl,
        directDownloadUrl = directDownloadUrl,
        localFilePath = localFilePath,
        downloadedBytes = downloadedBytes,
        totalBytes = totalBytes,
        expectedSha256 = expectedSha256,
        expectedMd5 = expectedMd5,
        status = runCatching { DownloadStatus.valueOf(status) }.getOrDefault(DownloadStatus.QUEUED),
        failureReason = failureReason,
        updatedAtEpochMs = updatedAtEpochMs
    )

    companion object {
        const val TAG_APK_DOWNLOAD = "mirrorstore_apk_download"
    }
}
