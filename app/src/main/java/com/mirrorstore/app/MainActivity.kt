package com.mirrorstore.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.mirrorstore.app.core.util.AndroidVersionCompat
import com.mirrorstore.app.data.preferences.SettingsDataStore
import com.mirrorstore.app.download.UpdateScheduler
import com.mirrorstore.app.domain.model.PackageType
import com.mirrorstore.app.domain.model.UserPreferences
import com.mirrorstore.app.installer.MirrorPackageInstaller
import com.mirrorstore.app.ui.navigation.MirrorStoreAppShell
import com.mirrorstore.app.ui.screens.onboarding.OnboardingScreen
import com.mirrorstore.app.ui.theme.MirrorStoreTheme
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(
    private val settingsDataStore: SettingsDataStore,
    private val updateScheduler: UpdateScheduler,
    private val packageInstaller: MirrorPackageInstaller
) : ViewModel() {

    val preferences: StateFlow<UserPreferences?> = settingsDataStore.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun acceptOnboarding() {
        viewModelScope.launch {
            settingsDataStore.acceptOnboarding()
            val current = preferences.value ?: UserPreferences()
            updateScheduler.applySchedule(
                current.updateCheckInterval,
                current.autoUpdateWifiCharging
            )
        }
    }

    /**
     * Automatically stages and installs a `content://` APK / APKM / XAPK URI handed off by
     * an Android Custom Tab (`androidx.browser`) or system file view intent.
     */
    fun installExternalPackageUri(context: android.content.Context, uri: android.net.Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val stagingDir = File(context.cacheDir, "apks/incoming").apply { mkdirs() }
            val pathSegment = uri.lastPathSegment?.lowercase().orEmpty()
            val pkgType = when {
                pathSegment.endsWith(".apkm") -> PackageType.APKM
                pathSegment.endsWith(".xapk") -> PackageType.XAPK
                else -> PackageType.APK
            }
            val stagedFile = File(stagingDir, "external_${System.currentTimeMillis()}.${pkgType.name.lowercase()}")
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(stagedFile).use { output ->
                        input.copyTo(output)
                    }
                }
                if (stagedFile.exists() && stagedFile.length() > 0L) {
                    packageInstaller.installPackage(
                        archiveFile = stagedFile,
                        packageName = "external.package",
                        versionName = "Imported",
                        packageType = pkgType
                    )
                }
            }
        }
    }
}

/**
 * Single-activity Jetpack Compose host extending [AppCompatActivity] (for per-app language
 * support on Android 8–12 alongside native `LocaleManager` on Android 13+).
 *
 * Calls `enableEdgeToEdge()` for seamless edge-to-edge rendering on Android 8 through Android 16.
 */
@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val deepLinkUrl = extractApkMirrorDeepLink(intent)

        setContent {
            val mainViewModel: MainViewModel = hiltViewModel()
            val prefsState by mainViewModel.preferences.collectAsStateWithLifecycle()
            val windowSizeClass = calculateWindowSizeClass(this)

            val notificationPermLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission(),
                onResult = {}
            )

            // Wait until DataStore emits initial snapshot to avoid theme flash
            val prefs = prefsState ?: return@setContent

            MirrorStoreTheme(
                themeMode = prefs.themeMode,
                dynamicColor = prefs.dynamicColorEnabled,
                accentPreset = prefs.accentPreset,
                amoledBlack = prefs.amoledBlackEnabled
            ) {
                if (!prefs.onboardingAccepted) {
                    OnboardingScreen(
                        onAcceptDisclaimer = {
                            mainViewModel.acceptOnboarding()
                            // Android 13+ (API 33+): Request POST_NOTIFICATIONS after onboarding
                            if (AndroidVersionCompat.isAndroid13OrAbove) {
                                val granted = ContextCompat.checkSelfPermission(
                                    this@MainActivity,
                                    Manifest.permission.POST_NOTIFICATIONS
                                ) == PackageManager.PERMISSION_GRANTED
                                if (!granted) {
                                    notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            }
                        }
                    )
                } else {
                    LaunchedEffect(Unit) {
                        if (AndroidVersionCompat.isAndroid13OrAbove) {
                            val granted = ContextCompat.checkSelfPermission(
                                this@MainActivity,
                                Manifest.permission.POST_NOTIFICATIONS
                            ) == PackageManager.PERMISSION_GRANTED
                            if (!granted && prefs.notifyOnUpdates) {
                                notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }
                    }

                    LaunchedEffect(intent?.data) {
                        val incomingUri = intent?.data
                        if (intent?.action == Intent.ACTION_VIEW && incomingUri?.scheme == "content") {
                            mainViewModel.installExternalPackageUri(this@MainActivity, incomingUri)
                        }
                    }

                    MirrorStoreAppShell(
                        widthSizeClass = windowSizeClass.widthSizeClass,
                        initialDeepLinkUrl = deepLinkUrl
                    )
                }
            }
        }
    }

    private fun extractApkMirrorDeepLink(intent: Intent?): String? {
        if (intent?.action != Intent.ACTION_VIEW) return null
        val data = intent.data ?: return null
        return if (data.host?.contains("apkmirror.com", ignoreCase = true) == true) {
            data.toString()
        } else {
            null
        }
    }
}
