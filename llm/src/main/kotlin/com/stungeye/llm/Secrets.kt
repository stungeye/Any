package com.stungeye.llm

/**
 * Secrets of the caller's own, such as a token for another service. They are encrypted the way
 * providers' keys are, and never backed up. They are stored apart from those keys, so neither can
 * be read as the other.
 */
public interface Secrets {
    /**
     * Replaces any secret with this name. Throws [IllegalArgumentException] if the secret is blank,
     * and [java.io.IOException] if it cannot be stored. The old secret may then be lost.
     */
    public suspend fun save(name: String, secret: String)

    /** Null if there is no secret, or it cannot be decrypted, even if only for now. */
    public suspend fun read(name: String): String?

    /** Throws [java.io.IOException] if the secret cannot be deleted. */
    public suspend fun delete(name: String)
}
