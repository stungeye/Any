package com.stungeye.any.apps

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.AccessDeniedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * Keeps each app in `<folder>/<id>/` as `app.json`, `app.html`, and `spec.md` if it has one, and
 * its grants in `grants.json`. A save that replaces an app keeps the replaced files in `previous/`
 * for [undo]. Saving and undoing leave the grants alone.
 */
class FileAppStore(
    private val folder: File,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) : AppStore, AppGrantsStore {

    override suspend fun list(): List<AppInfo> =
        withContext(dispatcher) {
            folder
                .listFiles()
                .orEmpty()
                .mapNotNull { readInfo(it) }
                .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER, AppInfo::name))
        }

    override suspend fun read(id: AppId): App? =
        withContext(dispatcher) {
            val appFolder = folderOf(id)
            val info = readInfo(appFolder) ?: return@withContext null
            try {
                val specFile = File(appFolder, SPEC)
                App(
                    info,
                    File(appFolder, HTML).readText(),
                    if (specFile.exists()) specFile.readText() else null,
                )
            } catch (_: IOException) {
                null
            }
        }

    override suspend fun save(app: App): Unit =
        withContext(dispatcher) {
            val appFolder = folderOf(app.info.id)
            if (File(appFolder, INFO).exists()) keepPrevious(appFolder)
            writeApp(
                appFolder,
                app.html.toByteArray(),
                app.spec?.toByteArray(),
                Json.encodeToString(app.info).toByteArray(),
            )
        }

    override suspend fun hasPrevious(id: AppId): Boolean =
        withContext(dispatcher) { File(folderOf(id), "$PREVIOUS/$INFO").isFile }

    override suspend fun undo(id: AppId) {
        withContext(dispatcher) {
            val appFolder = folderOf(id)
            val previous = File(appFolder, PREVIOUS)
            if (!File(previous, INFO).isFile) return@withContext
            val spec = File(previous, SPEC)
            writeApp(
                appFolder,
                File(previous, HTML).readBytes(),
                if (spec.exists()) spec.readBytes() else null,
                File(previous, INFO).readBytes(),
            )
            // Only once every file is back, so an undo stopped halfway can be done again.
            previous.deleteRecursively()
        }
    }

    override suspend fun delete(id: AppId) {
        withContext(dispatcher) { synchronized(grantsLock) { folderOf(id).deleteRecursively() } }
    }

    override suspend fun readGrants(id: AppId): AppGrants =
        withContext(dispatcher) { readGrantsFile(id) }

    override suspend fun updateGrants(id: AppId, change: (AppGrants) -> AppGrants) {
        withContext(dispatcher) {
            synchronized(grantsLock) {
                val appFolder = folderOf(id)
                if (appFolder.isDirectory) {
                    val grants = change(readGrantsFile(id))
                    replaceFile(File(appFolder, GRANTS), Json.encodeToString(grants).toByteArray())
                }
            }
        }
    }

    /**
     * One update at a time, for every app, so none reads grants another is about to replace. A
     * delete takes it too, so an update cannot write into a folder it has removed.
     */
    private val grantsLock = Any()

    private fun readGrantsFile(id: AppId): AppGrants =
        try {
            grantsFormat.decodeFromString<AppGrants>(File(folderOf(id), GRANTS).readText())
        } catch (_: IOException) {
            AppGrants()
        } catch (_: SerializationException) {
            AppGrants()
        }

    private fun folderOf(id: AppId) = File(folder, id.value)

    /** Null if the folder holds no readable `app.json` for itself. */
    private fun readInfo(appFolder: File): AppInfo? {
        val info =
            try {
                Json.decodeFromString<AppInfo>(File(appFolder, INFO).readText())
            } catch (_: IOException) {
                return null
            } catch (_: SerializationException) {
                return null
            }
        return info.takeIf { it.id.value == appFolder.name }
    }

    /**
     * Writes the app's files, `app.json` last, so a half-saved new app has none and is not listed.
     * No [spec] deletes an old `spec.md`.
     */
    private fun writeApp(appFolder: File, html: ByteArray, spec: ByteArray?, info: ByteArray) {
        replaceFile(File(appFolder, HTML), html)
        val specFile = File(appFolder, SPEC)
        if (spec == null) Files.deleteIfExists(specFile.toPath()) else replaceFile(specFile, spec)
        replaceFile(File(appFolder, INFO), info)
    }

    /**
     * Copies the app's files into `previous/`, by way of a temporary folder, so a crash leaves a
     * whole previous version or none, and the app itself as it was.
     */
    private fun keepPrevious(appFolder: File) {
        val kept = File(appFolder, "$PREVIOUS.tmp")
        kept.deleteRecursively()
        listOf(HTML, SPEC, INFO).forEach { name ->
            val file = File(appFolder, name)
            if (file.exists()) replaceFile(File(kept, name), file.readBytes())
        }
        val previous = File(appFolder, PREVIOUS)
        previous.deleteRecursively()
        Files.move(kept.toPath(), previous.toPath(), ATOMIC_MOVE)
    }

    /** Writes a temporary file, then moves it into place, so a crash cannot leave half a file. */
    private fun replaceFile(file: File, content: ByteArray) {
        val tempFile = File("${file.path}.tmp")
        Files.createDirectories(file.toPath().parent)
        FileOutputStream(tempFile).use {
            it.write(content)
            it.fd.sync()
        }
        // Windows, where the JVM tests run, may refuse for a moment to replace a file that was just
        // read, such as while a virus scanner holds it. Android never does.
        repeat(MOVE_TRIES - 1) {
            try {
                Files.move(tempFile.toPath(), file.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
                return
            } catch (_: AccessDeniedException) {
                Thread.sleep(MOVE_RETRY_WAIT_MS)
            }
        }
        Files.move(tempFile.toPath(), file.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
    }

    private companion object {
        const val INFO = "app.json"
        const val HTML = "app.html"
        const val SPEC = "spec.md"
        const val GRANTS = "grants.json"
        const val PREVIOUS = "previous"
        const val MOVE_TRIES = 5
        const val MOVE_RETRY_WAIT_MS = 50L

        /** A newer version may add grants, which a restore can bring back to this one. */
        val grantsFormat = Json { ignoreUnknownKeys = true }
    }
}
