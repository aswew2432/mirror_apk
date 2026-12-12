package com.mirrorstore.app.core.util

import android.os.Build
import androidx.annotation.ChecksSdkIntAtLeast

/**
 * Centralized Android API-level capability checks across Android 8.0 (API 26) -> Android 16 (API 36).
 *
 * Every platform behavioral difference in MirrorStore routes through these helpers so call sites
 * remain self-documenting and unit-testable.
 */
object AndroidVersionCompat {

    /** Android 9.0 Pie (API 28): PackageInfo.signingInfo & longVersionCode introduced. */
    @get:ChecksSdkIntAtLeast(api = Build.VERSION_CODES.P)
    val hasSigningInfo: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P

    /** Android 10 (API 29): Scoped storage enforced; legacy external storage deprecated. */
    @get:ChecksSdkIntAtLeast(api = Build.VERSION_CODES.Q)
    val hasScopedStorage: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

    /**
     * Android 12 (API 31):
     * - Material You dynamic color (`dynamicLightColorScheme` / `dynamicDarkColorScheme`)
     * - `PackageInstaller.SessionParams.setRequireUserAction(USER_ACTION_NOT_REQUIRED)` for silent self-updates
     * - Explicit PendingIntent mutability flags (`FLAG_MUTABLE` / `FLAG_IMMUTABLE`)
     */
    @get:ChecksSdkIntAtLeast(api = Build.VERSION_CODES.S)
    val hasDynamicColorAndUnattendedUpdates: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    /**
     * Android 13 (API 33):
     * - Runtime `POST_NOTIFICATIONS` permission required
     * - Typed `PackageManager.PackageInfoFlags.of(...)` overload
     * - Predictive Back gesture (`enableOnBackInvokedCallback`)
     * - Per-app language preferences via `LocaleManager`
     */
    @get:ChecksSdkIntAtLeast(api = Build.VERSION_CODES.TIRAMISU)
    val isAndroid13OrAbove: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    /**
     * Android 14 (API 34):
     * - Mandatory `ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC` for download foreground workers
     * - `setRequestUpdateOwnership(true)` on `PackageInstaller.SessionParams`
     * - Stricter implicit intent & mutable PendingIntent restrictions
     */
    @get:ChecksSdkIntAtLeast(api = Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    val isAndroid14OrAbove: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE

    /**
     * Android 15 (API 35):
     * - Edge-to-edge enforced by default; `PackageInstaller` archival & stricter downgrade protection
     * - `FOREGROUND_SERVICE_DATA_SYNC` runtime timeout budgets
     */
    @get:ChecksSdkIntAtLeast(api = 35)
    val isAndroid15OrAbove: Boolean
        get() = Build.VERSION.SDK_INT >= 35

    /**
     * Android 16 (API 36 / Baklava):
     * - Adaptive layout enforcement on large screens (orientation/resizability restrictions ignored on >=600dp)
     * - Progress-centric notifications & predictive back system animations
     */
    @get:ChecksSdkIntAtLeast(api = 36)
    val isAndroid16OrAbove: Boolean
        get() = Build.VERSION.SDK_INT >= 36
}
