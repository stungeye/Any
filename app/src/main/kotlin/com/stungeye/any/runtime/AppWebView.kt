package com.stungeye.any.runtime

import android.annotation.SuppressLint
import android.content.Context
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.webkit.CookieManager
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import kotlin.math.roundToInt

/**
 * A WebView set up to run one app. [requests] answers everything it asks for, and [listener] hears
 * the page's dialogs, errors, calls through the bridge, and crashes. [fontScale] is the phone's
 * font size, which the app's text follows. Open an app only once [NetworkLock.lock] is true, which
 * also means this WebView can run the script that removes WebRTC.
 */
// JavaScript is what apps are written in.
@SuppressLint("SetJavaScriptEnabled")
fun newAppWebView(
    context: Context,
    requests: AppRequests,
    listener: PageListener,
    fontScale: Float = 1f,
): WebView =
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
        if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
            WebViewCompat.addWebMessageListener(this, ERROR_HOOK_OBJECT, setOf(requests.origin)) {
                _,
                message,
                _,
                _,
                _ ->
                message.data?.let(::parsePageError)?.let(listener::onError)
            }
            WebViewCompat.addWebMessageListener(this, BRIDGE_OBJECT, setOf(requests.origin)) {
                _,
                message,
                _,
                _,
                replyProxy ->
                message.data?.let { call -> listener.onBridgeCall(call, replyProxy::postMessage) }
            }
        }
        webViewClient = AppWebViewClient(requests, listener)
        webChromeClient = AppChromeClient(listener)
    }

/**
 * Stops the app while Any is out of sight: its timers and other work. `onPause` alone does not stop
 * JavaScript. `pauseTimers` stops it in every WebView in Any, which is fine while only one app runs
 * at a time. Neither stops audio, so it is muted; it plays on silently.
 */
fun WebView.pauseApp() {
    onPause()
    pauseTimers()
    setMuted(true)
}

/** Undoes [pauseApp]. */
fun WebView.resumeApp() {
    setMuted(false)
    resumeTimers()
    onResume()
}

private fun WebView.setMuted(muted: Boolean) {
    if (WebViewFeature.isFeatureSupported(WebViewFeature.MUTE_AUDIO)) {
        WebViewCompat.setAudioMuted(this, muted)
    }
}

/**
 * WebRTC sends UDP, which no other layer stops. This cannot reach a new `about:blank` frame, so an
 * app written to get around it still can (issue 17 in `docs/no-fix-issues.md`).
 */
private const val REMOVE_WEBRTC =
    """for (const name of Object.getOwnPropertyNames(window)) {
  if (/^(webkit)?RTC/.test(name)) delete window[name];
}"""

private class AppWebViewClient(
    private val requests: AppRequests,
    private val listener: PageListener,
) : WebViewClient() {
    /** Without this, Android kills Any along with the page's renderer. */
    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
        listener.onCrash()
        return true
    }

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

/** Shows the page's dialogs through [listener]. The page waits until each is answered. */
private class AppChromeClient(private val listener: PageListener) : WebChromeClient() {
    override fun onJsAlert(view: WebView, url: String, message: String, result: JsResult): Boolean {
        listener.onDialog(PageDialog.Alert(message)) { result.confirm() }
        return true
    }

    override fun onJsConfirm(
        view: WebView,
        url: String,
        message: String,
        result: JsResult,
    ): Boolean {
        listener.onDialog(PageDialog.Confirm(message)) {
            if (it == null) result.cancel() else result.confirm()
        }
        return true
    }

    override fun onJsPrompt(
        view: WebView,
        url: String,
        message: String,
        defaultValue: String?,
        result: JsPromptResult,
    ): Boolean {
        listener.onDialog(PageDialog.Prompt(message, defaultValue.orEmpty())) {
            if (it == null) result.cancel() else result.confirm(it)
        }
        return true
    }
}
