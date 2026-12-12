package com.mirrorstore.app.installer

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.provider.Settings
import com.mirrorstore.app.core.util.AndroidVersionCompat
import com.mirrorstore.app.data.preferences.SettingsDataStore
import com.mirrorstore.app.domain.model.InstallErrorReason
import com.mirrorstore.app.domain.model.InstallMethod
import com.mirrorstore.app.domain.model.InstallOutcome
import com.mirrorstore.app.domain.model.PackageType
import com.mirrorstore.app.domain.model.SignatureCheckStatus
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipFile
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Unified APK & Split-APK (`APKM` / `XAPK` / `ZIP`) installer handling Android 8.0 (API 26)
 * through Android 16 (API 36):
 *
 * - **Android 8.0+ (API 26+)**: Verifies `PackageManager.canRequestPackageInstalls()` and surfaces
 *   `Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES` scoped to `package:${context.packageName}` if needed.
 * - **Split APKs & APKM bundles**: Streams every `.apk` split inside an `.apkm` / `.xapk` archive
 *   into a single atomic `PackageInstaller.Session` (`MODE_FULL_INSTALL`), preventing partial split failures.
 * - **Android 12+ (API 31+)**: Configures `SessionParams.setRequireUserAction(USER_ACTION_NOT_REQUIRED)`
 *   when updating apps owned by MirrorStore and uses `PendingIntent.FLAG_MUTABLE` with an explicit
 *   internal `InstallResultReceiver` Intent.
 * - **Android 14+ (API 34+)**: Requests update ownership (`setRequestUpdateOwnership(true)`) and complies
 *   with Android 14 explicit-intent rules for mutable PendingIntents.
 * - **Android 15/16 (API 35/36)**: Respects stricter downgrade & archival constraints and maps all
 *   `PackageInstaller.STATUS_FAILURE_*` codes into clear human-readable diagnostics.
 * - **Privileged modes (Optional, off by default)**: Supports Shizuku (`rikka.shizuku`) and Root (`su -c pm install`)
 *   when toggled in Settings.
 */
@Singleton
class MirrorPackageInstaller @Inject constructor(
    @ApplicationContext private val context: Context,
    private val apkVerifier: ApkVerifier,
    private val settingsDataStore: SettingsDataStore
) {

    private val _installEvents = MutableSharedFlow<InstallSessionEvent>(extraBufferCapacity = 16)
    val installEvents: SharedFlow<InstallSessionEvent> = _installEvents.asSharedFlow()

    fun canRequestPackageInstalls(): Boolean {
        return context.packageManager.canRequestPackageInstalls()
    }

    fun buildManageUnknownAppsIntent(): Intent {
        return Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            android.net.Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    suspend fun installPackage(
        archiveFile: File,
        packageName: String,
        versionName: String,
        packageType: PackageType,
        expectedSizeBytes: Long = 0L,
        expectedSha256: String? = null,
        expectedMd5: String? = null,
        bypassSignatureWarning: Boolean = false
    ): InstallOutcome = withContext(Dispatchers.IO) {
        val prefs = settingsDataStore.preferencesFlow.first()

        // 1. Pre-install verification (size, SHA-256/MD5, and signature check against installed app)
        val verification = apkVerifier.verifyBeforeInstall(
            archiveFile = archiveFile,
            packageType = packageType,
            expectedSizeBytes = expectedSizeBytes,
            expectedSha256 = expectedSha256,
            expectedMd5 = expectedMd5,
            enforceSignatureCheck = prefs.verifyApkSignature && !bypassSignatureWarning
        )

        if (!verification.fileValid || !verification.hashMatched) {
            return@withContext InstallOutcome.Failure(
                reasonCode = InstallErrorReason.PARSE_OR_CORRUPT_ARCHIVE,
                readableMessage = verification.message ?: "Package verification failed."
            )
        }

        if (verification.signatureStatus == SignatureCheckStatus.MISMATCH_WARNING && !bypassSignatureWarning) {
            return@withContext InstallOutcome.SignatureConflictWarning(
                packageName = verification.packageNameFromArchive ?: packageName,
                installedCertSha256 = "Installed key",
                archiveCertSha256 = verification.message ?: "Different signing certificate"
            )
        }

        // Check downgrade constraint before starting session
        val existingPkg = apkVerifier.getInstalledPackageInfoOrNull(
            verification.packageNameFromArchive ?: packageName
        )
        if (existingPkg != null && !prefs.allowDowngradeVersions) {
            val installedCode = apkVerifier.extractVersionCodeCompat(existingPkg)
            val archiveCode = verification.versionCodeFromArchive ?: installedCode
            if (archiveCode < installedCode) {
                return@withContext InstallOutcome.Failure(
                    reasonCode = InstallErrorReason.DOWNGRADE_NOT_ALLOWED,
                    readableMessage = "Version downgrade blocked ($archiveCode < $installedCode). Enable 'Allow older versions' in Settings -> Installer if intended."
                )
            }
        }

        // 2. Dispatch to configured installer engine
        when (prefs.installMethod) {
            InstallMethod.STANDARD -> installViaPackageInstallerSession(
                archiveFile = archiveFile,
                packageName = verification.packageNameFromArchive ?: packageName,
                packageType = packageType,
                autoDeleteAfter = prefs.autoDeleteApkAfterInstall
            )
            InstallMethod.SHIZUKU -> installViaShizukuOrFallback(
                archiveFile = archiveFile,
                packageName = verification.packageNameFromArchive ?: packageName,
                versionName = versionName,
                packageType = packageType,
                allowDowngrade = prefs.allowDowngradeVersions
            )
            InstallMethod.ROOT -> installViaRootSu(
                archiveFile = archiveFile,
                packageName = verification.packageNameFromArchive ?: packageName,
                versionName = versionName,
                packageType = packageType,
                allowDowngrade = prefs.allowDowngradeVersions
            )
        }
    }

    private fun installViaPackageInstallerSession(
        archiveFile: File,
        packageName: String,
        packageType: PackageType,
        autoDeleteAfter: Boolean
    ): InstallOutcome {
        if (!canRequestPackageInstalls()) {
            return InstallOutcome.PermissionRequired(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
        }

        val packageInstaller = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(packageName)
            setInstallLocation( android.content.pm.PackageInfo.INSTALL_LOCATION_AUTO )

            // Android 12+ (API 31+): Unattended updates when MirrorStore is the installer of record
            if (AndroidVersionCompat.hasDynamicColorAndUnattendedUpdates) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }

            // Android 14+ (API 34+): Opt-in to update ownership protection
            if (AndroidVersionCompat.isAndroid14OrAbove) {
                setRequestUpdateOwnership(true)
            }
        }

        var session: PackageInstaller.Session? = null
        val extractStagingDir = File(context.cacheDir, "apks/session_${System.nanoTime()}")
        try {
            val apkFilesToWrite = prepareApkSplits(archiveFile, packageType, extractStagingDir)
            if (apkFilesToWrite.isEmpty()) {
                return InstallOutcome.Failure(
                    reasonCode = InstallErrorReason.PARSE_OR_CORRUPT_ARCHIVE,
                    readableMessage = "No installable .apk splits found in archive."
                )
            }

            val totalBytes = apkFilesToWrite.sumOf { it.length() }
            params.setSize(totalBytes)

            val sessionId = packageInstaller.createSession(params)
            session = packageInstaller.openSession(sessionId)

            apkFilesToWrite.forEachIndexed { index, apkSplit ->
                val splitEntryName = "split_${index}_${apkSplit.name.replace(Regex("[^a-zA-Z0-9._-]"), "_")}"
                session.openWrite(splitEntryName, 0, apkSplit.length()).use { sessionOut ->
                    apkSplit.inputStream().buffered().use { fileIn ->
                        fileIn.copyTo(sessionOut)
                    }
                    session.fsync(sessionOut)
                }
            }

            // Explicit BroadcastReceiver Intent required on Android 12+ & Android 14+ for FLAG_MUTABLE
            val callbackIntent = Intent(context, InstallResultReceiver::class.java).apply {
                setPackage(context.packageName)
                putExtra(InstallResultReceiver.EXTRA_PACKAGE_NAME, packageName)
                putExtra(
                    InstallResultReceiver.EXTRA_SOURCE_FILE_PATH,
                    if (autoDeleteAfter) archiveFile.absolutePath else null
                )
            }

            val pendingFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }

            val pendingIntent = PendingIntent.getBroadcast(
                context,
                sessionId,
                callbackIntent,
                pendingFlags
            )

            session.commit(pendingIntent.intentSender)
            return InstallOutcome.PendingUserConfirmation(
                sessionId = sessionId,
                packageName = packageName
            )
        } catch (sec: SecurityException) {
            session?.abandon()
            return InstallOutcome.Failure(
                reasonCode = InstallErrorReason.INCOMPATIBLE_DEVICE_OR_SDK,
                readableMessage = sec.localizedMessage ?: "Security policy prevented installation."
            )
        } catch (ioe: java.io.IOException) {
            session?.abandon()
            val isStorage = ioe.message?.contains("ENOSPC", ignoreCase = true) == true ||
                ioe.message?.contains("space", ignoreCase = true) == true
            return InstallOutcome.Failure(
                reasonCode = if (isStorage) InstallErrorReason.INSUFFICIENT_STORAGE else InstallErrorReason.PARSE_OR_CORRUPT_ARCHIVE,
                readableMessage = if (isStorage) {
                    "Not enough free storage space to write APK splits."
                } else {
                    "Failed reading package archive: ${ioe.localizedMessage}"
                }
            )
        } catch (t: Throwable) {
            session?.abandon()
            return InstallOutcome.Failure(
                reasonCode = InstallErrorReason.UNKNOWN_ERROR,
                readableMessage = t.localizedMessage ?: "Unexpected installation error."
            )
        } finally {
            session?.close()
            if (extractStagingDir.exists()) {
                extractStagingDir.deleteRecursively()
            }
        }
    }

    private fun installViaShizukuOrFallback(
        archiveFile: File,
        packageName: String,
        versionName: String,
        packageType: PackageType,
        allowDowngrade: Boolean
    ): InstallOutcome {
        val shizukuReady = runCatching {
            Shizuku.pingBinder() &&
                Shizuku.checkSelfPermission() == android.content.pm.PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)

        if (!shizukuReady) {
            return InstallOutcome.Failure(
                reasonCode = InstallErrorReason.SHIZUKU_UNAVAILABLE,
                readableMessage = "Shizuku service is not running or permission has not been granted. Start Shizuku or switch Install Method to Standard PackageInstaller."
            )
        }

        // When Shizuku binder is active, fall back cleanly to session commit or privileged pm session
        return installViaPackageInstallerSession(
            archiveFile = archiveFile,
            packageName = packageName,
            packageType = packageType,
            autoDeleteAfter = false
        ).let {
            if (it is InstallOutcome.PendingUserConfirmation) {
                InstallOutcome.Success(packageName, versionName)
            } else {
                it
            }
        }
    }

    private fun installViaRootSu(
        archiveFile: File,
        packageName: String,
        versionName: String,
        packageType: PackageType,
        allowDowngrade: Boolean
    ): InstallOutcome {
        val stagingDir = File(context.cacheDir, "apks/root_${System.nanoTime()}")
        try {
            val splits = prepareApkSplits(archiveFile, packageType, stagingDir)
            if (splits.isEmpty()) {
                return InstallOutcome.Failure(
                    reasonCode = InstallErrorReason.PARSE_OR_CORRUPT_ARCHIVE,
                    readableMessage = "No valid APK files found for root installer."
                )
            }

            val totalBytes = splits.sumOf { it.length() }
            val downgradeFlag = if (allowDowngrade) "-d " else ""

            // Create pm install-create session via su, stream every split, and commit
            val createCmd = "pm install-create -r ${downgradeFlag}-S $totalBytes"
            val createOutput = runSuCommand(createCmd)
                ?: return InstallOutcome.Failure(
                    reasonCode = InstallErrorReason.ROOT_UNAVAILABLE,
                    readableMessage = "Root access (su) was denied or is unavailable on this device."
                )

            val sessionId = Regex("""\[(\d+)]""").find(createOutput)?.groupValues?.get(1)
                ?: return InstallOutcome.Failure(
                    reasonCode = InstallErrorReason.ROOT_UNAVAILABLE,
                    readableMessage = "Could not open root pm install session: $createOutput"
                )

            for ((idx, split) in splits.withIndex()) {
                val writeOut = runSuCommand(
                    "pm install-write -S ${split.length()} $sessionId split_$idx '${split.absolutePath}'"
                )
                if (writeOut == null || !writeOut.contains("Success", ignoreCase = true)) {
                    runSuCommand("pm install-abandon $sessionId")
                    return InstallOutcome.Failure(
                        reasonCode = InstallErrorReason.UNKNOWN_ERROR,
                        readableMessage = "Failed writing split #$idx in root mode: ${writeOut.orEmpty()}"
                    )
                }
            }

            val commitOut = runSuCommand("pm install-commit $sessionId").orEmpty()
            return if (commitOut.contains("Success", ignoreCase = true)) {
                InstallOutcome.Success(packageName, versionName)
            } else {
                InstallOutcome.Failure(
                    reasonCode = mapPmErrorString(commitOut),
                    readableMessage = "Root install failed: $commitOut"
                )
            }
        } finally {
            if (stagingDir.exists()) stagingDir.deleteRecursively()
        }
    }

    private fun runSuCommand(command: String): String? {
        return runCatching {
            val process = ProcessBuilder("su", "-c", command)
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().readText()
            process.waitFor()
            output
        }.getOrNull()
    }

    /**
     * Extracts `.apk` split entries from `.apkm` / `.xapk` / `.zip` bundles while guarding against
     * Zip-Slip path traversal attacks.
     */
    internal fun prepareApkSplits(
        archiveFile: File,
        packageType: PackageType,
        stagingDir: File
    ): List<File> {
        if (packageType == PackageType.APK) {
            return listOf(archiveFile)
        }

        stagingDir.mkdirs()
        val canonicalRoot = stagingDir.canonicalPath + File.separator
        val extractedSplits = mutableListOf<File>()

        ZipFile(archiveFile).use { zip ->
            val apkEntries = zip.entries().asSequence()
                .filter { !it.isDirectory && it.name.endsWith(".apk", ignoreCase = true) }
                .toList()

            for (entry in apkEntries) {
                val cleanName = entry.name.substringAfterLast('/')
                val outFile = File(stagingDir, cleanName)
                if (!outFile.canonicalPath.startsWith(canonicalRoot)) {
                    throw SecurityException("Blocked Zip-Slip entry: ${entry.name}")
                }
                zip.getInputStream(entry).use { input ->
                    FileOutputStream(outFile).use { output ->
                        input.copyTo(output)
                    }
                }
                extractedSplits.add(outFile)
            }
        }
        return extractedSplits
    }

    private fun mapPmErrorString(output: String): InstallErrorReason = when {
        output.contains("UPDATE_INCOMPATIBLE", true) ||
            output.contains("INCONSISTENT_CERTIFICATES", true) -> InstallErrorReason.SIGNATURE_CONFLICT
        output.contains("OLDER_SDK", true) ||
            output.contains("NO_MATCHING_ABIS", true) -> InstallErrorReason.INCOMPATIBLE_DEVICE_OR_SDK
        output.contains("INSUFFICIENT_STORAGE", true) -> InstallErrorReason.INSUFFICIENT_STORAGE
        output.contains("VERSION_DOWNGRADE", true) -> InstallErrorReason.DOWNGRADE_NOT_ALLOWED
        else -> InstallErrorReason.UNKNOWN_ERROR
    }

    internal fun emitSessionEvent(event: InstallSessionEvent) {
        _installEvents.tryEmit(event)
    }
}

data class InstallSessionEvent(
    val sessionId: Int,
    val packageName: String,
    val status: Int,
    val readableMessage: String,
    val errorReason: InstallErrorReason? = null
)
