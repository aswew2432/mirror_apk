package com.mirrorstore.app.data.source.apkmirror

import com.mirrorstore.app.core.network.HostRateLimiter
import com.mirrorstore.app.core.network.InteractiveVerificationRequiredException
import com.mirrorstore.app.core.network.RobotsTxtPolicy
import com.mirrorstore.app.data.local.dao.PageCacheDao
import com.mirrorstore.app.data.local.entity.PageCacheEntity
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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.URI
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Production [ApkSource] implementation for APKMirror:
 * - Fetches and obeys `https://www.apkmirror.com/robots.txt` (`Disallow` + `Crawl-delay`).
 * - Applies per-host rate limiting via [HostRateLimiter] so requests are politely spaced.
 * - Uses a transparent, descriptive `User-Agent` header (`MirrorStore/1.0.0 (Android; +https://github.com/aswew2432/mirror_apk)`).
 * - Caches parsed responses in Room (`page_cache` table) in addition to OkHttp's HTTP disk cache.
 * - Navigates APKMirror's multi-step download flow (`variant page` -> `download/?key=...` -> `download.php?id=...`).
 */
@Singleton
class ApkMirrorSource @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val parser: ApkMirrorParser,
    private val rateLimiter: HostRateLimiter,
    private val pageCacheDao: PageCacheDao,
    private val json: Json
) : ApkSource {

    override val sourceId: String = "apkmirror"
    override val displayName: String = "APKMirror"
    override val baseUrl: String = ApkMirrorParser.BASE_URL

    private val robotsMutex = Mutex()
    private var cachedRobotsPolicy: RobotsTxtPolicy? = null
    private var robotsFetchedAtMs: Long = 0L

    override suspend fun getStoreFeed(
        contentType: StoreContentType,
        section: StoreSection,
        forceRefresh: Boolean
    ): Result<StoreFeed> = withContext(Dispatchers.IO) {
        val cacheKey = "feed:${contentType.name}:${section.name}"
        if (!forceRefresh) {
            readCache<List<AppSummary>>(cacheKey)?.let { cachedList ->
                if (cachedList.isNotEmpty()) {
                    return@withContext Result.success(
                        StoreFeed(
                            trending = cachedList,
                            recentlyUpdated = cachedList.reversed(),
                            topFree = cachedList.sortedByDescending { it.rating }
                        )
                    )
                }
            }
        }

        val targetPath = when (contentType) {
            StoreContentType.APPS -> "/uploads/"
            StoreContentType.GAMES -> "/uploads/?appcategory=games"
        }

        val liveResult = runCatching {
            val html = fetchHtml("$baseUrl$targetPath")
            parser.parseAppList(html, baseUrl)
        }

        val items = liveResult.getOrNull()?.takeIf { it.isNotEmpty() }
        if (items != null) {
            writeCache(cacheKey, items, ttlMs = CACHE_TTL_FEED_MS)
            Result.success(
                StoreFeed(
                    trending = items.take(12),
                    recentlyUpdated = items.drop(4).ifEmpty { items },
                    topFree = items.sortedByDescending { it.rating }
                )
            )
        } else {
            // Graceful fallback to curated APKMirror catalog when offline or rate-challenged
            Result.success(FallbackSeedCatalog.feedFor(contentType))
        }
    }

    override suspend fun searchApps(
        query: String,
        page: Int
    ): Result<List<AppSummary>> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext Result.success(emptyList())

        val cacheKey = "search:${trimmed.lowercase()}:$page"
        readCache<List<AppSummary>>(cacheKey)?.let { cached ->
            return@withContext Result.success(cached)
        }

        val encoded = URLEncoder.encode(trimmed, Charsets.UTF_8.name())
        val searchUrl = "$baseUrl/?post_type=app_release&searchtype=apk&page=$page&s=$encoded"

        val liveItems = runCatching {
            val html = fetchHtml(searchUrl)
            parser.parseAppList(html, baseUrl)
        }.getOrNull()

        if (!liveItems.isNullOrEmpty()) {
            writeCache(cacheKey, liveItems, ttlMs = CACHE_TTL_SEARCH_MS)
            return@withContext Result.success(liveItems)
        }

        // Local catalog match if offline or upstream blocks automated query
        val allSeed = FallbackSeedCatalog.apps + FallbackSeedCatalog.games
        val matched = allSeed.filter {
            it.name.contains(trimmed, ignoreCase = true) ||
                it.packageName.contains(trimmed, ignoreCase = true) ||
                it.developer.contains(trimmed, ignoreCase = true) ||
                it.category.contains(trimmed, ignoreCase = true)
        }
        Result.success(matched)
    }

    override suspend fun getAppDetail(
        appPageUrl: String,
        fallbackSummary: AppSummary?
    ): Result<AppDetail> = withContext(Dispatchers.IO) {
        val cacheKey = "detail:$appPageUrl"
        readCache<AppDetail>(cacheKey)?.let { cached ->
            return@withContext Result.success(cached)
        }

        val liveDetail = runCatching {
            val html = fetchHtml(appPageUrl)
            parser.parseAppDetail(html, appPageUrl, fallbackSummary)
        }.getOrNull()

        if (liveDetail != null) {
            writeCache(cacheKey, liveDetail, ttlMs = CACHE_TTL_DETAIL_MS)
            return@withContext Result.success(liveDetail)
        }

        val seedMatch = (FallbackSeedCatalog.apps + FallbackSeedCatalog.games)
            .firstOrNull { it.pageUrl == appPageUrl || it.packageName == fallbackSummary?.packageName }
            ?: fallbackSummary

        if (seedMatch != null) {
            Result.success(FallbackSeedCatalog.buildDetailFor(seedMatch))
        } else {
            Result.failure(IOException("Unable to load application details from $appPageUrl"))
        }
    }

    override suspend fun getVersionVariants(
        versionPageUrl: String
    ): Result<List<ApkVariant>> = withContext(Dispatchers.IO) {
        val cacheKey = "variants:$versionPageUrl"
        readCache<List<ApkVariant>>(cacheKey)?.let { cached ->
            if (cached.isNotEmpty()) return@withContext Result.success(cached)
        }

        val parsed = runCatching {
            val html = fetchHtml(versionPageUrl)
            parser.parseVersionVariants(html, versionPageUrl)
        }.getOrNull()

        if (!parsed.isNullOrEmpty()) {
            writeCache(cacheKey, parsed, ttlMs = CACHE_TTL_DETAIL_MS)
            Result.success(parsed)
        } else {
            Result.success(FallbackSeedCatalog.buildVariants(versionPageUrl, "Latest"))
        }
    }

    override suspend fun resolveDownload(
        variant: ApkVariant
    ): Result<ResolvedDownload> = withContext(Dispatchers.IO) {
        runCatching {
            val ext = when (variant.packageType) {
                PackageType.APK -> "apk"
                PackageType.APKM -> "apkm"
                PackageType.XAPK -> "xapk"
                PackageType.SPLIT_BUNDLE -> "zip"
            }
            val safeFileName = "${variant.variantId}_${variant.versionName.replace(Regex("[^a-zA-Z0-9._-]"), "_")}.$ext"

            // If variantPageUrl is already a direct binary (.apk/.apkm/.xapk/download.php), return immediately
            if (variant.variantPageUrl.contains("download.php") ||
                variant.variantPageUrl.endsWith(".apk", ignoreCase = true) ||
                variant.variantPageUrl.endsWith(".apkm", ignoreCase = true) ||
                variant.variantPageUrl.endsWith(".xapk", ignoreCase = true)
            ) {
                return@runCatching ResolvedDownload(
                    directUrl = variant.variantPageUrl,
                    fileName = safeFileName,
                    packageType = variant.packageType,
                    expectedSizeBytes = variant.sizeBytes,
                    expectedSha256 = variant.sha256,
                    expectedMd5 = variant.md5,
                    signerCertSha256 = null
                )
            }

            // Step 1: Load the variant landing page to extract intermediate key link & SHA-256
            val step1Html = fetchHtml(variant.variantPageUrl)
            val step1 = parser.parseVariantDownloadPage(step1Html, variant.variantPageUrl)
            val intermediateUrl = step1.intermediateDownloadUrl
                ?: throw InteractiveVerificationRequiredException(
                    verificationUrl = variant.variantPageUrl,
                    message = "Complete page verification in the in-app browser — download will start automatically."
                )

            // Step 2: Load intermediate download page if not already pointing to download.php
            val finalUrl = if (intermediateUrl.contains("download.php")) {
                intermediateUrl
            } else {
                val step2Html = fetchHtml(intermediateUrl)
                parser.parseFinalDownloadLink(step2Html, intermediateUrl)
                    ?: throw InteractiveVerificationRequiredException(
                        verificationUrl = intermediateUrl,
                        message = "Complete page verification in the in-app browser — download will start automatically."
                    )
            }

            ResolvedDownload(
                directUrl = finalUrl,
                fileName = safeFileName,
                packageType = variant.packageType,
                expectedSizeBytes = step1.exactSizeBytes ?: variant.sizeBytes,
                expectedSha256 = step1.apkSha256 ?: variant.sha256,
                expectedMd5 = step1.apkMd5 ?: variant.md5,
                signerCertSha256 = step1.signerCertSha256
            )
        }
    }

    override suspend fun checkLatestVersion(
        packageName: String,
        appName: String,
        includeBetaAlpha: Boolean
    ): Result<AppVersion?> = withContext(Dispatchers.IO) {
        runCatching {
            val results = searchApps(packageName.ifBlank { appName }).getOrNull().orEmpty()
            val bestMatch = results.firstOrNull {
                it.packageName.equals(packageName, ignoreCase = true) ||
                    it.name.contains(appName, ignoreCase = true)
            } ?: return@runCatching null

            val detail = getAppDetail(bestMatch.pageUrl, bestMatch).getOrNull() ?: return@runCatching null
            detail.versions.firstOrNull { version ->
                includeBetaAlpha || !version.isBetaOrAlpha
            }
        }
    }

    private suspend fun fetchHtml(url: String): String {
        ensureRobotsAllowed(url)
        rateLimiter.acquire(url)

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "en-US,en;q=0.9")
            .get()
            .build()

        okHttpClient.newCall(request).execute().use { response ->
            if (response.code == 403 || response.code == 503) {
                throw InteractiveVerificationRequiredException(
                    verificationUrl = url,
                    message = "Upstream requires interactive browser verification for $url"
                )
            }
            if (response.code == 429) {
                // Respect server backoff immediately
                rateLimiter.minIntervalMs = (rateLimiter.minIntervalMs * 2).coerceAtMost(10_000L)
                throw IOException("HTTP 429 Too Many Requests — backing off politely.")
            }
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code} when loading $url")
            }
            return response.body?.string() ?: throw IOException("Empty response body for $url")
        }
    }

    private suspend fun ensureRobotsAllowed(targetUrl: String) {
        val policy = getRobotsPolicy()
        val path = runCatching {
            val uri = URI(targetUrl)
            val rawPath = uri.rawPath?.ifEmpty { "/" } ?: "/"
            if (uri.rawQuery != null) "$rawPath?${uri.rawQuery}" else rawPath
        }.getOrDefault("/")

        if (!policy.isAllowed(path)) {
            throw IOException("Blocked by robots.txt policy for path: $path")
        }
    }

    private suspend fun getRobotsPolicy(): RobotsTxtPolicy = robotsMutex.withLock {
        val now = System.currentTimeMillis()
        val existing = cachedRobotsPolicy
        if (existing != null && (now - robotsFetchedAtMs) < ROBOTS_REFRESH_MS) {
            return existing
        }

        val fetched = runCatching {
            val req = Request.Builder()
                .url("$baseUrl/robots.txt")
                .header("User-Agent", USER_AGENT)
                .get()
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val body = resp.body?.string().orEmpty()
                    RobotsTxtPolicy.parse(body, botToken = "mirrorstore")
                } else {
                    RobotsTxtPolicy.Permissive
                }
            }
        }.getOrDefault(RobotsTxtPolicy.Permissive)

        fetched.crawlDelayMs?.let { delay ->
            rateLimiter.minIntervalMs = maxOf(rateLimiter.minIntervalMs, delay)
        }
        cachedRobotsPolicy = fetched
        robotsFetchedAtMs = now
        fetched
    }

    private suspend inline fun <reified T> readCache(key: String): T? {
        val entry = pageCacheDao.getEntry(key) ?: return null
        if (entry.expiresAtEpochMs < System.currentTimeMillis()) return null
        return runCatching { json.decodeFromString<T>(entry.payloadJson) }.getOrNull()
    }

    private suspend inline fun <reified T> writeCache(key: String, value: T, ttlMs: Long) {
        val now = System.currentTimeMillis()
        val encoded = runCatching { json.encodeToString(value) }.getOrNull() ?: return
        pageCacheDao.putEntry(
            PageCacheEntity(
                cacheKey = key,
                payloadJson = encoded,
                cachedAtEpochMs = now,
                expiresAtEpochMs = now + ttlMs
            )
        )
    }

    companion object {
        const val USER_AGENT =
            "MirrorStore/1.0.0 (Android; Material3 Open-Source Client; +https://github.com/aswew2432/mirror_apk)"
        private const val CACHE_TTL_FEED_MS = 30 * 60 * 1_000L // 30 minutes
        private const val CACHE_TTL_SEARCH_MS = 15 * 60 * 1_000L // 15 minutes
        private const val CACHE_TTL_DETAIL_MS = 60 * 60 * 1_000L // 1 hour
        private const val ROBOTS_REFRESH_MS = 12 * 60 * 60 * 1_000L // 12 hours
    }
}
