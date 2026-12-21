package com.kuilunfuzhe.monvhua.magic.vision.config

import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING

internal fun replaceUtf8(path: Path, json: String) {
    Files.createDirectories(path.parent)
    val temp = Files.createTempFile(path.parent, path.fileName.toString(), ".tmp")
    try {
        Files.writeString(temp, json)
        try {
            Files.move(temp, path, REPLACE_EXISTING, ATOMIC_MOVE)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(temp, path, REPLACE_EXISTING)
        }
    } finally {
        Files.deleteIfExists(temp)
    }
}
