package com.mirrorstore.app.download

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Environment
import android.os.StatFs
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.mirrorstore.app.MainActivity
import com.mirrorstore.app.R
import com.mirrorstore.app.core.network.InteractiveVerificationRequiredException
import com.mirrorstore.app.core.util.AndroidVersionCompat
import com.mirrorstore.app.data.local.dao.DownloadDao
import com.mirrorstore.app.data.preferences.SettingsDataStore
import com.mirrorstore.app.data.source.apkmirror.ApkMirrorSource
import com.mirrorstore.app.domain.model.ApkVariant
import com.mirrorstore.app.domain.model.DownloadDirectoryOption
import com.mirrorstore.app.domain.model.DownloadStatus
import com.mirrorstore.app.domain.model.InstallOutcome
import com.mirrorstore.app.domain.model.PackageType
import com.mirrorstore.app.domain.source.ApkSource
import com.mirrorstore.app.installer.MirrorPackageInstaller
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile

/**
 * WorkManager foreground worker responsible for downloading APKs & APKM/XAPK bundles:
 * - **Storage pre-flight**: Checks `StatFs.availableBytes` before downloading (reserves 2x archive size
 *   for split-bundle extraction + installation headroom).
 * - **HTTP Range Resume**: Supports `Range: bytes=<offset>-` resume when paused or interrupted.
 * - **Android 14+ (API 34+)**: Declares `ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC` in `ForegroundInfo`.
 * - **Android 13+ (API 33+)**: Checks `POST_NOTIFICATIONS` permission cleanly before posting standalone notifications.
 * - **Exponential backoff**: Returns `Result.retry()` on transient network timeouts/5xx errors.
 */
@HiltWorker
class ApkDownloadWorker @AssistedInject constructor(
    @Assisted private val appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val okHttpClient: OkHttpClient,
    private val apkSource: ApkSource,
    private val downloadDao: DownloadDao,
    private val settingsDataStore: SettingsDataStore,
    private val packageInstaller: MirrorPackageInstaller
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val downloadId = inputData.getString(KEY_DOWNLOAD_ID) ?: return@withContext Result.failure()
        val record = downloadDao.getById(downloadId) ?: return@withContext Result.failure()
        val prefs = settingsDataStore.preferencesFlow.first()

        ensureNotificationChannel()
        runCatching {
            setForeground(buildForegroundInfo(downloadId, record.appName, 0, indeterminate = true))
        }

        try {
            val packageType = runCatching { PackageType.valueOf(record.packageType) }
                .getOrDefault(PackageType.APK)

            // 1. Resolve direct download link via ApkSource if not already resolved
            var directUrl = record.directDownloadUrl
            var expectedSize = record.totalBytes
            var expectedSha256 = record.expectedSha256
            var expectedMd5 = record.expectedMd5

            if (directUrl.isNullOrBlank()) {
                val variant = ApkVariant(
                    variantId = downloadId,
                    versionName = record.versionName,
                    versionCode = record.versionCode,
                    packageType = packageType,
                    architecture = record.variantArchitecture,
                    minAndroidLabel = "Android 8.0+",
                    minSdkInt = 26,
                    dpiLabel = "nodpi",
                    sizeLabel = "",
                    sizeBytes = record.totalBytes,
                    sha256 = record.expectedSha256,
                    md5 = record.expectedMd5,
                    variantPageUrl = record.sourcePageUrl
                )
                val resolved = apkSource.resolveDownload(variant).getOrThrow()
                directUrl = resolved.directUrl
                expectedSize = resolved.expectedSizeBytes
                expectedSha256 = resolved.expectedSha256
                expectedMd5 = resolved.expectedMd5
            }

            // 2. Determine target file path & verify free disk space before writing
            val targetDir = resolveDownloadDirectory(prefs.downloadDirectory)
            targetDir.mkdirs()

            val ext = when (packageType) {
                PackageType.APK -> "apk"
                PackageType.APKM -> "apkm"
                PackageType.XAPK -> "xapk"
                PackageType.SPLIT_BUNDLE -> "zip"
            }
            val destFile = record.localFilePath?.let { File(it) }
                ?: File(targetDir, "${record.packageName}_${record.versionName}.$ext")

            val requiredBytes = (expectedSize.coerceAtLeast(25L * 1024 * 1024)) * 2L
            if (!hasEnoughStorage(targetDir, requiredBytes)) {
                downloadDao.updateStatus(
                    downloadId = downloadId,
                    status = DownloadStatus.FAILED.name,
                    reason = "Insufficient device storage space for package download & installation."
                )
                return@withContext Result.failure()
            }

            // 3. Perform streaming download with HTTP Range resume support
            val existingLength = if (destFile.exists()) destFile.length() else 0L
            val requestBuilder = Request.Builder()
                .url(directUrl)
                .header("User-Agent", ApkMirrorSource.USER_AGENT)
            // Without a trusted checksum, an older partial file could belong to a different
            // version of the resource. Restart rather than silently combining two files.
            val canResume = existingLength > 0L && (!expectedSha256.isNullOrBlank() || !expectedMd5.isNullOrBlank())
            if (canResume) {
                requestBuilder.header("Range", "bytes=$existingLength-")
            }

            downloadDao.upsert(
                record.copy(
                    directDownloadUrl = directUrl,
                    localFilePath = destFile.absolutePath,
                    totalBytes = expectedSize,
                    expectedSha256 = expectedSha256,
                    expectedMd5 = expectedMd5,
                    status = DownloadStatus.DOWNLOADING.name
                )
            )

            okHttpClient.newCall(requestBuilder.build()).execute().use { response ->
                if (response.code == 403 || response.code == 503) {
                    throw InteractiveVerificationRequiredException(
                        verificationUrl = record.sourcePageUrl.ifBlank { directUrl },
                        message = "Page verification needed — tap Verify & Auto-Download."
                    )
                }
                if (!response.isSuccessful && response.code != 206) {
                    if (response.code in 500..599 || response.code == 429) {
                        return@withContext Result.retry()
                    }
                    throw IOException("Download server returned HTTP ${response.code}")
                }

                val isPartial = response.code == 206
                if (isPartial && (!canResume || !isMatchingContentRange(response.header("Content-Range"), existingLength))) {
                    throw IOException("Download server returned an unexpected partial response.")
                }
                val contentType = response.header("Content-Type").orEmpty().substringBefore(';').trim()
                if (contentType.equals("text/html", ignoreCase = true)) {
                    throw IOException("Download server returned a web page instead of a package. Open the source page and try again.")
                }
                val contentLength = response.body?.contentLength() ?: -1L
                val totalLength = when {
                    isPartial && contentLength > 0 -> existingLength + contentLength
                    contentLength > 0 -> contentLength
                    else -> expectedSize
                }

                val bodyStream = response.body?.byteStream()
                    ?: throw IOException("Empty download stream")

                RandomAccessFile(destFile, "rw").use { raf ->
                    var downloaded = if (isPartial) {
                        raf.seek(existingLength)
                        existingLength
                    } else {
                        raf.setLength(0L)
                        0L
                    }

                    val buffer = ByteArray(32 * 1024)
                    var lastReportTime = 0L
                    var read = bodyStream.read(buffer)

                    while (read != -1) {
                        if (isStopped) {
                            val currentRow = downloadDao.getById(downloadId)
                            if (currentRow?.status != DownloadStatus.CANCELLED.name) {
                                downloadDao.updateProgress(
                                    downloadId = downloadId,
                                    status = DownloadStatus.PAUSED.name,
                                    downloadedBytes = downloaded,
                                    totalBytes = totalLength
                                )
                            }
                            return@withContext Result.success()
                        }

                        raf.write(buffer, 0, read)
                        downloaded += read

                        val now = System.currentTimeMillis()
                        if (now - lastReportTime >= 400L) {
                            lastReportTime = now
                            downloadDao.updateProgress(
                                downloadId = downloadId,
                                status = DownloadStatus.DOWNLOADING.name,
                                downloadedBytes = downloaded,
                                totalBytes = totalLength
                            )
                            val pct = if (totalLength > 0) {
                                ((downloaded * 100L) / totalLength).toInt().coerceIn(0, 100)
                            } else {
                                0
                            }
                            runCatching {
                                setForeground(
                                    buildForegroundInfo(
                                        downloadId = downloadId,
                                        appName = record.appName,
                                        progressPercent = pct,
                                        indeterminate = totalLength <= 0L
                                    )
                                )
                            }
                        }
                        read = bodyStream.read(buffer)
                    }

                    downloadDao.updateProgress(
                        downloadId = downloadId,
                        status = DownloadStatus.VERIFYING.name,
                        downloadedBytes = downloaded,
                        totalBytes = totalLength.coerceAtLeast(downloaded)
                    )
                }
            }

            // 4. Trigger verification & PackageInstaller session
            downloadDao.updateStatus(downloadId, DownloadStatus.INSTALLING.name)
            val outcome = packageInstaller.installPackage(
                archiveFile = destFile,
                packageName = record.packageName,
                versionName = record.versionName,
                packageType = packageType,
                expectedSizeBytes = expectedSize,
                expectedSha256 = expectedSha256,
                expectedMd5 = expectedMd5
            )

            when (outcome) {
                is InstallOutcome.Success -> {
                    downloadDao.updateStatus(downloadId, DownloadStatus.INSTALLED.name)
                }
                is InstallOutcome.PendingUserConfirmation -> {
                    downloadDao.updateStatus(downloadId, DownloadStatus.COMPLETED.name)
                }
                is InstallOutcome.PermissionRequired -> {
                    downloadDao.updateStatus(
                        downloadId = downloadId,
                        status = DownloadStatus.COMPLETED.name,
                        reason = "Tap Install and grant 'Install unknown apps' permission."
                    )
                }
                is InstallOutcome.SignatureConflictWarning -> {
                    downloadDao.updateStatus(
                        downloadId = downloadId,
                        status = DownloadStatus.FAILED.name,
                        reason = "Signature mismatch warning: ${outcome.archiveCertSha256}"
                    )
                }
                is InstallOutcome.Failure -> {
                    downloadDao.updateStatus(
                        downloadId = downloadId,
                        status = DownloadStatus.FAILED.name,
                        reason = outcome.readableMessage
                    )
                }
            }

            Result.success()
        } catch (verifyEx: InteractiveVerificationRequiredException) {
            downloadDao.updateStatus(
                downloadId = downloadId,
                status = DownloadStatus.NEEDS_VERIFICATION.name,
                reason = verifyEx.verificationUrl
            )
            Result.failure()
        } catch (ioe: IOException) {
            if (runAttemptCount < MAX_RETRIES) {
                Result.retry()
            } else {
                downloadDao.updateStatus(
                    downloadId = downloadId,
                    status = DownloadStatus.FAILED.name,
                    reason = ioe.localizedMessage ?: "Network error while downloading package."
                )
                Result.failure()
            }
        } catch (t: Throwable) {
            downloadDao.updateStatus(
                downloadId = downloadId,
                status = DownloadStatus.FAILED.name,
                reason = t.localizedMessage ?: "Download failed."
            )
            Result.failure()
        }
    }

    private fun resolveDownloadDirectory(option: DownloadDirectoryOption): File {
        return when (option) {
            DownloadDirectoryOption.APP_PRIVATE -> File(appContext.filesDir, "apks")
            DownloadDirectoryOption.SCOPED_EXTERNAL -> {
                val ext = appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                ext ?: File(appContext.filesDir, "apks")
            }
        }
    }

    private fun hasEnoughStorage(directory: File, requiredBytes: Long): Boolean {
        return runCatching {
            val probe = if (directory.exists()) directory else appContext.filesDir
            val statFs = StatFs(probe.absolutePath)
            statFs.availableBytes >= requiredBytes
        }.getOrDefault(true)
    }

    private fun buildForegroundInfo(
        downloadId: String,
        appName: String,
        progressPercent: Int,
        indeterminate: Boolean
    ): ForegroundInfo {
        val openAppIntent = Intent(appContext, MainActivity::class.java)
        val openPending = PendingIntent.getActivity(
            appContext,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val pauseIntent = Intent(appContext, DownloadActionReceiver::class.java).apply {
            action = DownloadActionReceiver.ACTION_PAUSE
            setPackage(appContext.packageName)
            putExtra(KEY_DOWNLOAD_ID, downloadId)
        }
        val pausePending = PendingIntent.getBroadcast(
            appContext,
            downloadId.hashCode(),
            pauseIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val cancelIntent = Intent(appContext, DownloadActionReceiver::class.java).apply {
            action = DownloadActionReceiver.ACTION_CANCEL
            setPackage(appContext.packageName)
            putExtra(KEY_DOWNLOAD_ID, downloadId)
        }
        val cancelPending = PendingIntent.getBroadcast(
            appContext,
            downloadId.hashCode() + 1,
            cancelIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(appContext, CHANNEL_DOWNLOADS)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(appName)
            .setContentText(if (indeterminate) "Preparing download…" else "Downloading • $progressPercent%")
            .setProgress(100, progressPercent, indeterminate)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openPending)
            .addAction(0, appContext.getString(R.string.action_pause), pausePending)
            .addAction(0, appContext.getString(R.string.action_cancel), cancelPending)
            .build()

        val notificationId = NOTIFICATION_BASE_ID + kotlin.math.abs(downloadId.hashCode() % 5_000)

        // Android 14+ (API 34+): Foreground service type is mandatory
        return if (AndroidVersionCompat.isAndroid14OrAbove) {
            ForegroundInfo(
                notificationId,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            ForegroundInfo(notificationId, notification)
        }
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL_DOWNLOADS) == null) {
                val channel = NotificationChannel(
                    CHANNEL_DOWNLOADS,
                    "Package Downloads",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Active APK and APKM split-bundle downloads"
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    fun hasNotificationPermission(): Boolean {
        return if (AndroidVersionCompat.isAndroid13OrAbove) {
            ContextCompat.checkSelfPermission(
                appContext,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    companion object {
        const val KEY_DOWNLOAD_ID = "download_id"
        const val CHANNEL_DOWNLOADS = "mirrorstore_downloads"
        private const val NOTIFICATION_BASE_ID = 4_000
        private const val MAX_RETRIES = 3
    }
}
