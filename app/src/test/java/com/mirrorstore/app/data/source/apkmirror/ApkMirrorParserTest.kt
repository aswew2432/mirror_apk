package com.mirrorstore.app.data.source.apkmirror

import com.mirrorstore.app.domain.model.PackageType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ApkMirrorParserTest {

    private val parser = ApkMirrorParser()

    private fun readFixture(name: String): String {
        val stream = javaClass.classLoader?.getResourceAsStream("fixtures/$name")
            ?: error("Missing test fixture: $name")
        return stream.bufferedReader().use { it.readText() }
    }

    @Test
    fun `parseAppList extracts app titles, versions, developers, and upgraded icon URLs`() {
        val html = readFixture("apkmirror_app_list.html")
        val apps = parser.parseAppList(html, "https://www.apkmirror.com")

        assertEquals(2, apps.size)

        val firefox = apps[0]
        assertEquals("Firefox Fast & Private Browser", firefox.name)
        assertEquals("136.0.2", firefox.versionName)
        assertEquals("Mozilla", firefox.developer)
        assertEquals("98.4 MB", firefox.sizeLabel)
        assertTrue("Expected upgraded 192x192 icon URL", firefox.iconUrl.contains("w=192&h=192"))

        val signal = apps[1]
        assertEquals("Signal Private Messenger", signal.name)
        assertEquals("7.36.4 beta", signal.versionName)
        assertEquals("Signal Foundation", signal.developer)
    }

    @Test
    fun `parseAppDetail extracts package name, description, changelog, cert SHA-256, and variants`() {
        val html = readFixture("apkmirror_app_detail.html")
        val detail = parser.parseAppDetail(
            html = html,
            pageUrl = "https://www.apkmirror.com/apk/mozilla/firefox/firefox-136-0-2-release/"
        )

        assertEquals("org.mozilla.firefox", detail.packageName)
        assertEquals("Firefox Fast & Private Browser", detail.name)
        assertEquals("Mozilla", detail.developer)
        assertTrue(detail.description.contains("GeckoView"))
        assertTrue(detail.whatsNew.contains("Android 16"))
        assertEquals(
            "a1b2c3d4e5f60718293a4b5c6d7e8f90112233445566778899aabbccddeeff00",
            detail.sha256CertFingerprint
        )
        assertTrue(detail.permissions.contains("android.permission.CAMERA"))
        assertEquals(2, detail.versions.size)

        val variants = detail.versions.first().variants
        assertEquals(3, variants.size)
        assertEquals(PackageType.APK, variants[0].packageType)
        assertEquals("arm64-v8a", variants[0].architecture)
        assertEquals(PackageType.APKM, variants[1].packageType)
    }

    @Test
    fun `rounded display size is not used as an exact verification size`() {
        val variants = parser.parseVersionVariants(
            readFixture("apkmirror_app_detail.html"),
            "https://www.apkmirror.com/apk/mozilla/firefox/"
        )
        assertTrue(variants.isNotEmpty())
        assertTrue(variants.all { it.sizeBytes == 0L })
    }

    @Test
    fun `missing data does not invent app metadata`() {
        val detail = parser.parseAppDetail(
            "<html><div id='masthead'><h1>Example 1.2</h1></div></html>",
            "https://www.apkmirror.com/apk/example/app/"
        )
        assertTrue(detail.permissions.isEmpty())
        assertEquals(0f, detail.rating, 0f)
        assertEquals("Unknown", detail.downloadsLabel)
        assertEquals("No release notes available.", detail.whatsNew)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `challenge page is not parsed as app details`() {
        parser.parseAppDetail("<html><h1>Just a moment</h1></html>", "https://www.apkmirror.com/apk/example/app/")
    }

    @Test
    fun `multi-step download flow resolves intermediate key and final download_php link`() {
        val step1Html = readFixture("apkmirror_download_step1.html")
        val step1 = parser.parseVariantDownloadPage(
            html = step1Html,
            pageUrl = "https://www.apkmirror.com/apk/mozilla/firefox/firefox-136-0-2-arm64-android-apk-download/"
        )

        assertNotNull(step1.intermediateDownloadUrl)
        assertTrue(step1.intermediateDownloadUrl!!.contains("/download/?key=abc123def456"))
        assertEquals(103_179_878L, step1.exactSizeBytes)
        assertEquals("d41d8cd98f00b204e9800998ecf8427e", step1.apkMd5)
        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            step1.apkSha256
        )

        val step2Html = readFixture("apkmirror_download_step2.html")
        val finalUrl = parser.parseFinalDownloadLink(
            html = step2Html,
            pageUrl = step1.intermediateDownloadUrl!!
        )
        assertEquals(
            "https://www.apkmirror.com/wp-content/themes/APKMirror/download.php?id=9876543&key=finalToken999",
            finalUrl
        )
    }
}
