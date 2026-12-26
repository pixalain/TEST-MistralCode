package com.pixalain.house3d.mesh

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.EOFException
import java.io.File

class MeshStoreTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun saveReplacesLoadAndClearRemoveTheLocalScan() {
        val directory = temporaryFolder.newFolder("scans")
        val store = MeshStore(directory)
        assertNull(store.load())
        store.save(sampleSnapshot(1))
        store.save(sampleSnapshot(2))
        val restored = store.load()!!

        assertEquals(2, restored.frameCount)
        assertEquals(3, restored.vertexCount)
        assertEquals(1, restored.triangleCount)
        assertFalse(File(directory, "current-scan.tmp").exists())
        store.clear()
        assertNull(store.load())
        assertTrue(directory.listFiles()?.isEmpty() == true)
    }

    @Test
    fun corruptedFileIsReported() {
        val directory = temporaryFolder.newFolder("corrupted")
        File(directory, "current-scan.h3d").writeBytes(byteArrayOf(1, 2, 3))
        val store = MeshStore(directory)

        assertThrows(EOFException::class.java) {
            store.load()
        }
    }

    private fun sampleSnapshot(frameCount: Int): MeshSnapshot = MeshSnapshot(
        vertices = floatArrayOf(
            0f, 0f, 0f,
            0.2f, 0f, 0f,
            0f, 0.2f, 0f
        ),
        triangles = intArrayOf(0, 1, 2),
        frameCount = frameCount
    )
}
