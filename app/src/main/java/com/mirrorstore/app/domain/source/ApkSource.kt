package com.mirrorstore.app.domain.source

import com.mirrorstore.app.domain.model.ApkVariant
import com.mirrorstore.app.domain.model.AppDetail
import com.mirrorstore.app.domain.model.AppSummary
import com.mirrorstore.app.domain.model.AppVersion
import com.mirrorstore.app.domain.model.ResolvedDownload
import com.mirrorstore.app.domain.model.StoreContentType
import com.mirrorstore.app.domain.model.StoreFeed
import com.mirrorstore.app.domain.model.StoreSection

/**
 * Swappable repository contract for discovering, searching, inspecting, and resolving Android
 * application packages.
 *
 * Out of the box, MirrorStore provides:
 * - `ApkMirrorSource`: live HTML + RSS parser for APKMirror with respectful rate-limiting,
 *   robots.txt compliance, Room/OkHttp caching, and multi-step download resolution.
 * - `CustomJsonApkSource`: pluggable custom mirror endpoint adapter.
 */
interface ApkSource {

    /** Unique identifier for this source (e.g. "apkmirror", "custom"). */
    val sourceId: String

    /** Human-readable display title. */
    val displayName: String

    /** Base HTTPS URL of the upstream repository. */
    val baseUrl: String

    /** Load home carousels (Trending, Recently Updated, Top Free) for Apps or Games. */
    suspend fun getStoreFeed(
        contentType: StoreContentType,
        section: StoreSection = StoreSection.FOR_YOU,
        forceRefresh: Boolean = false
    ): Result<StoreFeed>

    /** Search packages by keyword, developer, or applicationId. */
    suspend fun searchApps(
        query: String,
        page: Int = 1
    ): Result<List<AppSummary>>

    /** Load full application page including metadata, changelog, screenshots, and version history. */
    suspend fun getAppDetail(
        appPageUrl: String,
        fallbackSummary: AppSummary? = null
    ): Result<AppDetail>

    /** Load all CPU/DPI/SDK variants for a specific release version page. */
    suspend fun getVersionVariants(
        versionPageUrl: String
    ): Result<List<ApkVariant>>

    /**
     * Navigate the multi-step download page flow (`variant page` -> `download page` -> `download.php?id=...`)
     * and return the direct file URL plus SHA-256/MD5 checksums.
     */
    suspend fun resolveDownload(
        variant: ApkVariant
    ): Result<ResolvedDownload>

    /** Check whether a newer version exists for an installed package. */
    suspend fun checkLatestVersion(
        packageName: String,
        appName: String,
        includeBetaAlpha: Boolean
    ): Result<AppVersion?>
}
