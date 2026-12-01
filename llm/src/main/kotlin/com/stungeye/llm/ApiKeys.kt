package com.stungeye.llm

/** The providers' keys. Nothing public returns one. */
public interface ApiKeys {
    /**
     * Replaces any key the provider has. Throws [IllegalArgumentException] if the key is blank or
     * the provider is not saved, and [java.io.IOException] if the key cannot be stored. The old key
     * may then be lost.
     */
    public suspend fun save(providerId: ProviderId, key: String)

    /** Throws [java.io.IOException] if the key cannot be deleted. */
    public suspend fun delete(providerId: ProviderId)

    /**
     * False if there is no key, or it cannot be decrypted, even if only for now. Throws
     * [java.io.IOException] if the settings file cannot be read and cannot be set aside.
     */
    public suspend fun has(providerId: ProviderId): Boolean
}
