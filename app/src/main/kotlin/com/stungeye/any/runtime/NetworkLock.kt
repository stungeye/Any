package com.stungeye.any.runtime

import androidx.webkit.ProxyConfig
import androidx.webkit.ProxyController
import androidx.webkit.WebViewFeature
import java.util.concurrent.Executor
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Keeps apps off the network. No app may run until [lock] returns true. */
fun interface NetworkLock {
    /**
     * True once WebView can keep apps offline. False if this phone's WebView cannot, so no app may
     * run.
     */
    suspend fun lock(): Boolean
}

/**
 * Sends every request WebView makes, in this process, to a proxy where nothing listens. It catches
 * what the request interceptor never sees, such as `preconnect`. Any's own calls, with OkHttp, do
 * not use it. Also checks that WebView can run the script that removes WebRTC, which
 * [newAppWebView] adds.
 */
class WebViewNetworkLock : NetworkLock {
    // Set once, on the main thread, the first time an app is about to open.
    private val locked: Deferred<Boolean> by lazy { setDeadProxy() }

    override suspend fun lock(): Boolean = withContext(Dispatchers.Main) { locked.await() }

    private fun setDeadProxy(): Deferred<Boolean> {
        val done = CompletableDeferred<Boolean>()
        if (
            WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE) &&
                WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)
        ) {
            val config =
                ProxyConfig.Builder()
                    .addProxyRule(DEAD_PROXY)
                    // Without this, requests to the phone itself, such as 127.0.0.1, skip it.
                    .removeImplicitRules()
                    .build()
            ProxyController.getInstance().setProxyOverride(config, Executor { it.run() }) {
                done.complete(true)
            }
        } else {
            done.complete(false)
        }
        return done
    }

    private companion object {
        /** Apps cannot listen on a port below 1024, so nothing on the phone answers here. */
        const val DEAD_PROXY = "127.0.0.1:1"
    }
}
