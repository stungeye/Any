package com.stungeye.any.runtime

import com.stungeye.any.apps.AppId
import com.stungeye.any.apps.AssetReader
import java.net.URI
import java.net.URISyntaxException

/** Where an app's page finds Any's base CSS. */
const val BASE_CSS_PATH = "/any/base.css"

/**
 * Each app has its own origin, so its saved data is its own. IDs are lower case. One that is not
 * gets only 404s, because WebView asks in lower case. Lower-casing it here would let two apps share
 * an origin.
 */
val AppId.origin: String
    get() = "https://$value.apps.any.stungeye.com"

data class AppResponse(val status: Int, val mimeType: String, val body: String)

/**
 * Answers every request an app's page makes. Nothing is ever left for the network: a request this
 * does not know is answered 404.
 */
class AppRequests(id: AppId, private val page: String, private val assets: AssetReader) {
    private val origin = id.origin

    val pageUrl = "$origin/"

    fun answer(url: String): AppResponse {
        val uri =
            try {
                URI(url)
            } catch (_: URISyntaxException) {
                return NOT_FOUND
            }
        if ("${uri.scheme}://${uri.rawAuthority}".lowercase() != origin) return NOT_FOUND
        return when (uri.rawPath) {
            "/" -> AppResponse(200, "text/html", page)
            BASE_CSS_PATH -> AppResponse(200, "text/css", baseCss())
            else -> NOT_FOUND
        }
    }

    /** Pico first, so Any's layer overrides it. */
    private fun baseCss() =
        assets.read("any/pico.classless.min.css") + "\n" + assets.read("any/any.css")

    private companion object {
        val NOT_FOUND = AppResponse(404, "text/plain", "")
    }
}
