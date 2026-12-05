package com.stungeye.any.apps

import java.util.UUID
import kotlin.time.Instant
import kotlinx.serialization.Serializable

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

/** `app.json` as the app's author writes it. Only the name is required. */
@Serializable
data class AppManifest(
    val formatVersion: Int = 1,
    val name: String,
    val description: String = "",
) {
    /** Any's copy, written for the current shell. */
    fun toInfo(id: AppId, created: Instant, updated: Instant, sourceUrl: String? = null) =
        AppInfo(
            formatVersion = formatVersion,
            name = name,
            description = description,
            id = id,
            created = created,
            updated = updated,
            shellVersion = SHELL_VERSION,
            sourceUrl = sourceUrl,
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
)

/**
 * [html] is the body fragment in `app.html`. [spec] is `spec.md`, a short description of the app
 * for people and LLMs, or null if it has none.
 */
data class App(val info: AppInfo, val html: String, val spec: String? = null)
