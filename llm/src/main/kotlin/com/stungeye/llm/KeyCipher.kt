package com.stungeye.llm

/**
 * Encrypts with AES keys that are named by alias. The context passed to [encrypt] is not stored,
 * and [decrypt] fails without the same one. Blocking.
 */
internal interface KeyCipher {
    fun encrypt(alias: String, plain: ByteArray, context: ByteArray): ByteArray

    /** Null if there is no AES key, or the input is too short. Throws if it cannot decrypt. */
    fun decrypt(alias: String, encrypted: ByteArray, context: ByteArray): ByteArray?
}
