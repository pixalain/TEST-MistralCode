package com.pixalain.house3d.mesh

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.nio.ByteBuffer
import java.nio.ByteOrder

class MeshCodecTest {
    @Test
    fun roundTripPreservesGeometryAndFrameCount() {
        val snapshot = sampleSnapshot()
        val output = ByteArrayOutputStream()
        MeshCodec.write(snapshot, output)
        val restored = MeshCodec.read(ByteArrayInputStream(output.toByteArray()))

        assertEquals(snapshot.frameCount, restored.frameCount)
        assertEquals(snapshot.vertexCount, restored.vertexCount)
        assertEquals(snapshot.triangleCount, restored.triangleCount)
        assertArrayEquals(snapshot.vertices, restored.vertices, 0f)
        assertArrayEquals(snapshot.triangles, restored.triangles)
    }

    @Test
    fun truncatedInputIsRejected() {
        val output = ByteArrayOutputStream()
        MeshCodec.write(sampleSnapshot(), output)
        val bytes = output.toByteArray()

        assertThrows(EOFException::class.java) {
            MeshCodec.read(ByteArrayInputStream(bytes.copyOf(bytes.size - 1)))
        }
    }

    @Test
    fun trailingDataIsRejected() {
        val output = ByteArrayOutputStream()
        MeshCodec.write(sampleSnapshot(), output)
        output.write(1)

        assertThrows(IllegalArgumentException::class.java) {
            MeshCodec.read(ByteArrayInputStream(output.toByteArray()))
        }
    }

    @Test
    fun excessiveVertexCountIsRejectedBeforeAllocation() {
        val output = ByteArrayOutputStream()
        MeshCodec.write(MeshSnapshot(FloatArray(0), IntArray(0)), output)
        val bytes = output.toByteArray()
        ByteBuffer.wrap(bytes).order(ByteOrder.BIG_ENDIAN)
            .putInt(12, MeshLimits.MAX_VERTICES + 1)

        assertThrows(IllegalArgumentException::class.java) {
            MeshCodec.read(ByteArrayInputStream(bytes))
        }
    }

    private fun sampleSnapshot(): MeshSnapshot = MeshSnapshot(
        vertices = floatArrayOf(
            0f, 0f, 0f,
            0.2f, 0f, 0f,
            0f, 0.2f, 0f
        ),
        triangles = intArrayOf(0, 1, 2),
        frameCount = 7
    )
}
