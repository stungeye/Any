package com.stungeye.llm

/** Where keys are stored. Each is tied to its provider's ID and host. Blocking. */
internal interface KeyVault {
    /**
     * Replaces any key the provider has. Throws [java.io.IOException] if it cannot, and the old key
     * may then be lost.
     */
    fun write(id: ProviderId, host: String, key: String)

    /** Null if there is no key for this ID and host, or it cannot be decrypted. */
    fun read(id: ProviderId, host: String): String?

    /** Throws [java.io.IOException] if the stored key cannot be deleted. */
    fun delete(id: ProviderId)
}
