package com.mirrorstore.app.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.mirrorstore.app.domain.model.AccentPreset
import com.mirrorstore.app.domain.model.DownloadDirectoryOption
import com.mirrorstore.app.domain.model.InstallMethod
import com.mirrorstore.app.domain.model.SourceProviderType
import com.mirrorstore.app.domain.model.ThemeMode
import com.mirrorstore.app.domain.model.UpdateCheckInterval
import com.mirrorstore.app.domain.model.UserPreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

private val Context.mirrorStoreDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "mirrorstore_settings"
)

@Singleton
class SettingsDataStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private object Keys {
        val ONBOARDING_ACCEPTED = booleanPreferencesKey("onboarding_accepted")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val ACCENT_PRESET = stringPreferencesKey("accent_preset")
        val AMOLED_BLACK = booleanPreferencesKey("amoled_black")
        val APP_LANGUAGE = stringPreferencesKey("app_language")

        val WIFI_ONLY = booleanPreferencesKey("wifi_only_downloads")
        val DOWNLOAD_DIR = stringPreferencesKey("download_directory")
        val AUTO_DELETE_APK = booleanPreferencesKey("auto_delete_apk")
        val PARALLEL_LIMIT = intPreferencesKey("parallel_downloads_limit")

        val INSTALL_METHOD = stringPreferencesKey("install_method")
        val PREFERRED_ABI = stringPreferencesKey("preferred_abi")
        val ALLOW_BETA = booleanPreferencesKey("allow_beta_alpha")
        val ALLOW_DOWNGRADE = booleanPreferencesKey("allow_downgrade")

        val UPDATE_INTERVAL = stringPreferencesKey("update_check_interval")
        val NOTIFY_UPDATES = booleanPreferencesKey("notify_on_updates")
        val AUTO_UPDATE = booleanPreferencesKey("auto_update_wifi_charging")

        val ACTIVE_SOURCE = stringPreferencesKey("active_source")
        val CUSTOM_SOURCE_URL = stringPreferencesKey("custom_source_url")

        val VERIFY_SIGNATURE = booleanPreferencesKey("verify_apk_signature")
    }

    val preferencesFlow: Flow<UserPreferences> = context.mirrorStoreDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { prefs ->
            UserPreferences(
                onboardingAccepted = prefs[Keys.ONBOARDING_ACCEPTED] ?: false,
                themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                    ?: ThemeMode.SYSTEM,
                dynamicColorEnabled = prefs[Keys.DYNAMIC_COLOR] ?: true,
                accentPreset = prefs[Keys.ACCENT_PRESET]?.let { runCatching { AccentPreset.valueOf(it) }.getOrNull() }
                    ?: AccentPreset.PLAY_BLUE,
                amoledBlackEnabled = prefs[Keys.AMOLED_BLACK] ?: false,
                appLanguageTag = prefs[Keys.APP_LANGUAGE] ?: "system",

                wifiOnlyDownloads = prefs[Keys.WIFI_ONLY] ?: false,
                downloadDirectory = prefs[Keys.DOWNLOAD_DIR]?.let {
                    runCatching { DownloadDirectoryOption.valueOf(it) }.getOrNull()
                } ?: DownloadDirectoryOption.APP_PRIVATE,
                autoDeleteApkAfterInstall = prefs[Keys.AUTO_DELETE_APK] ?: true,
                parallelDownloadsLimit = (prefs[Keys.PARALLEL_LIMIT] ?: 2).coerceIn(1, 4),

                installMethod = prefs[Keys.INSTALL_METHOD]?.let {
                    runCatching { InstallMethod.valueOf(it) }.getOrNull()
                } ?: InstallMethod.STANDARD,
                preferredAbi = prefs[Keys.PREFERRED_ABI] ?: "auto",
                allowBetaAlphaVersions = prefs[Keys.ALLOW_BETA] ?: false,
                allowDowngradeVersions = prefs[Keys.ALLOW_DOWNGRADE] ?: false,

                updateCheckInterval = prefs[Keys.UPDATE_INTERVAL]?.let {
                    runCatching { UpdateCheckInterval.valueOf(it) }.getOrNull()
                } ?: UpdateCheckInterval.DAILY,
                notifyOnUpdates = prefs[Keys.NOTIFY_UPDATES] ?: true,
                autoUpdateWifiCharging = prefs[Keys.AUTO_UPDATE] ?: false,

                activeSource = prefs[Keys.ACTIVE_SOURCE]?.let {
                    runCatching { SourceProviderType.valueOf(it) }.getOrNull()
                } ?: SourceProviderType.APKMIRROR,
                customSourceUrl = prefs[Keys.CUSTOM_SOURCE_URL] ?: "https://www.apkmirror.com",

                verifyApkSignature = prefs[Keys.VERIFY_SIGNATURE] ?: true,
                analyticsDisabled = true
            )
        }

    suspend fun acceptOnboarding() {
        context.mirrorStoreDataStore.edit { it[Keys.ONBOARDING_ACCEPTED] = true }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.mirrorStoreDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.mirrorStoreDataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setAccentPreset(preset: AccentPreset) {
        context.mirrorStoreDataStore.edit { it[Keys.ACCENT_PRESET] = preset.name }
    }

    suspend fun setAmoledBlack(enabled: Boolean) {
        context.mirrorStoreDataStore.edit { it[Keys.AMOLED_BLACK] = enabled }
    }

    suspend fun setLanguageTag(tag: String) {
        context.mirrorStoreDataStore.edit { it[Keys.APP_LANGUAGE] = tag }
    }

    suspend fun setWifiOnly(enabled: Boolean) {
        context.mirrorStoreDataStore.edit { it[Keys.WIFI_ONLY] = enabled }
    }

    suspend fun setDownloadDirectory(option: DownloadDirectoryOption) {
        context.mirrorStoreDataStore.edit { it[Keys.DOWNLOAD_DIR] = option.name }
    }

    suspend fun setAutoDeleteApk(enabled: Boolean) {
        context.mirrorStoreDataStore.edit { it[Keys.AUTO_DELETE_APK] = enabled }
    }

    suspend fun setParallelDownloadsLimit(limit: Int) {
        context.mirrorStoreDataStore.edit { it[Keys.PARALLEL_LIMIT] = limit.coerceIn(1, 4) }
    }

    suspend fun setInstallMethod(method: InstallMethod) {
        context.mirrorStoreDataStore.edit { it[Keys.INSTALL_METHOD] = method.name }
    }

    suspend fun setPreferredAbi(abi: String) {
        context.mirrorStoreDataStore.edit { it[Keys.PREFERRED_ABI] = abi }
    }

    suspend fun setAllowBetaAlpha(enabled: Boolean) {
        context.mirrorStoreDataStore.edit { it[Keys.ALLOW_BETA] = enabled }
    }

    suspend fun setAllowDowngrade(enabled: Boolean) {
        context.mirrorStoreDataStore.edit { it[Keys.ALLOW_DOWNGRADE] = enabled }
    }

    suspend fun setUpdateCheckInterval(interval: UpdateCheckInterval) {
        context.mirrorStoreDataStore.edit { it[Keys.UPDATE_INTERVAL] = interval.name }
    }

    suspend fun setNotifyOnUpdates(enabled: Boolean) {
        context.mirrorStoreDataStore.edit { it[Keys.NOTIFY_UPDATES] = enabled }
    }

    suspend fun setAutoUpdateWifiCharging(enabled: Boolean) {
        context.mirrorStoreDataStore.edit { it[Keys.AUTO_UPDATE] = enabled }
    }

    suspend fun setActiveSource(source: SourceProviderType) {
        context.mirrorStoreDataStore.edit { it[Keys.ACTIVE_SOURCE] = source.name }
    }

    suspend fun setCustomSourceUrl(url: String) {
        context.mirrorStoreDataStore.edit { it[Keys.CUSTOM_SOURCE_URL] = url.trim() }
    }

    suspend fun setVerifyApkSignature(enabled: Boolean) {
        context.mirrorStoreDataStore.edit { it[Keys.VERIFY_SIGNATURE] = enabled }
    }
}
