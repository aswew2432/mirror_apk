package com.mirrorstore.app.domain.model

import kotlinx.serialization.Serializable

/**
 * High-level store section / category chip used on the Google Play-inspired Home & Games tabs.
 */
enum class StoreSection(val label: String) {
    FOR_YOU("Discover"),
    TOP_CHARTS("All releases"),
    CATEGORIES("Categories"),
    NEW_RELEASES("New")
}

enum class StoreContentType {
    APPS,
    GAMES
}

/**
 * Package archive format supported by MirrorStore's downloader and PackageInstaller session engine.
 */
@Serializable
enum class PackageType(val displayLabel: String) {
    APK("APK"),
    APKM("APKM Split Bundle"),
    XAPK("XAPK Split Bundle"),
    SPLIT_BUNDLE("ZIP Split Bundle")
}

/**
 * Summary card model rendered in carousels, top charts, and search results.
 */
@Serializable
data class AppSummary(
    val id: String,
    val packageName: String,
    val name: String,
    val developer: String,
    val iconUrl: String,
    val versionName: String,
    val sizeLabel: String,
    val rating: Float,
    val downloadsCountLabel: String = "10M+",
    val category: String = "Tools",
    val isGame: Boolean = false,
    val pageUrl: String,
    val updatedLabel: String = "Updated recently",
    val accentColorHex: Long = 0xFF0B57D0
)

/**
 * Home feed containing grouped horizontal carousels and ranked lists.
 */
data class StoreFeed(
    val trending: List<AppSummary>,
    val recentlyUpdated: List<AppSummary>,
    val topFree: List<AppSummary>,
    val categories: List<String> = listOf(
        "Communication",
        "Productivity",
        "Browsers",
        "Media & Video",
        "Photography",
        "Tools & Utilities",
        "Security & Privacy",
        "Action Games",
        "Strategy & Puzzle"
    )
)

/**
 * Detailed app page model including description, changelog, screenshots, permissions, and versions.
 */
@Serializable
data class AppDetail(
    val id: String,
    val packageName: String,
    val name: String,
    val developer: String,
    val iconUrl: String,
    val latestVersionName: String,
    val latestVersionCode: Long,
    val sizeLabel: String,
    val rating: Float,
    val ratingCountLabel: String,
    val downloadsLabel: String,
    val category: String,
    val minAndroidLabel: String,
    val minSdkInt: Int,
    val targetSdkInt: Int,
    val description: String,
    val whatsNew: String,
    val screenshots: List<String>,
    val permissions: List<String>,
    val sha256CertFingerprint: String?,
    val pageUrl: String,
    val versions: List<AppVersion>,
    val isGame: Boolean = false
)

/**
 * A specific version release (e.g., "134.0.6998.45" or "135.0.0.1 beta") on APKMirror.
 */
@Serializable
data class AppVersion(
    val versionName: String,
    val versionCode: Long = 0L,
    val releaseDateLabel: String,
    val isBetaOrAlpha: Boolean,
    val minAndroidLabel: String,
    val variantsCount: Int,
    val versionPageUrl: String,
    val whatsNew: String = "",
    val variants: List<ApkVariant> = emptyList()
)

/**
 * A downloadable APK or APKM bundle variant tailored for a specific CPU architecture, minSdk, & DPI.
 */
@Serializable
data class ApkVariant(
    val variantId: String,
    val versionName: String,
    val versionCode: Long,
    val packageType: PackageType,
    val architecture: String, // e.g., "arm64-v8a", "armeabi-v7a", "x86_64", "universal"
    val minAndroidLabel: String,
    val minSdkInt: Int,
    val dpiLabel: String, // e.g., "nodpi", "480dpi", "320-640dpi"
    val sizeLabel: String,
    val sizeBytes: Long,
    val sha256: String? = null,
    val md5: String? = null,
    val variantPageUrl: String
)

/**
 * Resolved direct download link + cryptographic metadata returned after navigating APKMirror's
 * multi-step download page flow.
 */
data class ResolvedDownload(
    val directUrl: String,
    val fileName: String,
    val packageType: PackageType,
    val expectedSizeBytes: Long,
    val expectedSha256: String?,
    val expectedMd5: String?,
    val signerCertSha256: String?
)
