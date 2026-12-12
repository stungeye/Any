package com.stungeye.any.apps

import java.util.UUID
import kotlin.time.Instant
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Random and never reused. Also the app's folder name, and later its origin's host label. */
@JvmInline
@Serializable
value class AppId(val value: String) {
    companion object {
        fun random() = AppId(UUID.randomUUID().toString())
    }
}

/** The version of Any's shell that new apps are written for. */
const val SHELL_VERSION = 1

/** The most `app.html` may hold. */
const val MAX_HTML_BYTES = 1024 * 1024

/** The most an imported `spec.md` may hold. */
const val MAX_SPEC_BYTES = 100 * 1024

/** True if [html] is a whole page, not the body fragment `app.html` must be. */
fun isWholePage(html: String): Boolean = WHOLE_PAGE.containsMatchIn(html)

private val WHOLE_PAGE = Regex("<!doctype|<html[\\s>]", RegexOption.IGNORE_CASE)

/** `app.json` as the app's author writes it. Only the name is required. */
@Serializable
data class AppManifest(
    val formatVersion: Int = 1,
    val name: String,
    val description: String = "",
) {
    companion object {
        /**
         * The manifest in [text], or null if it does not parse or has no name. Other fields, such
         * as an `id`, are ignored: only Any assigns IDs. A field that is null reads as left out.
         */
        fun parse(text: String): AppManifest? {
            val manifest =
                try {
                    MANIFEST_JSON.decodeFromString<AppManifest>(text)
                } catch (_: IllegalArgumentException) {
                    return null
                }
            return manifest.takeIf { it.name.isNotBlank() }
        }

        private val MANIFEST_JSON = Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
        }
    }

    /** Any's copy, written for the current shell. */
    fun toInfo(
        id: AppId,
        created: Instant,
        updated: Instant,
        sourceUrl: String? = null,
        sourceHashes: Map<String, String>? = null,
    ) =
        AppInfo(
            formatVersion = formatVersion,
            name = name,
            description = description,
            id = id,
            created = created,
            updated = updated,
            shellVersion = SHELL_VERSION,
            sourceUrl = sourceUrl,
            sourceHashes = sourceHashes,
        )
}

/** Any's copy of `app.json`: what the author wrote, plus Any's own fields. */
@Serializable
data class AppInfo(
    val formatVersion: Int,
    val name: String,
    val description: String,
    val id: AppId,
    val created: Instant,
    val updated: Instant,
    val shellVersion: Int,
    val sourceUrl: String? = null,
    /** What the app's last make, change, or fix used, or null if none was saved. */
    val tokens: TokenCounts? = null,
    /**
     * The git hash of each file the app was imported or synced from, by name, as GitHub held it.
     * Null if there is no record, as for an app imported before Any kept one.
     */
    val sourceHashes: Map<String, String>? = null,
    /** True once the app was changed or fixed here, so it is no longer what its source holds. */
    val changedOnPhone: Boolean = false,
) {
    /**
     * True if Sync must not overwrite the app. With no record of what its source held, Any cannot
     * tell whether it was changed here.
     */
    val mayHoldAPhoneChange: Boolean
        get() = changedOnPhone || sourceHashes == null
}

/**
 * Tokens in and out of an LLM call, thinking included. A count is null if the provider sent none.
 */
@Serializable
data class TokenCounts(val input: Int? = null, val output: Int? = null) {
    /** The counts of two calls together. A count missing from either is unknown. */
    operator fun plus(other: TokenCounts) =
        TokenCounts(sumOrNull(input, other.input), sumOrNull(output, other.output))

    private fun sumOrNull(a: Int?, b: Int?): Int? = if (a == null || b == null) null else a + b
}

/**
 * [html] is the body fragment in `app.html`. [spec] is `spec.md`, a short description of the app
 * for people and LLMs, or null if it has none.
 */
data class App(val info: AppInfo, val html: String, val spec: String? = null)
