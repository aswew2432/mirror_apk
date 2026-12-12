package com.mirrorstore.app.download

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.mirrorstore.app.MainActivity
import com.mirrorstore.app.core.util.AndroidVersionCompat
import com.mirrorstore.app.core.util.DeviceSpecProvider
import com.mirrorstore.app.data.preferences.SettingsDataStore
import com.mirrorstore.app.data.repository.InstalledAppsRepository
import com.mirrorstore.app.domain.model.UpdateCheckInterval
import com.mirrorstore.app.domain.source.ApkSource
import com.mirrorstore.app.domain.usecase.VariantSelector
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Periodic WorkManager job that checks installed packages for newer APKMirror releases.
 * Supports:
 * - Notification alerts when updates are discovered (respecting Android 13+ `POST_NOTIFICATIONS`)
 * - Optional unattended auto-update when on unmetered Wi-Fi + device charging
 */
@HiltWorker
class UpdateCheckWorker @AssistedInject constructor(
    @Assisted private val appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val installedAppsRepository: InstalledAppsRepository,
    private val settingsDataStore: SettingsDataStore,
    private val apkSource: ApkSource,
    private val variantSelector: VariantSelector,
    private val deviceSpecProvider: DeviceSpecProvider,
    private val downloadManager: MirrorDownloadManager
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val prefs = settingsDataStore.preferencesFlow.first()
        val count = installedAppsRepository.checkForUpdates()

        if (count > 0 && prefs.notifyOnUpdates) {
            postUpdatesNotification(count)
        }

        if (count > 0 && prefs.autoUpdateWifiCharging) {
            val updatable = installedAppsRepository.observeUpdatableApps().first()
            val spec = deviceSpecProvider.currentSpec(prefs.preferredAbi)
            for (app in updatable.take(prefs.parallelDownloadsLimit)) {
                val pageUrl = app.availableUpdatePageUrl ?: continue
                val detail = apkSource.getAppDetail(pageUrl).getOrNull() ?: continue
                val variants = detail.versions.firstOrNull()?.variants
                    ?.ifEmpty { apkSource.getVersionVariants(pageUrl).getOrNull().orEmpty() }
                    .orEmpty()
                val chosen = variantSelector.selectBestVariant(variants, spec) ?: continue
                downloadManager.enqueueDownload(detail, chosen)
            }
        }

        return Result.success()
    }

    private fun postUpdatesNotification(count: Int) {
        if (AndroidVersionCompat.isAndroid13OrAbove) {
            val granted = ContextCompat.checkSelfPermission(
                appContext,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            nm.getNotificationChannel(CHANNEL_UPDATES) == null
        ) {
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_UPDATES,
                    "App Updates",
                    NotificationManager.IMPORTANCE_DEFAULT
                )
            )
        }

        val openIntent = Intent(appContext, MainActivity::class.java)
        val pending = PendingIntent.getActivity(
            appContext,
            101,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(appContext, CHANNEL_UPDATES)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("$count app update${if (count > 1) "s" else ""} available")
            .setContentText("Tap to review and install verified updates in MirrorStore.")
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()

        nm.notify(NOTIFICATION_ID_UPDATES, notification)
    }

    companion object {
        const val WORK_NAME = "mirrorstore_periodic_update_check"
        private const val CHANNEL_UPDATES = "mirrorstore_updates"
        private const val NOTIFICATION_ID_UPDATES = 9_100
    }
}

@Singleton
class UpdateScheduler @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun applySchedule(interval: UpdateCheckInterval, autoUpdateWifiCharging: Boolean) {
        val wm = WorkManager.getInstance(context)
        if (interval == UpdateCheckInterval.MANUAL || interval.hours <= 0L) {
            wm.cancelUniqueWork(UpdateCheckWorker.WORK_NAME)
            return
        }

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(
                if (autoUpdateWifiCharging) NetworkType.UNMETERED else NetworkType.CONNECTED
            )
            .setRequiresCharging(autoUpdateWifiCharging)
            .setRequiresBatteryNotLow(true)
            .build()

        val periodic = PeriodicWorkRequestBuilder<UpdateCheckWorker>(
            interval.hours,
            TimeUnit.HOURS
        )
            .setConstraints(constraints)
            .build()

        wm.enqueueUniquePeriodicWork(
            UpdateCheckWorker.WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            periodic
        )
    }
}
