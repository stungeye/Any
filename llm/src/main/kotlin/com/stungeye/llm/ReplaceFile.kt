package com.stungeye.llm

import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING

/**
 * Writes a whole file. A crash partway leaves the old file whole, because the new one is moved into
 * place last. Blocking.
 */
internal fun replaceFile(file: File, content: ByteArray) {
    val tempFile = tempFileOf(file)
    Files.createDirectories(file.toPath().parent)
    FileOutputStream(tempFile).use {
        it.write(content)
        it.fd.sync()
    }
    Files.move(tempFile.toPath(), file.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
}

/** A crash while [file] is replaced can leave this file behind. */
internal fun tempFileOf(file: File) = File("${file.path}.tmp")
