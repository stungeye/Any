package com.stungeye.any.testing

import java.io.Closeable
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/**
 * A server outside every app, on the device, listening on [host]. It counts each TCP connection,
 * whatever is sent over it, so a request blocked only after it connected still counts.
 */
class OutsideServer(val host: String = HOST) : Closeable {
    private val socket = ServerSocket(0, 50, InetAddress.getByName(host))
    private val connections = AtomicInteger()

    val port: Int = socket.localPort

    /** The connections made so far. */
    val connectionCount: Int
        get() = connections.get()

    init {
        thread(isDaemon = true, name = "OutsideServer") {
            while (!socket.isClosed) {
                runCatching { socket.accept() }
                    .onSuccess {
                        connections.incrementAndGet()
                        it.close()
                    }
            }
        }
    }

    /** Connects from the test, not from an app: proof that the server can be reached. */
    fun connectFromTest() {
        Socket(host, port).close()
    }

    override fun close() = socket.close()

    companion object {
        const val HOST = "127.0.0.1"
    }
}
