package com.mirrorstore.app.core.util

import android.content.Context
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Captures the current device's CPU ABIs, SDK version, and screen density DPI
 * so the variant selector picks the optimal APK or APKM split bundle.
 */
data class DeviceSpec(
    val supportedAbis: List<String>,
    val sdkInt: Int,
    val androidRelease: String,
    val densityDpi: Int
) {
    val primaryAbi: String
        get() = supportedAbis.firstOrNull() ?: "arm64-v8a"

    val dpiBucketLabel: String
        get() = when {
            densityDpi >= 640 -> "640dpi"
            densityDpi >= 480 -> "480dpi"
            densityDpi >= 320 -> "320dpi"
            densityDpi >= 240 -> "240dpi"
            else -> "160dpi"
        }
}

interface DeviceSpecProvider {
    fun currentSpec(preferredAbiOverride: String? = null): DeviceSpec
}

@Singleton
class AndroidDeviceSpecProvider @Inject constructor(
    @ApplicationContext private val context: Context
) : DeviceSpecProvider {

    override fun currentSpec(preferredAbiOverride: String?): DeviceSpec {
        val systemAbis = Build.SUPPORTED_ABIS?.toList().orEmpty()
            .ifEmpty { listOf("arm64-v8a", "armeabi-v7a") }

        val orderedAbis = if (!preferredAbiOverride.isNullOrBlank() && preferredAbiOverride != "auto") {
            listOf(preferredAbiOverride) + systemAbis.filterNot { it.equals(preferredAbiOverride, ignoreCase = true) }
        } else {
            systemAbis
        }

        val metrics = context.resources.displayMetrics
        return DeviceSpec(
            supportedAbis = orderedAbis,
            sdkInt = Build.VERSION.SDK_INT,
            androidRelease = Build.VERSION.RELEASE ?: "16",
            densityDpi = metrics.densityDpi
        )
    }
}
