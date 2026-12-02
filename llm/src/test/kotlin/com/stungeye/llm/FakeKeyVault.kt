package com.stungeye.llm

import java.io.IOException

internal class FakeKeyVault : KeyVault {
    private val keys = mutableMapOf<ProviderId, Pair<String, String>>()

    /** Runs before each delete. */
    var beforeDelete: () -> Unit = {}

    /** Runs before each write. */
    var beforeWrite: () -> Unit = {}

    override fun write(id: ProviderId, host: String, key: String) {
        beforeWrite()
        keys[id] = host to key
    }

    /** Runs before each read. */
    var beforeRead: () -> Unit = {}

    override fun read(id: ProviderId, host: String): String? {
        beforeRead()
        return keys[id]?.takeIf { it.first == host }?.second
    }

    override fun delete(id: ProviderId) {
        beforeDelete()
        keys.remove(id)
    }

    /** Whatever its host. */
    fun holdsKeyOf(id: ProviderId): Boolean = id in keys

    fun failDeletes() {
        beforeDelete = { throw IOException("made-up failure") }
    }
}
