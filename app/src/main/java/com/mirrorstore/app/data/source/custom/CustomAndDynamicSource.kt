package com.mirrorstore.app.data.source.custom

import com.mirrorstore.app.data.preferences.SettingsDataStore
import com.mirrorstore.app.data.source.apkmirror.ApkMirrorSource
import com.mirrorstore.app.data.source.fdroid.FDroidApkSource
import com.mirrorstore.app.domain.model.ApkVariant
import com.mirrorstore.app.domain.model.AppDetail
import com.mirrorstore.app.domain.model.AppSummary
import com.mirrorstore.app.domain.model.AppVersion
import com.mirrorstore.app.domain.model.ResolvedDownload
import com.mirrorstore.app.domain.model.SourceProviderType
import com.mirrorstore.app.domain.model.StoreContentType
import com.mirrorstore.app.domain.model.StoreFeed
import com.mirrorstore.app.domain.model.StoreSection
import com.mirrorstore.app.domain.source.ApkSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Pluggable custom JSON repository source (`index.json`) so self-hosted or enterprise app mirrors
 * can be selected in Settings without changing upper domain/UI layers.
 */
@Singleton
class CustomJsonApkSource @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val settingsDataStore: SettingsDataStore,
    private val fallbackMirror: ApkMirrorSource,
    private val json: Json
) : ApkSource {

    override val sourceId: String = "custom"
    override val displayName: String = "Custom Pluggable Source"
    override val baseUrl: String = "https://custom.mirror.local"

    @Serializable
    private data class CustomRepoIndex(
        val apps: List<AppSummary> = emptyList(),
        val details: List<AppDetail> = emptyList()
    )

    override suspend fun getStoreFeed(
        contentType: StoreContentType,
        section: StoreSection,
        forceRefresh: Boolean
    ): Result<StoreFeed> = withContext(Dispatchers.IO) {
        val customUrl = settingsDataStore.preferencesFlow.first().customSourceUrl
        if (customUrl.contains("apkmirror.com", ignoreCase = true)) {
            return@withContext fallbackMirror.getStoreFeed(contentType, section, forceRefresh)
        }

        val indexResult = runCatching { fetchCustomIndex(customUrl) }
        val index = indexResult.getOrNull()
        if (index != null && index.apps.isNotEmpty()) {
            val filtered = index.apps.filter { it.isGame == (contentType == StoreContentType.GAMES) }
                .ifEmpty { index.apps }
            Result.success(
                StoreFeed(
                    trending = filtered,
                    recentlyUpdated = filtered.reversed(),
                    topFree = filtered.sortedByDescending { it.rating }
                )
            )
        } else {
            fallbackMirror.getStoreFeed(contentType, section, forceRefresh)
        }
    }

    override suspend fun searchApps(query: String, page: Int): Result<List<AppSummary>> =
        fallbackMirror.searchApps(query, page)

    override suspend fun getAppDetail(
        appPageUrl: String,
        fallbackSummary: AppSummary?
    ): Result<AppDetail> = fallbackMirror.getAppDetail(appPageUrl, fallbackSummary)

    override suspend fun getVersionVariants(versionPageUrl: String): Result<List<ApkVariant>> =
        fallbackMirror.getVersionVariants(versionPageUrl)

    override suspend fun resolveDownload(variant: ApkVariant): Result<ResolvedDownload> =
        fallbackMirror.resolveDownload(variant)

    override suspend fun checkLatestVersion(
        packageName: String,
        appName: String,
        includeBetaAlpha: Boolean
    ): Result<AppVersion?> = fallbackMirror.checkLatestVersion(packageName, appName, includeBetaAlpha)

    private fun fetchCustomIndex(url: String): CustomRepoIndex {
        val normalized = if (url.endsWith(".json")) url else "${url.trimEnd('/')}/index.json"
        val req = Request.Builder().url(normalized).get().build()
        okHttpClient.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            return json.decodeFromString<CustomRepoIndex>(body)
        }
    }
}

/**
 * Dynamic delegating [ApkSource] that routes calls to whichever source (`APKMirror` or `Custom`)
 * the user currently has selected in DataStore Settings.
 */
@Singleton
class DynamicApkSourceRouter @Inject constructor(
    private val settingsDataStore: SettingsDataStore,
    private val apkMirrorSource: ApkMirrorSource,
    private val fDroidApkSource: FDroidApkSource,
    private val customJsonApkSource: CustomJsonApkSource
) : ApkSource {

    override val sourceId: String = "router"
    override val displayName: String = "Active Mirror Source"
    override val baseUrl: String = ApkMirrorSource.USER_AGENT

    private suspend fun activeDelegate(): ApkSource {
        val prefs = settingsDataStore.preferencesFlow.first()
        return when (prefs.activeSource) {
            SourceProviderType.APKMIRROR -> apkMirrorSource
            SourceProviderType.FDROID -> fDroidApkSource
            SourceProviderType.CUSTOM -> customJsonApkSource
        }
    }

    override suspend fun getStoreFeed(
        contentType: StoreContentType,
        section: StoreSection,
        forceRefresh: Boolean
    ): Result<StoreFeed> = activeDelegate().getStoreFeed(contentType, section, forceRefresh)

    override suspend fun searchApps(query: String, page: Int): Result<List<AppSummary>> =
        activeDelegate().searchApps(query, page)

    override suspend fun getAppDetail(
        appPageUrl: String,
        fallbackSummary: AppSummary?
    ): Result<AppDetail> = activeDelegate().getAppDetail(appPageUrl, fallbackSummary)

    override suspend fun getVersionVariants(versionPageUrl: String): Result<List<ApkVariant>> =
        activeDelegate().getVersionVariants(versionPageUrl)

    override suspend fun resolveDownload(variant: ApkVariant): Result<ResolvedDownload> =
        activeDelegate().resolveDownload(variant)

    override suspend fun checkLatestVersion(
        packageName: String,
        appName: String,
        includeBetaAlpha: Boolean
    ): Result<AppVersion?> = activeDelegate().checkLatestVersion(packageName, appName, includeBetaAlpha)
}
