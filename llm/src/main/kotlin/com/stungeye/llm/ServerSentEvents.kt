package com.stungeye.llm

import okio.BufferedSource

/** [type] is null when the event names none. */
internal data class ServerSentEvent(val type: String?, val data: String)

/**
 * Reads server-sent events, one at a time. Comment lines, which some providers send to keep the
 * connection open, are skipped. Blocking.
 */
internal class ServerSentEventReader(private val source: BufferedSource) {

    /** Null at the end of the stream. */
    fun next(): ServerSentEvent? {
        var type: String? = null
        val data = mutableListOf<String>()
        while (true) {
            val line = source.readUtf8Line() ?: break
            if (line.isEmpty()) {
                if (data.isNotEmpty()) break
                // An event with no data is skipped, type and all.
                type = null
                continue
            }
            val field = line.substringBefore(':')
            val value = line.substringAfter(':', "").removePrefix(" ")
            when (field) {
                "event" -> type = value
                "data" -> data += value
            }
        }
        return if (data.isEmpty()) null else ServerSentEvent(type, data.joinToString("\n"))
    }
}
