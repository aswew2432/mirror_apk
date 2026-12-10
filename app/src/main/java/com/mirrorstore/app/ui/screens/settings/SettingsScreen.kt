package com.mirrorstore.app.ui.screens.settings

import android.content.Intent
import android.net.Uri
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.mirrorstore.app.BuildConfig
import com.mirrorstore.app.R
import com.mirrorstore.app.data.preferences.SettingsDataStore
import com.mirrorstore.app.data.repository.StoreUserDataRepository
import com.mirrorstore.app.download.UpdateScheduler
import com.mirrorstore.app.domain.model.AccentPreset
import com.mirrorstore.app.domain.model.DownloadDirectoryOption
import com.mirrorstore.app.domain.model.InstallMethod
import com.mirrorstore.app.domain.model.SourceProviderType
import com.mirrorstore.app.domain.model.ThemeMode
import com.mirrorstore.app.domain.model.UpdateCheckInterval
import com.mirrorstore.app.domain.model.UserPreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsDataStore: SettingsDataStore,
    private val userDataRepository: StoreUserDataRepository,
    private val updateScheduler: UpdateScheduler
) : ViewModel() {

    val preferences: StateFlow<UserPreferences> = settingsDataStore.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserPreferences())

    private val _cacheSizeLabel = MutableStateFlow("Calculating…")
    val cacheSizeLabel: StateFlow<String> = _cacheSizeLabel.asStateFlow()

    fun refreshCacheSize() {
        viewModelScope.launch {
            val bytes = userDataRepository.estimateTotalCacheBytes()
            val mb = bytes.toDouble() / (1024.0 * 1024.0)
            _cacheSizeLabel.value = String.format(Locale.US, "%.2f MB", mb)
        }
    }

    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch {
        settingsDataStore.setThemeMode(mode)
    }

    fun setDynamicColor(enabled: Boolean) = viewModelScope.launch {
        settingsDataStore.setDynamicColor(enabled)
    }

    fun setAccentPreset(preset: AccentPreset) = viewModelScope.launch {
        settingsDataStore.setAccentPreset(preset)
    }

    fun setAmoledBlack(enabled: Boolean) = viewModelScope.launch {
        settingsDataStore.setAmoledBlack(enabled)
    }

    fun setLanguage(tag: String) = viewModelScope.launch {
        settingsDataStore.setLanguageTag(tag)
        val localeList = if (tag == "system") {
            LocaleListCompat.getEmptyLocaleList()
        } else {
            LocaleListCompat.forLanguageTags(tag)
        }
        AppCompatDelegate.setApplicationLocales(localeList)
    }

    fun setWifiOnly(enabled: Boolean) = viewModelScope.launch {
        settingsDataStore.setWifiOnly(enabled)
    }

    fun setDownloadDirectory(option: DownloadDirectoryOption) = viewModelScope.launch {
        settingsDataStore.setDownloadDirectory(option)
    }

    fun setAutoDeleteApk(enabled: Boolean) = viewModelScope.launch {
        settingsDataStore.setAutoDeleteApk(enabled)
    }

    fun setParallelDownloadsLimit(limit: Int) = viewModelScope.launch {
        settingsDataStore.setParallelDownloadsLimit(limit)
    }

    fun setInstallMethod(method: InstallMethod) = viewModelScope.launch {
        settingsDataStore.setInstallMethod(method)
    }

    fun setPreferredAbi(abi: String) = viewModelScope.launch {
        settingsDataStore.setPreferredAbi(abi)
    }

    fun setAllowBetaAlpha(enabled: Boolean) = viewModelScope.launch {
        settingsDataStore.setAllowBetaAlpha(enabled)
    }

    fun setAllowDowngrade(enabled: Boolean) = viewModelScope.launch {
        settingsDataStore.setAllowDowngrade(enabled)
    }

    fun setUpdateInterval(interval: UpdateCheckInterval) = viewModelScope.launch {
        settingsDataStore.setUpdateCheckInterval(interval)
        updateScheduler.applySchedule(interval, preferences.value.autoUpdateWifiCharging)
    }

    fun setNotifyOnUpdates(enabled: Boolean) = viewModelScope.launch {
        settingsDataStore.setNotifyOnUpdates(enabled)
    }

    fun setAutoUpdateWifiCharging(enabled: Boolean) = viewModelScope.launch {
        settingsDataStore.setAutoUpdateWifiCharging(enabled)
        updateScheduler.applySchedule(preferences.value.updateCheckInterval, enabled)
    }

    fun setActiveSource(source: SourceProviderType) = viewModelScope.launch {
        settingsDataStore.setActiveSource(source)
    }

    fun setCustomSourceUrl(url: String) = viewModelScope.launch {
        settingsDataStore.setCustomSourceUrl(url)
    }

    fun clearCache() = viewModelScope.launch {
        userDataRepository.clearAllCaches()
        refreshCacheSize()
    }

    fun setVerifySignature(enabled: Boolean) = viewModelScope.launch {
        settingsDataStore.setVerifyApkSignature(enabled)
    }

    fun clearSearchHistory() = viewModelScope.launch {
        userDataRepository.clearSearchHistory()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val cacheLabel by viewModel.cacheSizeLabel.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var showThemeDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showDownloadDirDialog by remember { mutableStateOf(false) }
    var showInstallMethodDialog by remember { mutableStateOf(false) }
    var showAbiDialog by remember { mutableStateOf(false) }
    var showIntervalDialog by remember { mutableStateOf(false) }
    var showCustomSourceDialog by remember { mutableStateOf(false) }
    var showLicensesDialog by remember { mutableStateOf(false) }
    var showDisclaimerDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.refreshCacheSize()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // 1. APPEARANCE
            item {
                PreferenceGroupCard(title = stringResource(R.string.settings_group_appearance)) {
                    ClickablePrefRow(
                        title = "Theme",
                        subtitle = prefs.themeMode.label,
                        onClick = { showThemeDialog = true }
                    )
                    HorizontalDivider()
                    SwitchPrefRow(
                        title = "Material You dynamic color",
                        subtitle = "Use wallpaper palette on Android 12+",
                        checked = prefs.dynamicColorEnabled,
                        onCheckedChange = viewModel::setDynamicColor
                    )
                    HorizontalDivider()
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Accent color palette", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Applied on Android 8–11 or when dynamic color is off",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            AccentPreset.entries.forEach { preset ->
                                val selected = prefs.accentPreset == preset
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(Color(preset.seedColorHex))
                                        .border(
                                            width = if (selected) 3.dp else 0.dp,
                                            color = if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                            shape = CircleShape
                                        )
                                        .clickable(role = Role.Button) {
                                            viewModel.setAccentPreset(preset)
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Outlined.Check,
                                            contentDescription = preset.label,
                                            tint = Color.White
                                        )
                                    }
                                }
                            }
                        }
                    }
                    HorizontalDivider()
                    SwitchPrefRow(
                        title = "AMOLED pure black",
                        subtitle = "Use true #000000 surfaces in Dark theme",
                        checked = prefs.amoledBlackEnabled,
                        onCheckedChange = viewModel::setAmoledBlack
                    )
                    HorizontalDivider()
                    ClickablePrefRow(
                        title = "App language",
                        subtitle = languageLabel(prefs.appLanguageTag),
                        onClick = { showLanguageDialog = true }
                    )
                }
            }

            // 2. DOWNLOADS
            item {
                PreferenceGroupCard(title = stringResource(R.string.settings_group_downloads)) {
                    SwitchPrefRow(
                        title = "Download over Wi-Fi only",
                        subtitle = "Require unmetered network for APK downloads",
                        checked = prefs.wifiOnlyDownloads,
                        onCheckedChange = viewModel::setWifiOnly
                    )
                    HorizontalDivider()
                    ClickablePrefRow(
                        title = "Download location",
                        subtitle = prefs.downloadDirectory.label,
                        onClick = { showDownloadDirDialog = true }
                    )
                    HorizontalDivider()
                    SwitchPrefRow(
                        title = "Auto-delete APK after install",
                        subtitle = "Reclaim storage automatically once session commits",
                        checked = prefs.autoDeleteApkAfterInstall,
                        onCheckedChange = viewModel::setAutoDeleteApk
                    )
                    HorizontalDivider()
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Parallel downloads limit: ${prefs.parallelDownloadsLimit}",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Slider(
                            value = prefs.parallelDownloadsLimit.toFloat(),
                            onValueChange = { viewModel.setParallelDownloadsLimit(it.toInt()) },
                            valueRange = 1f..4f,
                            steps = 2
                        )
                    }
                }
            }

            // 3. INSTALLER
            item {
                PreferenceGroupCard(title = stringResource(R.string.settings_group_installer)) {
                    ClickablePrefRow(
                        title = "Install method",
                        subtitle = prefs.installMethod.label,
                        onClick = { showInstallMethodDialog = true }
                    )
                    HorizontalDivider()
                    ClickablePrefRow(
                        title = "Preferred CPU ABI",
                        subtitle = if (prefs.preferredAbi == "auto") "Automatic (Device default)" else prefs.preferredAbi,
                        onClick = { showAbiDialog = true }
                    )
                    HorizontalDivider()
                    SwitchPrefRow(
                        title = "Allow beta & alpha versions",
                        subtitle = "Include pre-release builds in version lists & update checks",
                        checked = prefs.allowBetaAlphaVersions,
                        onCheckedChange = viewModel::setAllowBetaAlpha
                    )
                    HorizontalDivider()
                    SwitchPrefRow(
                        title = "Allow older versions (downgrade)",
                        subtitle = "Permit installing lower versionCode packages when supported",
                        checked = prefs.allowDowngradeVersions,
                        onCheckedChange = viewModel::setAllowDowngrade
                    )
                }
            }

            // 4. UPDATES
            item {
                PreferenceGroupCard(title = stringResource(R.string.settings_group_updates)) {
                    ClickablePrefRow(
                        title = "Background update check interval",
                        subtitle = prefs.updateCheckInterval.label,
                        onClick = { showIntervalDialog = true }
                    )
                    HorizontalDivider()
                    SwitchPrefRow(
                        title = "Notify when updates are available",
                        subtitle = "Post system notification (Android 13+ permission aware)",
                        checked = prefs.notifyOnUpdates,
                        onCheckedChange = viewModel::setNotifyOnUpdates
                    )
                    HorizontalDivider()
                    SwitchPrefRow(
                        title = "Auto-update on Wi-Fi + charging",
                        subtitle = "Silently update owned apps on Android 12+ while idle",
                        checked = prefs.autoUpdateWifiCharging,
                        onCheckedChange = viewModel::setAutoUpdateWifiCharging
                    )
                }
            }

            // 5. SOURCE & CACHE
            item {
                PreferenceGroupCard(title = stringResource(R.string.settings_group_source)) {
                    ClickablePrefRow(
                        title = "Repository source",
                        subtitle = when (prefs.activeSource) {
                            SourceProviderType.APKMIRROR -> SourceProviderType.APKMIRROR.label
                            SourceProviderType.FDROID -> SourceProviderType.FDROID.label
                            SourceProviderType.CUSTOM -> "Custom: ${prefs.customSourceUrl}"
                        },
                        onClick = { showCustomSourceDialog = true }
                    )
                    HorizontalDivider()
                    ClickablePrefRow(
                        title = "Clear Room & OkHttp cache",
                        subtitle = "Current cache footprint: $cacheLabel",
                        onClick = viewModel::clearCache
                    )
                }
            }

            // 6. PRIVACY & SECURITY
            item {
                PreferenceGroupCard(title = stringResource(R.string.settings_group_privacy)) {
                    SwitchPrefRow(
                        title = "Verify APK signature & SHA-256",
                        subtitle = "Warn before installing if signing certificate differs from installed app",
                        checked = prefs.verifyApkSignature,
                        onCheckedChange = viewModel::setVerifySignature
                    )
                    HorizontalDivider()
                    ClickablePrefRow(
                        title = "Zero analytics & telemetry",
                        subtitle = "MirrorStore includes no analytics SDKs, trackers, or ad identifiers",
                        onClick = {}
                    )
                    HorizontalDivider()
                    ClickablePrefRow(
                        title = "Clear search history",
                        subtitle = "Remove all locally saved search queries",
                        onClick = viewModel::clearSearchHistory
                    )
                }
            }

            // 7. ABOUT
            item {
                PreferenceGroupCard(title = stringResource(R.string.settings_group_about)) {
                    ClickablePrefRow(
                        title = "MirrorStore version",
                        subtitle = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) • minSdk 26 / targetSdk 36",
                        onClick = {}
                    )
                    HorizontalDivider()
                    ClickablePrefRow(
                        title = "Open-source licenses",
                        subtitle = "Jetpack Compose, Hilt, Room, OkHttp, Jsoup, Coil, Shizuku",
                        onClick = { showLicensesDialog = true }
                    )
                    HorizontalDivider()
                    ClickablePrefRow(
                        title = "Third-party disclaimer",
                        subtitle = "Independent client — review content & verification notice",
                        onClick = { showDisclaimerDialog = true }
                    )
                    HorizontalDivider()
                    ClickablePrefRow(
                        title = "GitHub repository",
                        subtitle = "https://github.com/aswew2432/mirror_apk",
                        onClick = {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/aswew2432/mirror_apk"))
                            )
                        }
                    )
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    // ---- Selection Dialogs ----

    if (showThemeDialog) {
        SingleChoiceDialog(
            title = "Choose theme",
            options = ThemeMode.entries,
            selected = prefs.themeMode,
            labelOf = { it.label },
            onSelect = {
                viewModel.setThemeMode(it)
                showThemeDialog = false
            },
            onDismiss = { showThemeDialog = false }
        )
    }

    if (showLanguageDialog) {
        val langs = listOf("system", "en", "ar", "de", "es", "fr", "ja")
        SingleChoiceDialog(
            title = "App language",
            options = langs,
            selected = prefs.appLanguageTag,
            labelOf = ::languageLabel,
            onSelect = {
                viewModel.setLanguage(it)
                showLanguageDialog = false
            },
            onDismiss = { showLanguageDialog = false }
        )
    }

    if (showDownloadDirDialog) {
        SingleChoiceDialog(
            title = "Download location",
            options = DownloadDirectoryOption.entries,
            selected = prefs.downloadDirectory,
            labelOf = { it.label },
            onSelect = {
                viewModel.setDownloadDirectory(it)
                showDownloadDirDialog = false
            },
            onDismiss = { showDownloadDirDialog = false }
        )
    }

    if (showInstallMethodDialog) {
        SingleChoiceDialog(
            title = "Install method",
            options = InstallMethod.entries,
            selected = prefs.installMethod,
            labelOf = { "${it.label}\n${it.description}" },
            onSelect = {
                viewModel.setInstallMethod(it)
                showInstallMethodDialog = false
            },
            onDismiss = { showInstallMethodDialog = false }
        )
    }

    if (showAbiDialog) {
        val abis = listOf("auto", "arm64-v8a", "armeabi-v7a", "x86_64")
        SingleChoiceDialog(
            title = "Preferred CPU ABI",
            options = abis,
            selected = prefs.preferredAbi,
            labelOf = { if (it == "auto") "Automatic (Device native order)" else it },
            onSelect = {
                viewModel.setPreferredAbi(it)
                showAbiDialog = false
            },
            onDismiss = { showAbiDialog = false }
        )
    }

    if (showIntervalDialog) {
        SingleChoiceDialog(
            title = "Update check interval",
            options = UpdateCheckInterval.entries,
            selected = prefs.updateCheckInterval,
            labelOf = { it.label },
            onSelect = {
                viewModel.setUpdateInterval(it)
                showIntervalDialog = false
            },
            onDismiss = { showIntervalDialog = false }
        )
    }

    if (showCustomSourceDialog) {
        var customUrlDraft by remember(prefs.customSourceUrl) { mutableStateOf(prefs.customSourceUrl) }
        var selectedType by remember(prefs.activeSource) { mutableStateOf(prefs.activeSource) }

        AlertDialog(
            onDismissRequest = { showCustomSourceDialog = false },
            title = { Text("Configure Package Source") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SourceProviderType.entries.forEach { src ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedType = src }
                        ) {
                            RadioButton(
                                selected = selectedType == src,
                                onClick = { selectedType = src }
                            )
                            Text(src.label)
                        }
                    }
                    if (selectedType == SourceProviderType.CUSTOM) {
                        OutlinedTextField(
                            value = customUrlDraft,
                            onValueChange = { customUrlDraft = it },
                            label = { Text("Custom Mirror HTTPS URL") },
                            singleLine = true
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.setActiveSource(selectedType)
                        viewModel.setCustomSourceUrl(customUrlDraft)
                        showCustomSourceDialog = false
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCustomSourceDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showLicensesDialog) {
        AlertDialog(
            onDismissRequest = { showLicensesDialog = false },
            title = { Text("Open Source Licenses") },
            text = {
                Text(
                    "• AndroidX Jetpack Compose, Material 3, Room, WorkManager, DataStore, Lifecycle (Apache 2.0)\n" +
                        "• Dagger Hilt & Kotlin Coroutines / Serialization (Apache 2.0)\n" +
                        "• Square OkHttp & Retrofit (Apache 2.0)\n" +
                        "• Jsoup HTML Parser — Jonathan Hedley (MIT License)\n" +
                        "• Coil Compose Image Loader (Apache 2.0)\n" +
                        "• RikkaApps Shizuku API (Apache 2.0)"
                )
            },
            confirmButton = {
                TextButton(onClick = { showLicensesDialog = false }) { Text("Close") }
            }
        )
    }

    if (showDisclaimerDialog) {
        AlertDialog(
            onDismissRequest = { showDisclaimerDialog = false },
            title = { Text(stringResource(R.string.onboarding_disclaimer_title)) },
            text = { Text(stringResource(R.string.onboarding_disclaimer_body)) },
            confirmButton = {
                TextButton(onClick = { showDisclaimerDialog = false }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun PreferenceGroupCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Column {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 8.dp, bottom = 8.dp)
        )
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(content = content)
        }
    }
}

@Composable
private fun ClickablePrefRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 64.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text(text = title, style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SwitchPrefRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 68.dp)
            .clickable(role = Role.Switch) { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun <T> SingleChoiceDialog(
    title: String,
    options: List<T>,
    selected: T,
    labelOf: (T) -> String,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                options.forEach { option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .clickable { onSelect(option) }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = option == selected,
                            onClick = { onSelect(option) }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = labelOf(option), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

private fun languageLabel(tag: String): String = when (tag) {
    "en" -> "English"
    "ar" -> "العربية (Arabic)"
    "de" -> "Deutsch (German)"
    "es" -> "Español (Spanish)"
    "fr" -> "Français (French)"
    "ja" -> "日本語 (Japanese)"
    else -> "System default"
}
