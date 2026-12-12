package com.stungeye.llm

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.security.ProviderException

/**
 * Keeps each provider's key in a file of its own, encrypted with an AES key of its own, so a
 * failure with one cannot lose another. The folder must not be backed up. Each use needs a folder
 * and an [aliasPrefix] of its own, and changing either loses every key saved there.
 */
internal class EncryptedKeyFiles(
    private val folder: File,
    private val cipher: KeyCipher,
    private val aliasPrefix: String = API_KEY_ALIAS_PREFIX,
) : KeyVault {

    override fun write(id: ProviderId, host: String, key: String) {
        val encrypted = orNull {
            cipher.encrypt(aliasOf(id), key.toByteArray(), context(id, host))
        }
        replaceFile(fileOf(id), encrypted ?: throw IOException("The key could not be encrypted."))
    }

    override fun read(id: ProviderId, host: String): String? = orNull {
        cipher.decrypt(aliasOf(id), fileOf(id).readBytes(), context(id, host))?.decodeToString()
    }

    override fun delete(id: ProviderId) {
        val file = fileOf(id)
        listOf(file, tempFileOf(file)).forEach { Files.deleteIfExists(it.toPath()) }
        // With the file gone, an AES key that cannot be deleted is harmless.
        orNull { cipher.deleteKey(aliasOf(id)) }
    }

    private fun aliasOf(id: ProviderId) = keystoreAliasOf(id, aliasPrefix)

    private fun fileOf(id: ProviderId) = File(folder, hashOf(id))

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
        private const val API_KEY_ALIAS_PREFIX = "com.stungeye.llm.api-key."

        fun keystoreAliasOf(id: ProviderId, prefix: String = API_KEY_ALIAS_PREFIX): String =
            "$prefix${hashOf(id)}"

        /** The ID is hashed because it may hold characters that a file name may not. */
        private fun hashOf(id: ProviderId): String =
            MessageDigest.getInstance("SHA-256").digest(id.value.toByteArray()).toHexString()
    }
}
