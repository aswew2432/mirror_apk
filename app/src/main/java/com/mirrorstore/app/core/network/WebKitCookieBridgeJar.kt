package com.mirrorstore.app.core.network

import android.webkit.CookieManager
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl

/**
 * Bridges Android's `android.webkit.CookieManager` with OkHttp's [CookieJar].
 *
 * When a user completes an interactive security/verification check inside MirrorStore's
 * visible in-app `WebView` or browser handoff, the resulting session cookies for that origin
 * are stored by Android's `CookieManager` and automatically sent on subsequent background
 * `ApkDownloadWorker` file transfers — without any bot spoofing or evasion tricks.
 */
class WebKitCookieBridgeJar : CookieJar {

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        val manager = safeCookieManager() ?: return
        val origin = url.toString()
        for (cookie in cookies) {
            manager.setCookie(origin, cookie.toString())
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val manager = safeCookieManager() ?: return emptyList()
        val rawCookieHeader = manager.getCookie(url.toString()) ?: return emptyList()
        if (rawCookieHeader.isBlank()) return emptyList()

        return rawCookieHeader.split(";")
            .mapNotNull { pair ->
                val trimmed = pair.trim()
                val eqIdx = trimmed.indexOf('=')
                if (eqIdx <= 0) return@mapNotNull null
                val name = trimmed.substring(0, eqIdx).trim()
                val value = trimmed.substring(eqIdx + 1).trim()
                runCatching {
                    Cookie.Builder()
                        .domain(url.host)
                        .path("/")
                        .name(name)
                        .value(value)
                        .build()
                }.getOrNull()
            }
    }

    private fun safeCookieManager(): CookieManager? {
        return runCatching {
            CookieManager.getInstance().apply { setAcceptCookie(true) }
        }.getOrNull()
    }
}

/**
 * Thrown when an upstream host responds with an interactive verification page (HTTP 403/503)
 * so the UI can cleanly open the visible in-app `WebView` or Custom Tab and then auto-download
 * the APK via `DownloadListener` into `PackageInstaller.Session`.
 */
class InteractiveVerificationRequiredException(
    val verificationUrl: String,
    message: String = "Interactive page verification required before direct download."
) : java.io.IOException(message)
