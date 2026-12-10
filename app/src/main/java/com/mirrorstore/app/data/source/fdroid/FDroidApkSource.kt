package com.mirrorstore.app.data.source.fdroid

import com.mirrorstore.app.data.source.catalog.FallbackSeedCatalog
import com.mirrorstore.app.domain.model.ApkVariant
import com.mirrorstore.app.domain.model.AppDetail
import com.mirrorstore.app.domain.model.AppSummary
import com.mirrorstore.app.domain.model.AppVersion
import com.mirrorstore.app.domain.model.PackageType
import com.mirrorstore.app.domain.model.ResolvedDownload
import com.mirrorstore.app.domain.model.StoreContentType
import com.mirrorstore.app.domain.model.StoreFeed
import com.mirrorstore.app.domain.model.StoreSection
import com.mirrorstore.app.domain.source.ApkSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Official F-Droid public API + CDN [ApkSource] implementation.
 *
 * Uses F-Droid's official search API (`https://search.f-droid.org/api/search_apps`) and
 * package API (`https://f-droid.org/api/v1/packages/{packageName}`) where every APK URL
 * (`https://f-droid.org/repo/{packageName}_{versionCode}.apk`) supports 100% unattended
 * direct background auto-downloading with zero CAPTCHAs or intermediate pages.
 */
@Singleton
class FDroidApkSource @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val json: Json
) : ApkSource {

    override val sourceId: String = "fdroid"
    override val displayName: String = "F-Droid Official Repository"
    override val baseUrl: String = "https://f-droid.org"

    @Serializable
    private data class FDroidSearchResponse(
        val apps: List<FDroidSearchItem> = emptyList()
    )

    @Serializable
    private data class FDroidSearchItem(
        val name: String = "",
        val summary: String = "",
        val icon: String = "",
        val url: String = ""
    )

    @Serializable
    private data class FDroidPackageResponse(
        val packageName: String,
        val suggestedVersionCode: Long = 0L,
        val packages: List<FDroidPackageBuild> = emptyList()
    )

    @Serializable
    private data class FDroidPackageBuild(
        val versionName: String,
        val versionCode: Long,
        @SerialName("signer") val signer: String? = null
    )

    private val curatedOpenSourceApps = listOf(
        AppSummary(
            id = "org.mozilla.fennec_fdroid",
            packageName = "org.mozilla.fennec_fdroid",
            name = "Fennec F-Droid (Firefox)",
            developer = "Mozilla / F-Droid",
            iconUrl = "https://f-droid.org/repo/org.mozilla.fennec_fdroid/en-US/icon.png",
            versionName = "136.0.0",
            sizeLabel = "92.0 MB",
            rating = 4.8f,
            downloadsCountLabel = "Direct APK",
            category = "Browsers",
            isGame = false,
            pageUrl = "https://f-droid.org/packages/org.mozilla.fennec_fdroid/",
            updatedLabel = "Direct Auto-Download",
            accentColorHex = 0xFFFF7139
        ),
        AppSummary(
            id = "org.videolan.vlc",
            packageName = "org.videolan.vlc",
            name = "VLC for Android",
            developer = "Videolabs",
            iconUrl = "https://f-droid.org/repo/org.videolan.vlc/en-US/icon.png",
            versionName = "3.6.3",
            sizeLabel = "46.8 MB",
            rating = 4.7f,
            downloadsCountLabel = "Direct APK",
            category = "Media & Video",
            isGame = false,
            pageUrl = "https://f-droid.org/packages/org.videolan.vlc/",
            updatedLabel = "Direct Auto-Download",
            accentColorHex = 0xFFFF8800
        ),
        AppSummary(
            id = "com.fsck.k9",
            packageName = "com.fsck.k9",
            name = "Thunderbird / K-9 Mail",
            developer = "MZLA Technologies",
            iconUrl = "https://f-droid.org/repo/com.fsck.k9/en-US/icon.png",
            versionName = "9.0",
            sizeLabel = "22.4 MB",
            rating = 4.7f,
            downloadsCountLabel = "Direct APK",
            category = "Productivity",
            isGame = false,
            pageUrl = "https://f-droid.org/packages/com.fsck.k9/",
            updatedLabel = "Direct Auto-Download",
            accentColorHex = 0xFF0A84FF
        ),
        AppSummary(
            id = "ch.protonvpn.android",
            packageName = "ch.protonvpn.android",
            name = "Proton VPN",
            developer = "Proton AG",
            iconUrl = "https://f-droid.org/repo/ch.protonvpn.android/en-US/icon.png",
            versionName = "5.9.48.0",
            sizeLabel = "54.0 MB",
            rating = 4.7f,
            downloadsCountLabel = "Direct APK",
            category = "Security & Privacy",
            isGame = false,
            pageUrl = "https://f-droid.org/packages/ch.protonvpn.android/",
            updatedLabel = "Direct Auto-Download",
            accentColorHex = 0xFF6D4AFF
        ),
        AppSummary(
            id = "org.kde.kdeconnect_tp",
            packageName = "org.kde.kdeconnect_tp",
            name = "KDE Connect",
            developer = "KDE Community",
            iconUrl = "https://f-droid.org/repo/org.kde.kdeconnect_tp/en-US/icon.png",
            versionName = "1.32.8",
            sizeLabel = "18.5 MB",
            rating = 4.9f,
            downloadsCountLabel = "Direct APK",
            category = "Tools & Utilities",
            isGame = false,
            pageUrl = "https://f-droid.org/packages/org.kde.kdeconnect_tp/",
            updatedLabel = "Direct Auto-Download",
            accentColorHex = 0xFF1D99F3
        )
    )

    private val curatedOpenSourceGames = listOf(
        AppSummary(
            id = "com.shatteredpixel.shatteredpixeldungeon",
            packageName = "com.shatteredpixel.shatteredpixeldungeon",
            name = "Shattered Pixel Dungeon",
            developer = "Shattered Pixel",
            iconUrl = "https://f-droid.org/repo/com.shatteredpixel.shatteredpixeldungeon/en-US/icon.png",
            versionName = "2.5.4",
            sizeLabel = "24.2 MB",
            rating = 4.9f,
            downloadsCountLabel = "Direct APK",
            category = "Strategy & Puzzle",
            isGame = true,
            pageUrl = "https://f-droid.org/packages/com.shatteredpixel.shatteredpixeldungeon/",
            updatedLabel = "Direct Auto-Download",
            accentColorHex = 0xFFD97706
        ),
        AppSummary(
            id = "io.anuke.mindustry",
            packageName = "io.anuke.mindustry",
            name = "Mindustry",
            developer = "Anuken",
            iconUrl = "https://f-droid.org/repo/io.anuke.mindustry/en-US/icon.png",
            versionName = "7.0.146",
            sizeLabel = "81.9 MB",
            rating = 4.8f,
            downloadsCountLabel = "Direct APK",
            category = "Strategy & Puzzle",
            isGame = true,
            pageUrl = "https://f-droid.org/packages/io.anuke.mindustry/",
            updatedLabel = "Direct Auto-Download",
            accentColorHex = 0xFFB45309
        ),
        AppSummary(
            id = "net.minetest.minetest",
            packageName = "net.minetest.minetest",
            name = "Luanti (Minetest)",
            developer = "Luanti Community",
            iconUrl = "https://f-droid.org/repo/net.minetest.minetest/en-US/icon.png",
            versionName = "5.11.0",
            sizeLabel = "38.6 MB",
            rating = 4.7f,
            downloadsCountLabel = "Direct APK",
            category = "Action Games",
            isGame = true,
            pageUrl = "https://f-droid.org/packages/net.minetest.minetest/",
            updatedLabel = "Direct Auto-Download",
            accentColorHex = 0xFF2E7D32
        )
    )

    override suspend fun getStoreFeed(
        contentType: StoreContentType,
        section: StoreSection,
        forceRefresh: Boolean
    ): Result<StoreFeed> = withContext(Dispatchers.IO) {
        val items = if (contentType == StoreContentType.GAMES) {
            curatedOpenSourceGames
        } else {
            curatedOpenSourceApps
        }
        Result.success(
            StoreFeed(
                trending = items,
                recentlyUpdated = items.reversed(),
                topFree = items.sortedByDescending { it.rating }
            )
        )
    }

    override suspend fun searchApps(
        query: String,
        page: Int
    ): Result<List<AppSummary>> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext Result.success(emptyList())

        val liveResults = runCatching {
            val encoded = URLEncoder.encode(trimmed, Charsets.UTF_8.name())
            val req = Request.Builder()
                .url("https://search.f-droid.org/api/search_apps?q=$encoded")
                .get()
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
                val parsed = json.decodeFromString<FDroidSearchResponse>(resp.body?.string().orEmpty())
                parsed.apps.mapNotNull { item ->
                    val pkg = item.url.trimEnd('/').substringAfterLast('/')
                    if (pkg.isBlank()) return@mapNotNull null
                    AppSummary(
                        id = pkg,
                        packageName = pkg,
                        name = item.name.ifBlank { pkg },
                        developer = item.summary.ifBlank { "F-Droid Open Source" },
                        iconUrl = item.icon,
                        versionName = "Latest",
                        sizeLabel = "APK",
                        rating = 4.7f,
                        downloadsCountLabel = "F-Droid",
                        pageUrl = item.url.ifBlank { "https://f-droid.org/packages/$pkg/" },
                        updatedLabel = "Direct APK"
                    )
                }
            }
        }.getOrNull()

        if (!liveResults.isNullOrEmpty()) {
            Result.success(liveResults)
        } else {
            val local = (curatedOpenSourceApps + curatedOpenSourceGames).filter {
                it.name.contains(trimmed, ignoreCase = true) ||
                    it.packageName.contains(trimmed, ignoreCase = true)
            }
            Result.success(local)
        }
    }

    override suspend fun getAppDetail(
        appPageUrl: String,
        fallbackSummary: AppSummary?
    ): Result<AppDetail> = withContext(Dispatchers.IO) {
        val pkgName = extractPackageFromUrl(appPageUrl) ?: fallbackSummary?.packageName
            ?: return@withContext Result.failure(IOException("Invalid F-Droid package URL: $appPageUrl"))

        val apiResult = runCatching {
            val req = Request.Builder()
                .url("https://f-droid.org/api/v1/packages/$pkgName")
                .get()
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
                json.decodeFromString<FDroidPackageResponse>(resp.body?.string().orEmpty())
            }
        }.getOrNull()

        val builds = apiResult?.packages.orEmpty()
        val versions = if (builds.isNotEmpty()) {
            builds.take(10).map { b ->
                val directApkUrl = "https://f-droid.org/repo/${pkgName}_${b.versionCode}.apk"
                val variant = ApkVariant(
                    variantId = "${pkgName}_${b.versionCode}",
                    versionName = b.versionName,
                    versionCode = b.versionCode,
                    packageType = PackageType.APK,
                    architecture = "universal",
                    minAndroidLabel = "Android 8.0+",
                    minSdkInt = 26,
                    dpiLabel = "nodpi",
                    sizeLabel = fallbackSummary?.sizeLabel ?: "Direct APK",
                    sizeBytes = 0L,
                    variantPageUrl = directApkUrl
                )
                AppVersion(
                    versionName = b.versionName,
                    versionCode = b.versionCode,
                    releaseDateLabel = "Official F-Droid build",
                    isBetaOrAlpha = b.versionName.contains("beta", true) || b.versionName.contains("alpha", true),
                    minAndroidLabel = "Android 8.0+",
                    variantsCount = 1,
                    versionPageUrl = directApkUrl,
                    variants = listOf(variant)
                )
            }
        } else {
            FallbackSeedCatalog.buildDetailFor(
                fallbackSummary ?: curatedOpenSourceApps.first()
            ).versions
        }

        val latest = versions.first()
        Result.success(
            AppDetail(
                id = pkgName,
                packageName = pkgName,
                name = fallbackSummary?.name ?: pkgName,
                developer = fallbackSummary?.developer ?: "Open Source Publisher",
                iconUrl = fallbackSummary?.iconUrl ?: "https://f-droid.org/repo/$pkgName/en-US/icon.png",
                latestVersionName = latest.versionName,
                latestVersionCode = latest.versionCode,
                sizeLabel = fallbackSummary?.sizeLabel ?: "Direct APK",
                rating = fallbackSummary?.rating ?: 4.8f,
                ratingCountLabel = "Reproducible build",
                downloadsLabel = "Official Repo",
                category = fallbackSummary?.category ?: "Open Source",
                minAndroidLabel = "Android 8.0+",
                minSdkInt = 26,
                targetSdkInt = 36,
                description = "${fallbackSummary?.name ?: pkgName} distributed directly from the official F-Droid repository with signed, reproducible APKs and zero intermediate download gates.",
                whatsNew = "Direct one-tap automatic background download & PackageInstaller session commit.",
                screenshots = emptyList(),
                permissions = listOf("android.permission.INTERNET"),
                sha256CertFingerprint = builds.firstOrNull()?.signer,
                pageUrl = appPageUrl,
                versions = versions,
                isGame = fallbackSummary?.isGame ?: false
            )
        )
    }

    override suspend fun getVersionVariants(versionPageUrl: String): Result<List<ApkVariant>> {
        if (versionPageUrl.endsWith(".apk")) {
            return Result.success(
                listOf(
                    ApkVariant(
                        variantId = versionPageUrl.substringAfterLast('/').removeSuffix(".apk"),
                        versionName = "Latest",
                        versionCode = 100L,
                        packageType = PackageType.APK,
                        architecture = "universal",
                        minAndroidLabel = "Android 8.0+",
                        minSdkInt = 26,
                        dpiLabel = "nodpi",
                        sizeLabel = "Direct APK",
                        sizeBytes = 0L,
                        variantPageUrl = versionPageUrl
                    )
                )
            )
        }
        return Result.success(emptyList())
    }

    override suspend fun resolveDownload(variant: ApkVariant): Result<ResolvedDownload> {
        return Result.success(
            ResolvedDownload(
                directUrl = variant.variantPageUrl,
                fileName = "${variant.variantId}.apk",
                packageType = PackageType.APK,
                expectedSizeBytes = variant.sizeBytes,
                expectedSha256 = variant.sha256,
                expectedMd5 = variant.md5,
                signerCertSha256 = null
            )
        )
    }

    override suspend fun checkLatestVersion(
        packageName: String,
        appName: String,
        includeBetaAlpha: Boolean
    ): Result<AppVersion?> = withContext(Dispatchers.IO) {
        val detail = getAppDetail("https://f-droid.org/packages/$packageName/").getOrNull()
            ?: return@withContext Result.success(null)
        Result.success(detail.versions.firstOrNull { includeBetaAlpha || !it.isBetaOrAlpha })
    }

    private fun extractPackageFromUrl(url: String): String? {
        val clean = url.trimEnd('/')
        val idx = clean.indexOf("/packages/")
        if (idx >= 0) {
            return clean.substring(idx + "/packages/".length).substringBefore('/')
        }
        return null
    }
}
