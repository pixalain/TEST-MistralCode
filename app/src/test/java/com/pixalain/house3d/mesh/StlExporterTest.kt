package com.pixalain.house3d.mesh

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class StlExporterTest {
    @Test
    fun writesBinaryStlInMillimeters() {
        val snapshot = MeshSnapshot(
            vertices = floatArrayOf(
                0f, 0f, 0f,
                0.001f, 0f, 0f,
                0f, 0.001f, 0f
            ),
            triangles = intArrayOf(0, 1, 2)
        )
        val output = ByteArrayOutputStream()
        val count = StlExporter.write(snapshot, output)
        val bytes = output.toByteArray()
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)

        assertEquals(1, count)
        assertEquals(134, bytes.size)
        assertEquals(1, buffer.getInt(80))
        assertEquals(0f, buffer.getFloat(84), 0f)
        assertEquals(0f, buffer.getFloat(88), 0f)
        assertEquals(1f, buffer.getFloat(92), 0f)
        assertEquals(1f, buffer.getFloat(108), 0f)
        assertEquals(1f, buffer.getFloat(124), 0f)
        assertEquals(0, buffer.getShort(132).toInt())
        val header = bytes.copyOfRange(0, 7).toString(Charsets.US_ASCII)
        assertEquals("HOUSE3D", header)
    }

    @Test
    fun degenerateTrianglesAreNotExported() {
        val snapshot = MeshSnapshot(
            vertices = floatArrayOf(
                0f, 0f, 0f,
                0.001f, 0f, 0f,
                0f, 0.001f, 0f
            ),
            triangles = intArrayOf(0, 1, 2, 0, 0, 1)
        )
        val output = ByteArrayOutputStream()
        val count = StlExporter.write(snapshot, output)
        val bytes = output.toByteArray()

        assertEquals(1, count)
        assertEquals(134, bytes.size)
        assertEquals(1, ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).getInt(80))
    }

    @Test
    fun customScaleIsApplied() {
        val snapshot = MeshSnapshot(
            vertices = floatArrayOf(
                0f, 0f, 0f,
                1f, 0f, 0f,
                0f, 1f, 0f
            ),
            triangles = intArrayOf(0, 1, 2)
        )
        val output = ByteArrayOutputStream()
        StlExporter.write(snapshot, output, scale = 0.5f)
        val buffer = ByteBuffer.wrap(output.toByteArray()).order(ByteOrder.LITTLE_ENDIAN)

        assertEquals(0.5f, buffer.getFloat(108), 0f)
        assertEquals(0.5f, buffer.getFloat(124), 0f)
    }

    @Test
    fun emptyMeshIsRejected() {
        val snapshot = MeshSnapshot(FloatArray(0), IntArray(0))
        val output = ByteArrayOutputStream()

        assertThrows(IllegalArgumentException::class.java) {
            StlExporter.write(snapshot, output)
        }
        assertArrayEquals(ByteArray(0), output.toByteArray())
        assertTrue(output.size() == 0)
    }
}
