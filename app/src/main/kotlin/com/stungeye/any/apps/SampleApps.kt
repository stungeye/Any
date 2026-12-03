package com.stungeye.any.apps

import java.io.File
import java.io.IOException
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/** Reads a file from the APK's assets, such as `samples/tally/app.json`. */
fun interface AssetReader {
    fun read(path: String): String
}

/**
 * Copies the sample apps in on first launch. [copiedMarker] records that it happened, so a deleted
 * sample does not come back.
 */
class SampleApps(
    private val store: AppStore,
    private val assets: AssetReader,
    private val copiedMarker: File,
    private val now: () -> Instant = { Clock.System.now() },
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    /** Throws [IOException] if a sample cannot be copied. The next launch tries again. */
    suspend fun copyOnFirstLaunch() {
        if (withContext(dispatcher) { copiedMarker.exists() }) return
        FOLDERS.forEach { store.save(sample(it)) }
        withContext(dispatcher) { copiedMarker.createNewFile() }
    }

    private suspend fun sample(folder: String): App {
        val (manifest, html) =
            withContext(dispatcher) {
                Json.decodeFromString<AppManifest>(assets.read("samples/$folder/app.json")) to
                    assets.read("samples/$folder/app.html")
            }
        val time = now()
        val info =
            AppInfo(
                formatVersion = manifest.formatVersion,
                name = manifest.name,
                description = manifest.description,
                id = AppId.random(),
                created = time,
                updated = time,
                shellVersion = SHELL_VERSION,
            )
        return App(info, html)
    }

    private companion object {
        val FOLDERS = listOf("tally", "todo", "grid-game")
    }
}
