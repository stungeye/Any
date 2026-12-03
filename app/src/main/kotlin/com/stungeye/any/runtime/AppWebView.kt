package com.stungeye.any.runtime

import android.annotation.SuppressLint
import android.content.Context
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlin.math.roundToInt

/**
 * A WebView set up to run one app. [requests] answers everything it asks for. [fontScale] is the
 * phone's font size, which the app's text follows.
 */
// JavaScript is what apps are written in.
@SuppressLint("SetJavaScriptEnabled")
fun newAppWebView(context: Context, requests: AppRequests, fontScale: Float = 1f): WebView =
    WebView(context).apply {
        // With wrap-content, the page's viewport is only as tall as its content.
        layoutParams = ViewGroup.LayoutParams(MATCH_PARENT, MATCH_PARENT)
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        settings.textZoom = (fontScale * 100).roundToInt()
        webViewClient = AppWebViewClient(requests)
    }

private class AppWebViewClient(private val requests: AppRequests) : WebViewClient() {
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
            emptyMap(),
            answer.body.byteInputStream(),
        )
    }
}
