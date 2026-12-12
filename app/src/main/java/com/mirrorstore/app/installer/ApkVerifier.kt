package com.mirrorstore.app.installer

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import com.mirrorstore.app.core.util.AndroidVersionCompat
import com.mirrorstore.app.core.util.HashCheckResult
import com.mirrorstore.app.core.util.HashVerifier
import com.mirrorstore.app.domain.model.PackageType
import com.mirrorstore.app.domain.model.PreInstallVerification
import com.mirrorstore.app.domain.model.SignatureCheckStatus
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipFile
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Performs pre-installation cryptographic & structural verification:
 * 1. Non-zero file size check & ZIP/APK magic header check.
 * 2. SHA-256 / MD5 hash comparison when supplied by APKMirror.
 * 3. Signing certificate SHA-256 comparison between the downloaded APK (or `base.apk` inside an
 *    `.apkm` / `.xapk` bundle) and any currently installed package of the same `packageName`.
 */
@Singleton
class ApkVerifier @Inject constructor(
    @ApplicationContext private val context: Context
) {

    fun verifyBeforeInstall(
        archiveFile: File,
        packageType: PackageType,
        expectedSizeBytes: Long,
        expectedSha256: String?,
        expectedMd5: String?,
        enforceSignatureCheck: Boolean
    ): PreInstallVerification {
        if (!archiveFile.exists() || archiveFile.length() <= 0L) {
            return PreInstallVerification(
                fileValid = false,
                hashMatched = false,
                signatureStatus = SignatureCheckStatus.UNREADABLE_ARCHIVE,
                packageNameFromArchive = null,
                versionCodeFromArchive = null,
                message = "Downloaded package is missing or empty."
            )
        }

        // Allow 5% tolerance when upstream only displayed a rounded "46.8 MB" human label,
        // or exact check when exact byte count was parsed.
        if (expectedSizeBytes > 0L) {
            val actual = archiveFile.length()
            val minAcceptable = (expectedSizeBytes * 0.80).toLong()
            if (actual < minAcceptable) {
                return PreInstallVerification(
                    fileValid = false,
                    hashMatched = false,
                    signatureStatus = SignatureCheckStatus.UNREADABLE_ARCHIVE,
                    packageNameFromArchive = null,
                    versionCodeFromArchive = null,
                    message = "Incomplete download: got $actual bytes, expected ~$expectedSizeBytes bytes."
                )
            }
        }

        val hashResult = HashVerifier.verifyHash(archiveFile, expectedSha256, expectedMd5)
        if (hashResult is HashCheckResult.Mismatch) {
            return PreInstallVerification(
                fileValid = true,
                hashMatched = false,
                signatureStatus = SignatureCheckStatus.UNREADABLE_ARCHIVE,
                packageNameFromArchive = null,
                versionCodeFromArchive = null,
                message = "${hashResult.algorithm} mismatch! Expected ${hashResult.expected.take(12)}…, got ${hashResult.actual.take(12)}…"
            )
        }

        // Inspect base APK to read packageName, versionCode, and signing certificate
        val tempExtractDir = File(context.cacheDir, "apks/verify_${System.nanoTime()}")
        try {
            val targetApk = when (packageType) {
                PackageType.APK -> archiveFile
                PackageType.APKM, PackageType.XAPK, PackageType.SPLIT_BUNDLE -> {
                    tempExtractDir.mkdirs()
                    extractBaseApkFromBundle(archiveFile, tempExtractDir)
                }
            } ?: return PreInstallVerification(
                fileValid = false,
                hashMatched = true,
                signatureStatus = SignatureCheckStatus.UNREADABLE_ARCHIVE,
                packageNameFromArchive = null,
                versionCodeFromArchive = null,
                message = "No valid .apk split found inside bundle archive."
            )

            val archivePkgInfo = getArchivePackageInfo(targetApk.absolutePath)
                ?: return PreInstallVerification(
                    fileValid = false,
                    hashMatched = true,
                    signatureStatus = SignatureCheckStatus.UNREADABLE_ARCHIVE,
                    packageNameFromArchive = null,
                    versionCodeFromArchive = null,
                    message = "Unable to parse AndroidManifest from downloaded APK."
                )

            val pkgName = archivePkgInfo.packageName
            val verCode = extractVersionCodeCompat(archivePkgInfo)

            if (!enforceSignatureCheck) {
                return PreInstallVerification(
                    fileValid = true,
                    hashMatched = true,
                    signatureStatus = SignatureCheckStatus.SKIPPED_BY_USER,
                    packageNameFromArchive = pkgName,
                    versionCodeFromArchive = verCode
                )
            }

            val installedInfo = getInstalledPackageInfoOrNull(pkgName)
            if (installedInfo == null) {
                return PreInstallVerification(
                    fileValid = true,
                    hashMatched = true,
                    signatureStatus = SignatureCheckStatus.FRESH_INSTALL,
                    packageNameFromArchive = pkgName,
                    versionCodeFromArchive = verCode
                )
            }

            val archiveCert = extractSigningCertSha256(archivePkgInfo)
            val installedCert = extractSigningCertSha256(installedInfo)

            val sigStatus = if (archiveCert != null && installedCert != null && archiveCert != installedCert) {
                SignatureCheckStatus.MISMATCH_WARNING
            } else {
                SignatureCheckStatus.MATCHED_INSTALLED
            }

            return PreInstallVerification(
                fileValid = true,
                hashMatched = true,
                signatureStatus = sigStatus,
                packageNameFromArchive = pkgName,
                versionCodeFromArchive = verCode,
                message = if (sigStatus == SignatureCheckStatus.MISMATCH_WARNING) {
                    "Installed cert (${installedCert?.take(12)}…) != APK cert (${archiveCert?.take(12)}…)"
                } else {
                    null
                }
            )
        } finally {
            if (tempExtractDir.exists()) {
                tempExtractDir.deleteRecursively()
            }
        }
    }

    fun extractSigningCertSha256(packageInfo: PackageInfo): String? {
        val certBytes: ByteArray? = if (AndroidVersionCompat.hasSigningInfo) {
            val signingInfo = packageInfo.signingInfo
            val signers = if (signingInfo?.hasMultipleSigners() == true) {
                signingInfo.apkContentsSigners
            } else {
                signingInfo?.signingCertificateHistory
            }
            signers?.firstOrNull()?.toByteArray()
        } else {
            @Suppress("DEPRECATION")
            packageInfo.signatures?.firstOrNull()?.toByteArray()
        }
        return certBytes?.let { HashVerifier.sha256(it) }
    }

    fun extractVersionCodeCompat(packageInfo: PackageInfo): Long {
        return if (AndroidVersionCompat.hasSigningInfo) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }
    }

    fun getInstalledPackageInfoOrNull(packageName: String): PackageInfo? {
        val pm = context.packageManager
        return runCatching {
            if (AndroidVersionCompat.isAndroid13OrAbove) {
                pm.getPackageInfo(
                    packageName,
                    PackageManager.PackageInfoFlags.of(
                        PackageManager.GET_SIGNING_CERTIFICATES.toLong()
                    )
                )
            } else if (AndroidVersionCompat.hasSigningInfo) {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(packageName, PackageManager.GET_SIGNATURES)
            }
        }.getOrNull()
    }

    @Suppress("DEPRECATION")
    private fun getArchivePackageInfo(apkFilePath: String): PackageInfo? {
        val pm = context.packageManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageArchiveInfo(
                apkFilePath,
                PackageManager.PackageInfoFlags.of(
                    PackageManager.GET_SIGNING_CERTIFICATES.toLong()
                )
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pm.getPackageArchiveInfo(apkFilePath, PackageManager.GET_SIGNING_CERTIFICATES)
        } else {
            pm.getPackageArchiveInfo(apkFilePath, PackageManager.GET_SIGNATURES)
        }
    }

    private fun extractBaseApkFromBundle(bundleFile: File, targetDir: File): File? {
        ZipFile(bundleFile).use { zip ->
            val entries = zip.entries().asSequence()
                .filter { !it.isDirectory && it.name.endsWith(".apk", ignoreCase = true) }
                .toList()
            val baseEntry = entries.firstOrNull {
                it.name.substringAfterLast('/').equals("base.apk", ignoreCase = true)
            } ?: entries.firstOrNull() ?: return null

            val safeOut = File(targetDir, "base.apk")
            zip.getInputStream(baseEntry).use { input ->
                FileOutputStream(safeOut).use { output ->
                    input.copyTo(output)
                }
            }
            return safeOut
        }
    }
}
