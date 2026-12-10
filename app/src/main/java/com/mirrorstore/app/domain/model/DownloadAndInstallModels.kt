package com.mirrorstore.app.domain.model

/**
 * Lifecycle state of an APK / APKM download managed by MirrorStore's WorkManager engine.
 */
enum class DownloadStatus {
    QUEUED,
    DOWNLOADING,
    PAUSED,
    NEEDS_VERIFICATION,
    VERIFYING,
    COMPLETED,
    INSTALLING,
    INSTALLED,
    FAILED,
    CANCELLED
}

data class DownloadTask(
    val downloadId: String,
    val packageName: String,
    val appName: String,
    val iconUrl: String,
    val versionName: String,
    val versionCode: Long,
    val packageType: PackageType,
    val variantArchitecture: String,
    val sourcePageUrl: String,
    val directDownloadUrl: String?,
    val localFilePath: String?,
    val downloadedBytes: Long,
    val totalBytes: Long,
    val expectedSha256: String?,
    val expectedMd5: String?,
    val status: DownloadStatus,
    val failureReason: String? = null,
    val updatedAtEpochMs: Long = System.currentTimeMillis()
) {
    val progressFraction: Float
        get() = if (totalBytes > 0L) {
            (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
}

/**
 * Locally installed application inspected from Android's PackageManager + signing certificate info.
 */
data class InstalledApp(
    val packageName: String,
    val appName: String,
    val versionName: String,
    val versionCode: Long,
    val signingCertSha256: String?,
    val installerPackageName: String?,
    val isSystemApp: Boolean,
    val lastUpdatedEpochMs: Long,
    val availableUpdateVersion: String? = null,
    val availableUpdatePageUrl: String? = null
) {
    val hasUpdate: Boolean
        get() = !availableUpdateVersion.isNullOrBlank() && availableUpdateVersion != versionName
}

/**
 * Result of pre-install verification (file size, SHA-256/MD5 hash, and signing certificate comparison).
 */
data class PreInstallVerification(
    val fileValid: Boolean,
    val hashMatched: Boolean,
    val signatureStatus: SignatureCheckStatus,
    val packageNameFromArchive: String?,
    val versionCodeFromArchive: Long?,
    val message: String? = null
)

enum class SignatureCheckStatus {
    FRESH_INSTALL,
    MATCHED_INSTALLED,
    MISMATCH_WARNING,
    SKIPPED_BY_USER,
    UNREADABLE_ARCHIVE
}

/**
 * Structured outcome of an installation attempt across Standard PackageInstaller, Shizuku, or Root.
 */
sealed interface InstallOutcome {
    data class Success(val packageName: String, val versionName: String) : InstallOutcome
    data class PendingUserConfirmation(val sessionId: Int, val packageName: String) : InstallOutcome
    data class PermissionRequired(val settingsIntentAction: String) : InstallOutcome
    data class SignatureConflictWarning(
        val packageName: String,
        val installedCertSha256: String,
        val archiveCertSha256: String
    ) : InstallOutcome
    data class Failure(
        val reasonCode: InstallErrorReason,
        val readableMessage: String
    ) : InstallOutcome
}

enum class InstallErrorReason {
    INCOMPATIBLE_DEVICE_OR_SDK,
    SIGNATURE_CONFLICT,
    INSUFFICIENT_STORAGE,
    PARSE_OR_CORRUPT_ARCHIVE,
    DOWNGRADE_NOT_ALLOWED,
    USER_ABORTED,
    SHIZUKU_UNAVAILABLE,
    ROOT_UNAVAILABLE,
    UNKNOWN_ERROR
}
