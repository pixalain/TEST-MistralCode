package com.pixalain.house3d.mesh

import java.io.File
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

class MeshStore(directory: File) {
    private val directory = directory.apply {
        if (!exists() && !mkdirs()) {
            throw IOException("Impossible de créer le dossier de sauvegarde HOUSE3D.")
        }
        require(isDirectory)
    }
    private val scanFile = File(this.directory, "current-scan.h3d")
    private val temporaryFile = File(this.directory, "current-scan.tmp")

    fun load(): MeshSnapshot? {
        if (!scanFile.isFile) {
            return null
        }
        return scanFile.inputStream().use { input -> MeshCodec.read(input) }
    }

    fun save(snapshot: MeshSnapshot) {
        try {
            temporaryFile.outputStream().use { output -> MeshCodec.write(snapshot, output) }
            moveIntoPlace()
        } finally {
            Files.deleteIfExists(temporaryFile.toPath())
        }
    }

    fun clear() {
        Files.deleteIfExists(scanFile.toPath())
        Files.deleteIfExists(temporaryFile.toPath())
    }

    private fun moveIntoPlace() {
        try {
            Files.move(
                temporaryFile.toPath(),
                scanFile.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(
                temporaryFile.toPath(),
                scanFile.toPath(),
                StandardCopyOption.REPLACE_EXISTING
            )
        }
    }
}
