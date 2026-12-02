package com.stungeye.llm

import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Test

class ServerSentEventsTest {

    @Test
    fun `reads the type and data of each event`() {
        val events = read("event: delta\ndata: {}\n\ndata: [DONE]\n\n")

        assertEquals(
            listOf(ServerSentEvent("delta", "{}"), ServerSentEvent(null, "[DONE]")),
            events,
        )
    }

    @Test
    fun `an event with no data gives its type to no other event`() {
        val events = read("event: ping\n\ndata: {}\n\n")

        assertEquals(listOf(ServerSentEvent(null, "{}")), events)
    }

    @Test
    fun `joins data lines with a line break`() {
        assertEquals(listOf(ServerSentEvent(null, "a\nb")), read("data: a\ndata: b\n\n"))
    }

    private fun read(stream: String): List<ServerSentEvent> {
        val reader = ServerSentEventReader(Buffer().writeUtf8(stream))
        return generateSequence { reader.next() }.toList()
    }
}
