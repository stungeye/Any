package com.stungeye.llm

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Keeps the caller's secrets in a [vault] that must not be the providers' one. */
internal class StoredSecrets(
    private val vault: KeyVault,
    private val ioDispatcher: CoroutineDispatcher,
) : Secrets {

    /** A read during a save could find the new AES key but the old file. */
    private val mutex = Mutex()

    override suspend fun save(name: String, secret: String) {
        require(secret.isNotBlank()) { "The secret is blank." }
        locked { vault.write(idOf(name), NO_HOST, secret) }
    }

    override suspend fun read(name: String): String? = locked { vault.read(idOf(name), NO_HOST) }

    override suspend fun delete(name: String) = locked { vault.delete(idOf(name)) }

    /** The vault only needs an ID to tell its entries apart. */
    private fun idOf(name: String) = ProviderId(name)

    private suspend fun <T> locked(action: () -> T): T = mutex.withLock {
        withContext(ioDispatcher) { action() }
    }

    private companion object {
        /** The caller decides where its secrets go, so they are tied to no host. */
        const val NO_HOST = ""
    }
}
