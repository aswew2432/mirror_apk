package com.mirrorstore.app.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

/**
 * Visible interactive in-app `WebView` + `androidx.browser` Custom Tab handoff sheet.
 *
 * How it works legitimately:
 * 1. Displays the real upstream download page to the user so they can view the page and complete
 *    any required human verification transparently.
 * 2. Attaches Android's standard `WebView.setDownloadListener(...)`: the moment the page serves
 *    an APK / APKM / XAPK package (`application/vnd.android.package-archive`, `download.php`,
 *    or `.apk` / `.apkm` / `.xapk` content-disposition), this sheet **automatically captures**
 *    the direct download URL, flushes `CookieManager` cookies to `WebKitCookieBridgeJar`, closes
 *    the sheet, and starts `ApkDownloadWorker` -> `ApkVerifier` -> `PackageInstaller.Session`
 *    automatically without requiring manual file picking!
 */
@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun InteractiveWebDownloadSheet(
    initialUrl: String,
    appName: String,
    onDirectApkCaptured: (directDownloadUrl: String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var loadProgress by remember { mutableFloatStateOf(0.1f) }
    var currentTitleOrUrl by remember { mutableStateOf(initialUrl) }
    var capturedOnce by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = 12.dp)
        ) {
            // Sheet Top Bar with Custom Tab external fallback & Close button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, contentDescription = "Close verification view")
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp)
                ) {
                    Text(
                        text = "Verify & Auto-Download $appName",
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = currentTitleOrUrl,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                TextButton(
                    onClick = { launchCustomTab(context, initialUrl) }
                ) {
                    Icon(Icons.Outlined.OpenInBrowser, contentDescription = null)
                    Text(" Custom Tab")
                }
            }

            if (loadProgress < 1.0f) {
                LinearProgressIndicator(
                    progress = { loadProgress },
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                Spacer(modifier = Modifier.height(4.dp))
            }

            AndroidView(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                factory = { ctx ->
                    WebView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        val cookieManager = CookieManager.getInstance()
                        cookieManager.setAcceptCookie(true)
                        cookieManager.setAcceptThirdPartyCookies(this, true)

                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.loadsImagesAutomatically = true
                        settings.useWideViewPort = true
                        settings.loadWithOverviewMode = true

                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                loadProgress = (newProgress / 100f).coerceIn(0.05f, 1.0f)
                            }
                        }

                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean {
                                val nextUrl = request?.url?.toString() ?: return false
                                currentTitleOrUrl = nextUrl
                                if (!capturedOnce && isDirectPackageBinaryUrl(nextUrl)) {
                                    capturedOnce = true
                                    cookieManager.flush()
                                    onDirectApkCaptured(nextUrl)
                                    return true
                                }
                                return false
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                super.onPageFinished(view, url)
                                if (!url.isNullOrBlank()) {
                                    currentTitleOrUrl = url
                                }
                                cookieManager.flush()
                            }
                        }

                        // Standard Android WebView DownloadListener: fires automatically when the
                        // server sends an attachment / APK binary stream!
                        setDownloadListener { url, _, contentDisposition, mimetype, _ ->
                            if (!capturedOnce && url.isNotBlank()) {
                                val isPackage = isDirectPackageBinaryUrl(url) ||
                                    mimetype.equals("application/vnd.android.package-archive", true) ||
                                    mimetype.equals("application/octet-stream", true) ||
                                    contentDisposition.contains(".apk", ignoreCase = true) ||
                                    contentDisposition.contains(".apkm", ignoreCase = true) ||
                                    contentDisposition.contains(".xapk", ignoreCase = true)

                                if (isPackage) {
                                    capturedOnce = true
                                    cookieManager.flush()
                                    onDirectApkCaptured(url)
                                }
                            }
                        }

                        loadUrl(initialUrl)
                    }
                }
            )
        }
    }
}

private fun isDirectPackageBinaryUrl(url: String): Boolean {
    val clean = url.substringBefore('?').lowercase()
    return url.contains("download.php", ignoreCase = true) ||
        clean.endsWith(".apk") ||
        clean.endsWith(".apkm") ||
        clean.endsWith(".xapk")
}

fun launchCustomTab(context: Context, url: String) {
    val customTabsIntent = CustomTabsIntent.Builder()
        .setShowTitle(true)
        .build()
    customTabsIntent.launchUrl(context, Uri.parse(url))
}
