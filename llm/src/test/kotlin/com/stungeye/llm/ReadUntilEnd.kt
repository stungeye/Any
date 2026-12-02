package com.stungeye.llm

import com.stungeye.llm.LlmEvent.Text

/** Every event in [stream], read as the client reads it, up to the one that ends it. */
internal fun readUntilEnd(format: WireFormat, stream: String): List<LlmEvent> {
    val events = ServerSentEventReader(okio.Buffer().writeUtf8(stream))
    val reader = format.replyReader()
    val read = mutableListOf<LlmEvent>()
    while (true) {
        val event = events.next() ?: return read + reader.streamEnded()
        for (item in reader.read(event)) {
            read += item
            if (item !is Text) return read
        }
    }
}
