package com.mirrorstore.app.installer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import com.mirrorstore.app.domain.model.InstallErrorReason
import dagger.hilt.android.AndroidEntryPoint
import java.io.File
import javax.inject.Inject

/**
 * Receives asynchronous status callbacks from Android's `PackageInstaller.Session.commit(...)`.
 *
 * - If Android requires interactive user confirmation (`STATUS_PENDING_USER_ACTION`), launches
 *   the system confirmation activity with `FLAG_ACTIVITY_NEW_TASK`.
 * - If installation succeeds (`STATUS_SUCCESS`), optionally deletes the staged APK/APKM archive.
 * - Maps all `STATUS_FAILURE_*` codes into clear, user-readable error messages.
 */
@AndroidEntryPoint
class InstallResultReceiver : BroadcastReceiver() {

    @Inject
    lateinit var packageInstaller: MirrorPackageInstaller

    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(
            PackageInstaller.EXTRA_STATUS,
            PackageInstaller.STATUS_FAILURE
        )
        val sessionId = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)
        val pkgName = intent.getStringExtra(PackageInstaller.EXTRA_PACKAGE_NAME)
            ?: intent.getStringExtra(EXTRA_PACKAGE_NAME)
            ?: "package"
        val rawStatusMessage = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()
        val sourceFilePath = intent.getStringExtra(EXTRA_SOURCE_FILE_PATH)

        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            val confirmationIntent: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_INTENT)
            }
            confirmationIntent?.let { confirm ->
                confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(confirm)
            }
            return
        }

        if (status == PackageInstaller.STATUS_SUCCESS) {
            if (!sourceFilePath.isNullOrBlank()) {
                runCatching { File(sourceFilePath).delete() }
            }
            packageInstaller.emitSessionEvent(
                InstallSessionEvent(
                    sessionId = sessionId,
                    packageName = pkgName,
                    status = status,
                    readableMessage = "Installed $pkgName successfully."
                )
            )
            return
        }

        val (reason, friendlyMessage) = mapFailureStatus(status, rawStatusMessage)
        packageInstaller.emitSessionEvent(
            InstallSessionEvent(
                sessionId = sessionId,
                packageName = pkgName,
                status = status,
                readableMessage = friendlyMessage,
                errorReason = reason
            )
        )
    }

    companion object {
        const val EXTRA_PACKAGE_NAME = "com.mirrorstore.app.extra.PACKAGE_NAME"
        const val EXTRA_SOURCE_FILE_PATH = "com.mirrorstore.app.extra.SOURCE_FILE_PATH"

        fun mapFailureStatus(
            status: Int,
            rawMessage: String
        ): Pair<InstallErrorReason, String> = when (status) {
            PackageInstaller.STATUS_FAILURE_ABORTED ->
                InstallErrorReason.USER_ABORTED to "Installation was cancelled by user."
            PackageInstaller.STATUS_FAILURE_CONFLICT ->
                InstallErrorReason.SIGNATURE_CONFLICT to
                    "Signature conflict: an app with this package name is already installed with a different signing certificate."
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE ->
                InstallErrorReason.INCOMPATIBLE_DEVICE_OR_SDK to
                    "Incompatible APK: does not match this device's CPU architecture or Android version."
            PackageInstaller.STATUS_FAILURE_INVALID ->
                InstallErrorReason.PARSE_OR_CORRUPT_ARCHIVE to
                    "Invalid or corrupted APK/split archive (${rawMessage.ifBlank { "parse error" }})."
            PackageInstaller.STATUS_FAILURE_STORAGE ->
                InstallErrorReason.INSUFFICIENT_STORAGE to
                    "Not enough free device storage to complete installation."
            PackageInstaller.STATUS_FAILURE_BLOCKED ->
                InstallErrorReason.INCOMPATIBLE_DEVICE_OR_SDK to
                    "Installation blocked by device policy or Google Play Protect."
            else ->
                InstallErrorReason.UNKNOWN_ERROR to
                    "Installation failed: ${rawMessage.ifBlank { "status code $status" }}"
        }
    }
}
