package com.stungeye.any.apps

import java.io.File
import java.io.FileOutputStream
import java.nio.file.AccessDeniedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING

private const val MOVE_TRIES = 5
private const val MOVE_RETRY_WAIT_MS = 50L

/** Writes a temporary file, then moves it into place, so a crash cannot leave half a file. */
internal fun replaceFile(file: File, content: ByteArray) {
    val tempFile = tempFileOf(file)
    Files.createDirectories(file.toPath().parent)
    FileOutputStream(tempFile).use {
        it.write(content)
        it.fd.sync()
    }
    // Windows, where the JVM tests run, may refuse for a moment to replace a file that was just
    // read, such as while a virus scanner holds it. Android never does.
    repeat(MOVE_TRIES - 1) {
        try {
            Files.move(tempFile.toPath(), file.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
            return
        } catch (_: AccessDeniedException) {
            Thread.sleep(MOVE_RETRY_WAIT_MS)
        }
    }
    Files.move(tempFile.toPath(), file.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
}

/** A crash while [file] is replaced can leave this file behind. */
internal fun tempFileOf(file: File) = File("${file.path}.tmp")
