package com.submail.vault.ui.reader

import android.annotation.SuppressLint
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import java.io.ByteArrayInputStream

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun HardenedEmailWebView(
    sanitizedHtml: String,
    allowRemoteImages: Boolean,
    onLinkTapped: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    AndroidView(
        modifier = modifier,
        factory = { context ->
            WebView(context).apply {
                settings.apply {
                    javaScriptEnabled = false
                    allowFileAccess = false
                    allowContentAccess = false
                    domStorageEnabled = false
                    databaseEnabled = false
                    setSupportMultipleWindows(false)
                    builtInZoomControls = true
                    displayZoomControls = false
                }
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                        val url = request?.url?.toString() ?: return true
                        if (url.startsWith("https://") || url.startsWith("http://") || url.startsWith("mailto:")) {
                            onLinkTapped(url)
                        }
                        return true
                    }

                    override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                        val scheme = request?.url?.scheme ?: return emptyResponse()
                        if (scheme == "data") return null
                        if (!allowRemoteImages && (scheme == "http" || scheme == "https")) return emptyResponse()
                        return null
                    }
                }
            }
        },
        update = { webView ->
            webView.loadDataWithBaseURL("https://appassets.androidplatform.net/", sanitizedHtml, "text/html", "UTF-8", null)
        }
    )
}

private fun emptyResponse() = WebResourceResponse("text/plain", "UTF-8", ByteArrayInputStream(ByteArray(0)))
