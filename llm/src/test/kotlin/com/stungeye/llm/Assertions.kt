package com.stungeye.llm

internal suspend fun assertRejected(action: suspend () -> Unit): IllegalArgumentException {
    try {
        action()
    } catch (e: IllegalArgumentException) {
        return e
    }
    throw AssertionError("Expected IllegalArgumentException")
}
