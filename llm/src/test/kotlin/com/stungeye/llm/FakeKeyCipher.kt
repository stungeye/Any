package com.stungeye.llm

/** Like the real one, an encrypt makes a fresh AES key, and only that key can decrypt. */
internal class FakeKeyCipher : KeyCipher {
    private val aesKeys = mutableMapOf<String, Int>()
    private var made = 0

    /** Thrown by every call while it is set. */
    var failure: Exception? = null

    /** Thrown by an encrypt, after it has made the fresh AES key, while it is set. */
    var failureAfterNewAesKey: Exception? = null

    /** The context of every encrypt, in order. */
    val contexts = mutableListOf<String>()

    val aliases: Set<String>
        get() = aesKeys.keys.toSet()

    override fun encrypt(alias: String, plain: ByteArray, context: ByteArray): ByteArray {
        failIfSet()
        aesKeys[alias] = ++made
        failureAfterNewAesKey?.let { throw it }
        contexts += context.decodeToString()
        return header(made, context).toByteArray() + plain
    }

    override fun decrypt(alias: String, encrypted: ByteArray, context: ByteArray): ByteArray? {
        failIfSet()
        val header = header(aesKeys[alias] ?: return null, context)
        val text = encrypted.decodeToString()
        return if (text.startsWith(header)) text.removePrefix(header).toByteArray() else null
    }

    override fun deleteKey(alias: String) {
        failIfSet()
        aesKeys.remove(alias)
    }

    private fun failIfSet() {
        failure?.let { throw it }
    }

    private fun header(aesKey: Int, context: ByteArray) = "$aesKey|${context.decodeToString()}|"
}
