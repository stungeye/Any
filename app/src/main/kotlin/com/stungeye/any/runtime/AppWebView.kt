package com.stungeye.any.runtime

import android.annotation.SuppressLint
import android.content.Context
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import kotlin.math.roundToInt

/**
 * A WebView set up to run one app. [requests] answers everything it asks for. [fontScale] is the
 * phone's font size, which the app's text follows. Open an app only once [NetworkLock.lock] is
 * true, which also means this WebView can run the script that removes WebRTC.
 */
// JavaScript is what apps are written in.
@SuppressLint("SetJavaScriptEnabled")
fun newAppWebView(context: Context, requests: AppRequests, fontScale: Float = 1f): WebView =
    WebView(context).apply {
        // With wrap-content, the page's viewport is only as tall as its content.
        layoutParams = ViewGroup.LayoutParams(MATCH_PARENT, MATCH_PARENT)
        // Without the script that removes WebRTC, JavaScript stays off, so WebRTC cannot be used.
        settings.javaScriptEnabled = false
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            WebViewCompat.addDocumentStartJavaScript(this, REMOVE_WEBRTC, setOf("*"))
            settings.javaScriptEnabled = true
        }
        settings.domStorageEnabled = true
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        settings.textZoom = (fontScale * 100).roundToInt()
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        // A cookie for the parent domain would be shared by every app.
        CookieManager.getInstance().setAcceptCookie(false)
        CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
        webViewClient = AppWebViewClient(requests)
    }

/**
 * WebRTC sends UDP, which no other layer stops. This cannot reach a new `about:blank` frame, so an
 * app written to get around it still can (issue 17 in `docs/no-fix-issues.md`).
 */
private const val REMOVE_WEBRTC =
    """for (const name of Object.getOwnPropertyNames(window)) {
  if (/^(webkit)?RTC/.test(name)) delete window[name];
}"""

// Issue 19: a crashed page still takes Any down with it.
@SuppressLint("MissingOnRenderProcessGone")
private class AppWebViewClient(private val requests: AppRequests) : WebViewClient() {
    /** Blocks every navigation the page starts: links, forms, and `location` changes. */
    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true

    override fun shouldInterceptRequest(
        view: WebView,
        request: WebResourceRequest,
    ): WebResourceResponse {
        val answer = requests.answer(request.url.toString())
        return WebResourceResponse(
            answer.mimeType,
            "utf-8",
            answer.status,
            if (answer.status == 200) "OK" else "Not Found",
            requests.headers,
            answer.body.byteInputStream(),
        )
    }
}
