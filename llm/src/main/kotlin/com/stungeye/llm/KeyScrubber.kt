package com.stungeye.llm

/**
 * Takes the key out of text from a provider, even when it is split across streamed pieces. Holds
 * back the end of each piece while it could be the start of the key.
 */
internal class KeyScrubber(private val key: String) {
    private var held = ""

    /** The text that is safe to pass on now. */
    fun add(piece: String): String {
        val text = scrub(held + piece)
        val keep =
            (minOf(key.length - 1, text.length) downTo 1).firstOrNull {
                key.startsWith(text.takeLast(it))
            } ?: 0
        held = text.takeLast(keep)
        return text.dropLast(keep)
    }

    /**
     * The text held back. Call once the stream has ended. Held text this long is most of the key,
     * not chance, so it is masked.
     */
    fun flush(): String = held.let { if (it.length < MIN_TO_MASK) it else MASK }.also { held = "" }

    fun scrub(text: String): String = text.replace(key, MASK)

    override fun toString(): String = "KeyScrubber"

    private companion object {
        const val MASK = "[key]"
        const val MIN_TO_MASK = 8
    }
}
