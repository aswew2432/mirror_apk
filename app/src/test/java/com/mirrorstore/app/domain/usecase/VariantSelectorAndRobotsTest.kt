package com.mirrorstore.app.domain.usecase

import com.mirrorstore.app.core.network.RobotsTxtPolicy
import com.mirrorstore.app.core.util.DeviceSpec
import com.mirrorstore.app.domain.model.ApkVariant
import com.mirrorstore.app.domain.model.PackageType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VariantSelectorAndRobotsTest {

    private val selector = VariantSelector()

    private val pixelAndroid16Spec = DeviceSpec(
        supportedAbis = listOf("arm64-v8a", "armeabi-v7a"),
        sdkInt = 36,
        androidRelease = "16",
        densityDpi = 480
    )

    @Test
    fun `selectBestVariant prefers primary arm64-v8a ABI over armeabi-v7a and rejects x86_64`() {
        val variants = listOf(
            ApkVariant(
                variantId = "x86",
                versionName = "1.0",
                versionCode = 10,
                packageType = PackageType.APK,
                architecture = "x86_64",
                minAndroidLabel = "Android 8.0+",
                minSdkInt = 26,
                dpiLabel = "nodpi",
                sizeLabel = "50 MB",
                sizeBytes = 50_000_000L,
                variantPageUrl = "https://example.com/x86"
            ),
            ApkVariant(
                variantId = "v7a",
                versionName = "1.0",
                versionCode = 10,
                packageType = PackageType.APK,
                architecture = "armeabi-v7a",
                minAndroidLabel = "Android 8.0+",
                minSdkInt = 26,
                dpiLabel = "nodpi",
                sizeLabel = "42 MB",
                sizeBytes = 42_000_000L,
                variantPageUrl = "https://example.com/v7a"
            ),
            ApkVariant(
                variantId = "v8a",
                versionName = "1.0",
                versionCode = 10,
                packageType = PackageType.APK,
                architecture = "arm64-v8a",
                minAndroidLabel = "Android 12+",
                minSdkInt = 31,
                dpiLabel = "480dpi",
                sizeLabel = "46 MB",
                sizeBytes = 46_000_000L,
                variantPageUrl = "https://example.com/v8a"
            )
        )

        val chosen = selector.selectBestVariant(variants, pixelAndroid16Spec)
        assertNotNull(chosen)
        assertEquals("v8a", chosen?.variantId)

        val ranked = selector.rankVariants(variants, pixelAndroid16Spec)
        val x86Scored = ranked.first { it.variant.variantId == "x86" }
        assertFalse(x86Scored.isCompatible)
    }

    @Test
    fun `selectBestVariant rejects variants requiring newer SDK than device`() {
        val oreoDevice = DeviceSpec(
            supportedAbis = listOf("arm64-v8a"),
            sdkInt = 26,
            androidRelease = "8.0",
            densityDpi = 320
        )
        val android14OnlyVariant = ApkVariant(
            variantId = "api34",
            versionName = "2.0",
            versionCode = 20,
            packageType = PackageType.APKM,
            architecture = "arm64-v8a",
            minAndroidLabel = "Android 14+",
            minSdkInt = 34,
            dpiLabel = "nodpi",
            sizeLabel = "30 MB",
            sizeBytes = 30_000_000L,
            variantPageUrl = "https://example.com/api34"
        )

        assertNull(selector.selectBestVariant(listOf(android14OnlyVariant), oreoDevice))
    }

    @Test
    fun `RobotsTxtPolicy respects Disallow, Allow override, and Crawl-delay`() {
        val raw = """
            User-agent: *
            Disallow: /wp-admin/
            Allow: /wp-admin/admin-ajax.php
            Crawl-delay: 2
        """.trimIndent()

        val policy = RobotsTxtPolicy.parse(raw)
        assertFalse(policy.isAllowed("/wp-admin/edit.php"))
        assertTrue(policy.isAllowed("/wp-admin/admin-ajax.php"))
        assertTrue(policy.isAllowed("/apk/mozilla/firefox/"))
        assertEquals(2_000L, policy.crawlDelayMs)
    }
}
