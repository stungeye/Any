package com.stungeye.llm

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** Reads and writes the settings file. Blocking. */
internal class SettingsFile(private val folder: File) {

    private val file = File(folder, "settings.json")

    /**
     * A damaged file, or one from another version, is set aside, and the result is empty. Throws
     * [IOException] if the disk cannot read the file, which is left in place.
     */
    fun read(): SettingsSnapshot {
        if (!file.exists()) return SettingsSnapshot(startedOver = setAsideFile(1).exists())
        return decode() ?: startOver()
    }

    fun write(snapshot: SettingsSnapshot) {
        val content =
            SettingsContent(VERSION, snapshot.providers, snapshot.models, snapshot.defaultModelId)
        replaceFile(file, Json.encodeToString(content).toByteArray())
    }

    private fun decode(): SettingsSnapshot? {
        val text = file.readText()
        val content =
            try {
                Json.decodeFromString<SettingsContent>(text)
            } catch (_: SerializationException) {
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
