package com.mirrorstore.app.domain.usecase

import com.mirrorstore.app.core.util.DeviceSpec
import com.mirrorstore.app.domain.model.ApkVariant
import com.mirrorstore.app.domain.model.PackageType
import javax.inject.Inject

/**
 * Selects and scores the optimal [ApkVariant] for a user's device based on:
 * 1. Minimum Android SDK compatibility (`variant.minSdkInt <= deviceSpec.sdkInt`)
 * 2. CPU ABI exact priority (`arm64-v8a` > `armeabi-v7a` > `x86_64` > `universal` / `noarch`)
 * 3. Screen DPI match (`nodpi` or matching density bucket)
 * 4. Package format preference (standalone `APK` slightly preferred when equal, full support for `APKM`/`XAPK` split bundles)
 */
class VariantSelector @Inject constructor() {

    fun selectBestVariant(
        variants: List<ApkVariant>,
        deviceSpec: DeviceSpec
    ): ApkVariant? {
        if (variants.isEmpty()) return null

        return variants
            .filter { variant -> isCompatible(variant, deviceSpec) }
            .maxByOrNull { variant -> scoreVariant(variant, deviceSpec) }
    }

    fun rankVariants(
        variants: List<ApkVariant>,
        deviceSpec: DeviceSpec
    ): List<ScoredVariant> {
        return variants.map { variant ->
            val compatible = isCompatible(variant, deviceSpec)
            val score = if (compatible) scoreVariant(variant, deviceSpec) else -1_000
            ScoredVariant(
                variant = variant,
                isCompatible = compatible,
                score = score,
                reasonBadge = buildBadge(variant, deviceSpec, compatible)
            )
        }.sortedByDescending { it.score }
    }

    fun isCompatible(variant: ApkVariant, deviceSpec: DeviceSpec): Boolean {
        // 1. Check minimum Android SDK
        if (variant.minSdkInt > 0 && variant.minSdkInt > deviceSpec.sdkInt) {
            return false
        }

        // 2. Check CPU ABI compatibility
        val arch = variant.architecture.lowercase().trim()
        if (isUniversalArch(arch)) return true

        val variantAbis = arch.split(",", "+", "/", " ")
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        return variantAbis.any { vAbi ->
            deviceSpec.supportedAbis.any { deviceAbi ->
                deviceAbi.equals(vAbi, ignoreCase = true)
            }
        }
    }

    fun scoreVariant(variant: ApkVariant, deviceSpec: DeviceSpec): Int {
        var score = 0
        val arch = variant.architecture.lowercase().trim()

        // ABI Priority (highest weight: 500 down to 100)
        val matchedAbiIndex = deviceSpec.supportedAbis.indexOfFirst { deviceAbi ->
            arch.contains(deviceAbi.lowercase())
        }
        score += when {
            matchedAbiIndex == 0 -> 500 // Primary ABI (e.g., arm64-v8a)
            matchedAbiIndex == 1 -> 350 // Secondary ABI (e.g., armeabi-v7a on 64-bit)
            matchedAbiIndex > 1 -> 250
            isUniversalArch(arch) -> 300 // Universal / multi-arch
            else -> 0
        }

        // DPI Matching (up to 120 points)
        score += scoreDpi(variant.dpiLabel, deviceSpec.densityDpi)

        // Higher minSdkInt (while still <= deviceSpec.sdkInt) means modern optimizations
        if (variant.minSdkInt in 21..deviceSpec.sdkInt) {
            score += variant.minSdkInt * 2
        }

        // Standalone monolithic APK vs Split Bundle tie-breaker
        score += when (variant.packageType) {
            PackageType.APK -> 25
            PackageType.APKM, PackageType.XAPK, PackageType.SPLIT_BUNDLE -> 15
        }

        return score
    }

    private fun scoreDpi(dpiLabel: String, deviceDpi: Int): Int {
        val normalized = dpiLabel.lowercase().trim()
        if (normalized.contains("nodpi") || normalized.contains("anydpi")) {
            return 100
        }

        // Range format such as "320-640dpi" or "240-480dpi"
        val numbers = Regex("""(\d{3})""").findAll(normalized)
            .mapNotNull { it.groupValues[1].toIntOrNull() }
            .toList()

        if (numbers.size >= 2) {
            val min = numbers.min()
            val max = numbers.max()
            if (deviceDpi in min..max) return 120
        } else if (numbers.size == 1) {
            val target = numbers.first()
            val diff = kotlin.math.abs(target - deviceDpi)
            return when {
                diff == 0 -> 120
                diff <= 80 -> 90
                diff <= 160 -> 60
                else -> 30
            }
        }

        return 50
    }

    private fun isUniversalArch(arch: String): Boolean {
        return arch.isBlank() ||
            arch.contains("universal") ||
            arch.contains("noarch") ||
            arch.contains("any") ||
            arch.contains("all")
    }

    private fun buildBadge(
        variant: ApkVariant,
        deviceSpec: DeviceSpec,
        compatible: Boolean
    ): String {
        if (!compatible) {
            return if (variant.minSdkInt > deviceSpec.sdkInt) {
                "Requires Android ${variant.minAndroidLabel}"
            } else {
                "Incompatible ABI (${variant.architecture})"
            }
        }
        val primary = deviceSpec.primaryAbi
        return if (variant.architecture.contains(primary, ignoreCase = true)) {
            "Recommended for $primary"
        } else if (isUniversalArch(variant.architecture.lowercase())) {
            "Universal compatible"
        } else {
            "Compatible (${variant.architecture})"
        }
    }
}

data class ScoredVariant(
    val variant: ApkVariant,
    val isCompatible: Boolean,
    val score: Int,
    val reasonBadge: String
)
