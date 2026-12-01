package com.stungeye.llm

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.security.ProviderException

/** Keeps each provider's key in an encrypted file of its own. The folder must not be backed up. */
internal class EncryptedKeyFiles(private val folder: File, private val cipher: KeyCipher) :
    KeyVault {

    override fun write(id: ProviderId, host: String, key: String) {
        val encrypted = orNull {
            cipher.encrypt(KEYSTORE_ALIAS, key.toByteArray(), context(id, host))
        }
        replaceFile(fileOf(id), encrypted ?: throw IOException("The key could not be encrypted."))
    }

    override fun read(id: ProviderId, host: String): String? = orNull {
        cipher.decrypt(KEYSTORE_ALIAS, fileOf(id).readBytes(), context(id, host))?.decodeToString()
    }

    override fun delete(id: ProviderId) {
        val file = fileOf(id)
        listOf(file, tempFileOf(file)).forEach { Files.deleteIfExists(it.toPath()) }
    }

    /** The ID is hashed because it may hold characters that a file name may not. */
    private fun fileOf(id: ProviderId): File {
        val hash = MessageDigest.getInstance("SHA-256").digest(id.value.toByteArray())
        return File(folder, hash.toHexString())
    }

    /** A host has no line break, so no two pairs give the same bytes. */
    private fun context(id: ProviderId, host: String) = "$host\n${id.value}".toByteArray()

    private fun <T> orNull(action: () -> T): T? =
        try {
            action()
        } catch (_: GeneralSecurityException) {
            null
        } catch (_: ProviderException) {
            null
        } catch (_: IllegalStateException) {
            // Thrown while the Keystore service restarts.
            null
        } catch (_: IOException) {
            null
        }

    internal companion object {
        const val KEYSTORE_ALIAS = "com.stungeye.llm.api-keys"
    }
}
