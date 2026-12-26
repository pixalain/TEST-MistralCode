package com.pixalain.house3d.mesh

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class MeshBuilderTest {
    @Test
    fun addFrameBackprojectsDepthAndCreatesTwoTriangles() {
        val builder = MeshBuilder()
        val result = builder.addFrame(planarFrame(), samplingStride = 1)
        val snapshot = builder.snapshot()

        assertEquals(4, result.acceptedPoints)
        assertEquals(4, result.totalVertices)
        assertEquals(2, result.totalTriangles)
        assertEquals(1, result.capturedFrames)
        assertArrayEquals(floatArrayOf(0f, 0f, -2f), snapshot.vertices.copyOfRange(0, 3), 0f)
        assertEquals(6, snapshot.triangles.size)
        assertTrue(normalZ(snapshot, 0) > 0f)
        assertTrue(normalZ(snapshot, 1) > 0f)
    }

    @Test
    fun identicalFramesAreWeldedAndTrianglesAreDeduplicated() {
        val builder = MeshBuilder()
        builder.addFrame(planarFrame(), samplingStride = 1)
        val secondResult = builder.addFrame(planarFrame(), samplingStride = 1)
        val snapshot = builder.snapshot()

        assertEquals(4, secondResult.acceptedPoints)
        assertEquals(0, secondResult.addedVertices)
        assertEquals(0, secondResult.addedTriangles)
        assertEquals(4, snapshot.vertexCount)
        assertEquals(2, snapshot.triangleCount)
        assertEquals(2, secondResult.capturedFrames)
    }

    @Test
    fun depthDiscontinuityDoesNotCreateTriangles() {
        val builder = MeshBuilder()
        val frame = planarFrame(
            depths = intArrayOf(2_000, 2_000, 2_000, 5_000)
        )
        val result = builder.addFrame(frame, samplingStride = 1)

        assertEquals(4, result.acceptedPoints)
        assertEquals(4, result.totalVertices)
        assertEquals(0, result.totalTriangles)
    }

    @Test
    fun invalidDepthsAreIgnored() {
        val builder = MeshBuilder()
        val frame = planarFrame(
            depths = intArrayOf(0, 100, 2_000, 9_000)
        )
        val result = builder.addFrame(frame, samplingStride = 1)

        assertEquals(1, result.acceptedPoints)
        assertEquals(1, result.totalVertices)
        assertEquals(0, result.totalTriangles)
    }

    @Test
    fun cameraPoseTranslatesWorldPoints() {
        val builder = MeshBuilder()
        val pose = identityPose()
        pose[12] = 10f
        pose[13] = 20f
        pose[14] = 30f
        val frame = DepthFrame(
            width = 1,
            height = 1,
            depthsMillimeters = intArrayOf(2_000),
            imageCoordinates = floatArrayOf(0f, 0f),
            focalX = 1_000f,
            focalY = 1_000f,
            principalX = 0f,
            principalY = 0f,
            cameraToWorld = pose
        )
        builder.addFrame(frame, samplingStride = 1)
        val snapshot = builder.snapshot()

        assertArrayEquals(floatArrayOf(10f, 20f, 28f), snapshot.vertices, 0.0001f)
    }

    @Test
    fun vertexLimitIsEnforced() {
        val builder = MeshBuilder(maxVertices = 2)
        val result = builder.addFrame(planarFrame(), samplingStride = 1)

        assertEquals(4, result.acceptedPoints)
        assertEquals(2, result.totalVertices)
        assertEquals(0, result.totalTriangles)
    }

    @Test
    fun clearRemovesGeometryAndFrameCount() {
        val builder = MeshBuilder()
        builder.addFrame(planarFrame(), samplingStride = 1)
        builder.clear()
        val emptySnapshot = builder.snapshot()
        val newResult = builder.addFrame(planarFrame(), samplingStride = 1)

        assertEquals(0, emptySnapshot.vertexCount)
        assertEquals(0, emptySnapshot.triangleCount)
        assertEquals(1, newResult.capturedFrames)
        assertEquals(4, newResult.totalVertices)
        assertEquals(2, newResult.totalTriangles)
    }

    @Test
    fun restoreRebuildsWeldingAndTriangleDeduplication() {
        val original = MeshBuilder()
        original.addFrame(planarFrame(), samplingStride = 1)
        val restored = MeshBuilder()
        restored.restore(original.snapshot())
        val result = restored.addFrame(planarFrame(), samplingStride = 1)

        assertEquals(0, result.addedVertices)
        assertEquals(0, result.addedTriangles)
        assertEquals(4, result.totalVertices)
        assertEquals(2, result.totalTriangles)
        assertEquals(2, result.capturedFrames)
    }

    @Test
    fun invalidRestoreDoesNotClearTheCurrentMesh() {
        val builder = MeshBuilder()
        builder.addFrame(planarFrame(), samplingStride = 1)
        val before = builder.snapshot()
        val invalid = MeshSnapshot(
            vertices = floatArrayOf(0f, 0f, 0f),
            triangles = intArrayOf(0, 1, 2),
            frameCount = 9
        )

        assertThrows(IllegalArgumentException::class.java) {
            builder.restore(invalid)
        }
        val after = builder.snapshot()
        assertEquals(before.vertexCount, after.vertexCount)
        assertEquals(before.triangleCount, after.triangleCount)
        assertEquals(before.frameCount, after.frameCount)
        assertArrayEquals(before.vertices, after.vertices, 0f)
        assertArrayEquals(before.triangles, after.triangles)
    }

    private fun planarFrame(
        depths: IntArray = intArrayOf(2_000, 2_000, 2_000, 2_000)
    ): DepthFrame {
        val imageCoordinates = floatArrayOf(
            0f, 0f,
            1f, 0f,
            0f, 1f,
            1f, 1f
        )
        return DepthFrame(
            width = 2,
            height = 2,
            depthsMillimeters = depths,
            imageCoordinates = imageCoordinates,
            focalX = 10f,
            focalY = 10f,
            principalX = 0f,
            principalY = 0f,
            cameraToWorld = identityPose()
        )
    }

    private fun identityPose(): FloatArray = floatArrayOf(
        1f, 0f, 0f, 0f,
        0f, 1f, 0f, 0f,
        0f, 0f, 1f, 0f,
        0f, 0f, 0f, 1f
    )

    private fun normalZ(snapshot: MeshSnapshot, triangleIndex: Int): Float {
        val triangleOffset = triangleIndex * 3
        val aOffset = snapshot.triangles[triangleOffset] * 3
        val bOffset = snapshot.triangles[triangleOffset + 1] * 3
        val cOffset = snapshot.triangles[triangleOffset + 2] * 3
        val abX = snapshot.vertices[bOffset] - snapshot.vertices[aOffset]
        val abY = snapshot.vertices[bOffset + 1] - snapshot.vertices[aOffset + 1]
        val acX = snapshot.vertices[cOffset] - snapshot.vertices[aOffset]
        val acY = snapshot.vertices[cOffset + 1] - snapshot.vertices[aOffset + 1]
        return abX * acY - abY * acX
    }
}
