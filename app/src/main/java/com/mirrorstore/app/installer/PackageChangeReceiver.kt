package com.mirrorstore.app.installer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.mirrorstore.app.data.repository.InstalledAppsRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Listens for OS-level `PACKAGE_ADDED`, `PACKAGE_REPLACED`, and `PACKAGE_REMOVED` broadcasts
 * so MirrorStore's Library and App Detail buttons ("Install" / "Update" / "Open") update immediately.
 */
@AndroidEntryPoint
class PackageChangeReceiver : BroadcastReceiver() {

    @Inject
    lateinit var installedAppsRepository: InstalledAppsRepository

    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope.launch {
            try {
                val pkg = intent.data?.schemeSpecificPart
                if (intent.action == Intent.ACTION_PACKAGE_REMOVED &&
                    !intent.getBooleanExtra(Intent.EXTRA_REPLACING, false) &&
                    !pkg.isNullOrBlank()
                ) {
                    installedAppsRepository.removePackageRecord(pkg)
                } else {
                    installedAppsRepository.syncInstalledApps()
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
