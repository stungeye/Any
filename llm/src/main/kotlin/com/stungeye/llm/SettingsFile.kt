package com.stungeye.llm

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** Reads and writes the settings file. Blocking. */
internal class SettingsFile(private val folder: File) {

    private val file = File(folder, "settings.json")
    private val tempFile = File(folder, "settings.json.tmp")

    /** A file that cannot be read is set aside, and the result is empty. */
    fun read(): SettingsSnapshot {
        if (!file.exists()) return SettingsSnapshot(startedOver = setAsideFile(1).exists())
        return decode() ?: startOver()
    }

    /** A crash partway leaves the old file whole, because the new one is moved into place last. */
    fun write(snapshot: SettingsSnapshot) {
        val content =
            SettingsContent(VERSION, snapshot.providers, snapshot.models, snapshot.defaultModelId)
        Files.createDirectories(folder.toPath())
        FileOutputStream(tempFile).use {
            it.write(Json.encodeToString(content).toByteArray())
            it.fd.sync()
        }
        Files.move(tempFile.toPath(), file.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
    }

    private fun decode(): SettingsSnapshot? {
        val content =
            try {
                Json.decodeFromString<SettingsContent>(file.readText())
            } catch (_: SerializationException) {
                return null
            } catch (_: IOException) {
                return null
            }
        if (content.version != VERSION) return null
        return SettingsSnapshot(content.providers, content.models, content.defaultModelId)
    }

    private fun startOver(): SettingsSnapshot {
        val free = generateSequence(1) { it + 1 }.map(::setAsideFile).first { !it.exists() }
        Files.move(file.toPath(), free.toPath(), ATOMIC_MOVE)
        return SettingsSnapshot(startedOver = true)
    }

    private fun setAsideFile(number: Int) = File(folder, "settings-unreadable-$number.json")

    private companion object {
        const val VERSION = 1
    }
}

@Serializable
private data class SettingsContent(
    val version: Int,
    val providers: List<Provider>,
    val models: List<SavedModel>,
    val defaultModelId: SavedModelId?,
)
