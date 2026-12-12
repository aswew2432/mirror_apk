package com.mirrorstore.app.domain.model

/**
 * User-configurable settings persisted via Jetpack DataStore Preferences.
 */
enum class ThemeMode(val label: String) {
    SYSTEM("System default"),
    LIGHT("Light"),
    DARK("Dark")
}

enum class AccentPreset(val label: String, val seedColorHex: Long) {
    PLAY_BLUE("Play Sapphire Blue", 0xFF0B57D0),
    EMERALD("Play Emerald", 0xFF006D43),
    VIOLET("Iris Violet", 0xFF6750A4),
    CORAL("Sunset Coral", 0xFF9C4146),
    AMBER("Warm Amber", 0xFF7A5900)
}

enum class InstallMethod(val label: String, val description: String) {
    STANDARD(
        "Standard PackageInstaller",
        "Official Android Session API with Android 12+ unattended update support"
    ),
    SHIZUKU(
        "Shizuku (Silent)",
        "Privileged ADB/wireless debugging silent installation via Shizuku"
    ),
    ROOT(
        "Root (su pm install)",
        "Silent superuser installation on rooted devices"
    )
}

enum class UpdateCheckInterval(val label: String, val hours: Long) {
    MANUAL("Manual only", 0L),
    EVERY_6_HOURS("Every 6 hours", 6L),
    EVERY_12_HOURS("Every 12 hours", 12L),
    DAILY("Daily (24 hours)", 24L),
    WEEKLY("Weekly", 168L)
}

enum class DownloadDirectoryOption(val label: String) {
    APP_PRIVATE("App-private storage (Recommended)"),
    SCOPED_EXTERNAL("Android/data Downloads folder")
}

enum class SourceProviderType(val label: String) {
    APKMIRROR("APKMirror (WebView Session + Auto Download)"),
    FDROID("F-Droid Official API (100% Direct Auto-Download)"),
    CUSTOM("Custom Mirror / Pluggable Source URL")
}

data class UserPreferences(
    // Onboarding
    val onboardingAccepted: Boolean = false,

    // Appearance
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColorEnabled: Boolean = true,
    val accentPreset: AccentPreset = AccentPreset.PLAY_BLUE,
    val amoledBlackEnabled: Boolean = false,
    val appLanguageTag: String = "system",

    // Downloads
    val wifiOnlyDownloads: Boolean = false,
    val downloadDirectory: DownloadDirectoryOption = DownloadDirectoryOption.APP_PRIVATE,
    val autoDeleteApkAfterInstall: Boolean = true,
    val parallelDownloadsLimit: Int = 2,

    // Installer
    val installMethod: InstallMethod = InstallMethod.STANDARD,
    val preferredAbi: String = "auto", // "auto", "arm64-v8a", "armeabi-v7a", "x86_64"
    val allowBetaAlphaVersions: Boolean = false,
    val allowDowngradeVersions: Boolean = false,

    // Updates
    val updateCheckInterval: UpdateCheckInterval = UpdateCheckInterval.DAILY,
    val notifyOnUpdates: Boolean = true,
    val autoUpdateWifiCharging: Boolean = false,

    // Source
    val activeSource: SourceProviderType = SourceProviderType.APKMIRROR,
    val customSourceUrl: String = "https://www.apkmirror.com",

    // Privacy & Security
    val verifyApkSignature: Boolean = true,
    val analyticsDisabled: Boolean = true // Always true by design — zero telemetry
)
