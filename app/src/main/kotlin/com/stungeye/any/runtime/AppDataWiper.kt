package com.stungeye.any.runtime

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.JavascriptInterface
import android.webkit.WebStorage
import com.stungeye.any.apps.AppId
import com.stungeye.any.apps.AssetReader
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Deletes what an app saved in WebView storage. `deleteOrigin` alone leaves `localStorage`, so a
 * page of Any's own at the app's origin clears it first. An app's ID is never reused, so data that
 * a failed wipe leaves behind cannot be reached by any app.
 */
class AppDataWiper(private val context: Context, private val assets: AssetReader) {

    // The interface is only on this WebView, which only loads Any's wipe page.
    @SuppressLint("JavascriptInterface")
    suspend fun wipe(id: AppId): Unit =
        withContext(Dispatchers.Main) {
            val done = CompletableDeferred<Unit>()
            val requests = AppRequests(id, WIPE_PAGE, assets)
            val webView = newAppWebView(context, requests, WipePage)
            try {
                webView.addJavascriptInterface(
                    object {
                        @JavascriptInterface fun done() = done.complete(Unit)
                    },
                    "anyWipe",
                )
                webView.loadUrl(requests.pageUrl)
                withTimeoutOrNull(TIMEOUT) { done.await() }
                webView.loadUrl("about:blank")
                WebStorage.getInstance().deleteOrigin(id.origin)
            } finally {
                webView.destroy()
            }
        }

    /**
     * The wipe page opens no dialogs and makes no calls. If its renderer crashes, the wipe times
     * out.
     */
    private object WipePage : PageListener {
        override fun onDialog(dialog: PageDialog, answer: (String?) -> Unit) = answer(null)

        override fun onError(error: PageError) {}

        override fun onBridgeCall(call: String, reply: (String) -> Unit) {}

        override fun onCrash() {}

        override fun onClosed() {}
    }

    private companion object {
        val TIMEOUT = 10.seconds

        const val WIPE_PAGE =
            """<!doctype html><meta charset="utf-8"><script>
(async () => {
  try {
    localStorage.clear();
    sessionStorage.clear();
    const databases = await indexedDB.databases();
    await Promise.all(databases.map((database) => new Promise((resolve) => {
      const request = indexedDB.deleteDatabase(database.name);
      request.onsuccess = request.onerror = request.onblocked = resolve;
    })));
    for (const key of await caches.keys()) await caches.delete(key);
  } finally {
    anyWipe.done();
  }
})();
</script>"""
    }
}
