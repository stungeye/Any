package com.stungeye.any.apps

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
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
 * its grants in `grants.json`. Saving the app leaves its grants alone.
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
            // app.json last, so a half-saved new app has none and is not listed.
            replaceFile(File(appFolder, HTML), app.html.toByteArray())
            val specFile = File(appFolder, SPEC)
            if (app.spec == null) Files.deleteIfExists(specFile.toPath())
            else replaceFile(specFile, app.spec.toByteArray())
            replaceFile(File(appFolder, INFO), Json.encodeToString(app.info).toByteArray())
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

    /** Writes a temporary file, then moves it into place, so a crash cannot leave half a file. */
    private fun replaceFile(file: File, content: ByteArray) {
        val tempFile = File("${file.path}.tmp")
        Files.createDirectories(file.toPath().parent)
        FileOutputStream(tempFile).use {
            it.write(content)
            it.fd.sync()
        }
        Files.move(tempFile.toPath(), file.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
    }

    private companion object {
        const val INFO = "app.json"
        const val HTML = "app.html"
        const val SPEC = "spec.md"
        const val GRANTS = "grants.json"

        /** A newer version may add grants, which a restore can bring back to this one. */
        val grantsFormat = Json { ignoreUnknownKeys = true }
    }
}
