package com.pixalain.house3d.mesh

import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

class MeshBuilder(
    private val voxelSizeMeters: Float = 0.025f,
    private val minDepthMeters: Float = 0.35f,
    private val maxDepthMeters: Float = 6f,
    private val maxEdgeMeters: Float = 0.35f,
    private val maxVertices: Int = MeshLimits.MAX_VERTICES,
    private val maxTriangles: Int = MeshLimits.MAX_TRIANGLES
) {
    private data class VoxelKey(val x: Int, val y: Int, val z: Int)
    private data class TriangleKey(val a: Int, val b: Int, val c: Int)

    private var vertices = FloatArray(INITIAL_VERTEX_CAPACITY * 3)
    private var triangles = IntArray(INITIAL_TRIANGLE_CAPACITY * 3)
    private var vertexCount = 0
    private var triangleCount = 0
    private var capturedFrames = 0
    private val vertexLookup = HashMap<VoxelKey, Int>()
    private val triangleKeys = HashSet<TriangleKey>()

    init {
        require(voxelSizeMeters > 0f)
        require(minDepthMeters > 0f && maxDepthMeters > minDepthMeters)
        require(maxEdgeMeters > 0f)
        require(maxVertices > 0 && maxTriangles > 0)
    }

    @Synchronized
    fun addFrame(frame: DepthFrame, samplingStride: Int = 3): CaptureResult {
        require(samplingStride > 0)
        val initialVertexCount = vertexCount
        val initialTriangleCount = triangleCount
        val sampleWidth = (frame.width + samplingStride - 1) / samplingStride
        val sampleHeight = (frame.height + samplingStride - 1) / samplingStride
        val sampleCount = sampleWidth * sampleHeight
        val vertexIndices = IntArray(sampleCount) { -1 }
        val points = FloatArray(sampleCount * 3)
        val cameraDepths = FloatArray(sampleCount)
        var acceptedPoints = 0

        for (sampleY in 0 until sampleHeight) {
            val y = sampleY * samplingStride
            for (sampleX in 0 until sampleWidth) {
                val x = sampleX * samplingStride
                val sourceIndex = y * frame.width + x
                val depthMillimeters = frame.depthsMillimeters[sourceIndex]
                val depthMeters = depthMillimeters * 0.001f
                if (depthMeters < minDepthMeters || depthMeters > maxDepthMeters) {
                    continue
                }

                val coordinateIndex = sourceIndex * 2
                val imageX = frame.imageCoordinates[coordinateIndex]
                val imageY = frame.imageCoordinates[coordinateIndex + 1]
                if (!imageX.isFinite() || !imageY.isFinite()) {
                    continue
                }

                val cameraX = (imageX - frame.principalX) / frame.focalX * depthMeters
                val cameraY = -(imageY - frame.principalY) / frame.focalY * depthMeters
                val cameraZ = -depthMeters
                val worldX = transformX(frame.cameraToWorld, cameraX, cameraY, cameraZ)
                val worldY = transformY(frame.cameraToWorld, cameraX, cameraY, cameraZ)
                val worldZ = transformZ(frame.cameraToWorld, cameraX, cameraY, cameraZ)
                if (!worldX.isFinite() || !worldY.isFinite() || !worldZ.isFinite()) {
                    continue
                }

                val sampleIndex = sampleY * sampleWidth + sampleX
                val pointIndex = sampleIndex * 3
                points[pointIndex] = worldX
                points[pointIndex + 1] = worldY
                points[pointIndex + 2] = worldZ
                cameraDepths[sampleIndex] = depthMeters
                vertexIndices[sampleIndex] = findOrCreateVertex(worldX, worldY, worldZ)
                acceptedPoints++
            }
        }

        if (acceptedPoints > 0) {
            capturedFrames++
        }

        for (sampleY in 0 until sampleHeight - 1) {
            for (sampleX in 0 until sampleWidth - 1) {
                val topLeft = sampleY * sampleWidth + sampleX
                val topRight = topLeft + 1
                val bottomLeft = topLeft + sampleWidth
                val bottomRight = bottomLeft + 1
                if (vertexIndices[topLeft] < 0 || vertexIndices[topRight] < 0 ||
                    vertexIndices[bottomLeft] < 0 || vertexIndices[bottomRight] < 0
                ) {
                    continue
                }
                if (!canConnect(points, cameraDepths, topLeft, topRight) ||
                    !canConnect(points, cameraDepths, topLeft, bottomLeft) ||
                    !canConnect(points, cameraDepths, topRight, bottomRight) ||
                    !canConnect(points, cameraDepths, bottomLeft, bottomRight) ||
                    !canConnect(points, cameraDepths, topLeft, bottomRight) ||
                    !canConnect(points, cameraDepths, topRight, bottomLeft)
                ) {
                    continue
                }

                addTriangle(
                    vertexIndices[topLeft],
                    vertexIndices[bottomLeft],
                    vertexIndices[topRight]
                )
                addTriangle(
                    vertexIndices[topRight],
                    vertexIndices[bottomLeft],
                    vertexIndices[bottomRight]
                )
            }
        }

        return CaptureResult(
            acceptedPoints = acceptedPoints,
            addedVertices = vertexCount - initialVertexCount,
            addedTriangles = triangleCount - initialTriangleCount,
            totalVertices = vertexCount,
            totalTriangles = triangleCount,
            capturedFrames = capturedFrames
        )
    }

    @Synchronized
    fun snapshot(): MeshSnapshot = MeshSnapshot(
        vertices = vertices.copyOf(vertexCount * 3),
        triangles = triangles.copyOf(triangleCount * 3),
        frameCount = capturedFrames
    )

    @Synchronized
    fun restore(snapshot: MeshSnapshot) {
        validateSnapshot(snapshot)
        clear()
        ensureVertexCapacity(snapshot.vertexCount)
        ensureTriangleCapacity(snapshot.triangleCount)
        snapshot.vertices.copyInto(vertices)
        snapshot.triangles.copyInto(triangles)
        for (index in 0 until snapshot.vertexCount) {
            val offset = index * 3
            val key = voxelKey(
                snapshot.vertices[offset],
                snapshot.vertices[offset + 1],
                snapshot.vertices[offset + 2]
            )
            if (!vertexLookup.containsKey(key)) {
                vertexLookup[key] = index
            }
        }
        for (offset in snapshot.triangles.indices step 3) {
            triangleKeys.add(
                orderedTriangleKey(
                    snapshot.triangles[offset],
                    snapshot.triangles[offset + 1],
                    snapshot.triangles[offset + 2]
                )
            )
        }
        vertexCount = snapshot.vertexCount
        triangleCount = snapshot.triangleCount
        capturedFrames = snapshot.frameCount
    }

    @Synchronized
    fun vertexSnapshot(): FloatArray = vertices.copyOf(vertexCount * 3)

    @Synchronized
    fun clear() {
        vertexCount = 0
        triangleCount = 0
        capturedFrames = 0
        vertexLookup.clear()
        triangleKeys.clear()
    }

    private fun findOrCreateVertex(x: Float, y: Float, z: Float): Int {
        val key = voxelKey(x, y, z)
        vertexLookup[key]?.let { return it }
        if (vertexCount >= maxVertices) {
            return -1
        }
        ensureVertexCapacity(vertexCount + 1)
        val index = vertexCount
        val offset = index * 3
        vertices[offset] = x
        vertices[offset + 1] = y
        vertices[offset + 2] = z
        vertexCount++
        vertexLookup[key] = index
        return index
    }

    private fun voxelKey(x: Float, y: Float, z: Float): VoxelKey = VoxelKey(
        floor(x / voxelSizeMeters).toInt(),
        floor(y / voxelSizeMeters).toInt(),
        floor(z / voxelSizeMeters).toInt()
    )

    private fun ensureVertexCapacity(requiredVertices: Int) {
        val requiredSize = requiredVertices * 3
        if (requiredSize <= vertices.size) {
            return
        }
        var newSize = vertices.size
        while (newSize < requiredSize) {
            newSize = min(newSize * 2, maxVertices * 3)
        }
        vertices = vertices.copyOf(newSize)
    }

    private fun ensureTriangleCapacity(requiredTriangles: Int) {
        val requiredSize = requiredTriangles * 3
        if (requiredSize <= triangles.size) {
            return
        }
        var newSize = triangles.size
        while (newSize < requiredSize) {
            newSize = min(newSize * 2, maxTriangles * 3)
        }
        triangles = triangles.copyOf(newSize)
    }

    private fun canConnect(
        points: FloatArray,
        depths: FloatArray,
        first: Int,
        second: Int
    ): Boolean {
        val firstOffset = first * 3
        val secondOffset = second * 3
        val deltaX = points[firstOffset] - points[secondOffset]
        val deltaY = points[firstOffset + 1] - points[secondOffset + 1]
        val deltaZ = points[firstOffset + 2] - points[secondOffset + 2]
        val distanceSquared = deltaX * deltaX + deltaY * deltaY + deltaZ * deltaZ
        if (distanceSquared > maxEdgeMeters * maxEdgeMeters) {
            return false
        }
        val depthDelta = kotlin.math.abs(depths[first] - depths[second])
        val allowedDelta = max(0.08f, min(depths[first], depths[second]) * 0.12f)
        return depthDelta <= allowedDelta
    }

    private fun addTriangle(a: Int, b: Int, c: Int) {
        if (a == b || b == c || a == c || triangleCount >= maxTriangles) {
            return
        }
        if (!triangleKeys.add(orderedTriangleKey(a, b, c))) {
            return
        }

        val aOffset = a * 3
        val bOffset = b * 3
        val cOffset = c * 3
        val abX = vertices[bOffset] - vertices[aOffset]
        val abY = vertices[bOffset + 1] - vertices[aOffset + 1]
        val abZ = vertices[bOffset + 2] - vertices[aOffset + 2]
        val acX = vertices[cOffset] - vertices[aOffset]
        val acY = vertices[cOffset + 1] - vertices[aOffset + 1]
        val acZ = vertices[cOffset + 2] - vertices[aOffset + 2]
        val normalX = abY * acZ - abZ * acY
        val normalY = abZ * acX - abX * acZ
        val normalZ = abX * acY - abY * acX
        val areaSquared = normalX * normalX + normalY * normalY + normalZ * normalZ
        if (areaSquared <= 1e-14f) {
            return
        }

        ensureTriangleCapacity(triangleCount + 1)
        val offset = triangleCount * 3
        triangles[offset] = a
        triangles[offset + 1] = b
        triangles[offset + 2] = c
        triangleCount++
    }

    private fun orderedTriangleKey(a: Int, b: Int, c: Int): TriangleKey {
        val minimum = min(a, min(b, c))
        val maximum = max(a, max(b, c))
        val middle = a + b + c - minimum - maximum
        return TriangleKey(minimum, middle, maximum)
    }

    private fun validateSnapshot(snapshot: MeshSnapshot) {
        require(snapshot.vertexCount <= maxVertices)
        require(snapshot.triangleCount <= maxTriangles)
        require(snapshot.frameCount <= MeshLimits.MAX_FRAMES)
        for (vertex in snapshot.vertices) {
            require(vertex.isFinite())
        }
        val keys = HashSet<TriangleKey>()
        for (offset in snapshot.triangles.indices step 3) {
            val a = snapshot.triangles[offset]
            val b = snapshot.triangles[offset + 1]
            val c = snapshot.triangles[offset + 2]
            require(a >= 0 && b >= 0 && c >= 0)
            require(a < snapshot.vertexCount && b < snapshot.vertexCount && c < snapshot.vertexCount)
            require(a != b && b != c && a != c)
            require(keys.add(orderedTriangleKey(a, b, c)))
            require(areaSquared(snapshot.vertices, a, b, c) > 1e-14f)
        }
    }

    private fun areaSquared(vertices: FloatArray, a: Int, b: Int, c: Int): Float {
        val aOffset = a * 3
        val bOffset = b * 3
        val cOffset = c * 3
        val abX = vertices[bOffset] - vertices[aOffset]
        val abY = vertices[bOffset + 1] - vertices[aOffset + 1]
        val abZ = vertices[bOffset + 2] - vertices[aOffset + 2]
        val acX = vertices[cOffset] - vertices[aOffset]
        val acY = vertices[cOffset + 1] - vertices[aOffset + 1]
        val acZ = vertices[cOffset + 2] - vertices[aOffset + 2]
        val normalX = abY * acZ - abZ * acY
        val normalY = abZ * acX - abX * acZ
        val normalZ = abX * acY - abY * acX
        return normalX * normalX + normalY * normalY + normalZ * normalZ
    }

    private fun transformX(matrix: FloatArray, x: Float, y: Float, z: Float): Float =
        matrix[0] * x + matrix[4] * y + matrix[8] * z + matrix[12]

    private fun transformY(matrix: FloatArray, x: Float, y: Float, z: Float): Float =
        matrix[1] * x + matrix[5] * y + matrix[9] * z + matrix[13]

    private fun transformZ(matrix: FloatArray, x: Float, y: Float, z: Float): Float =
        matrix[2] * x + matrix[6] * y + matrix[10] * z + matrix[14]

    private companion object {
        const val INITIAL_VERTEX_CAPACITY = 4_096
        const val INITIAL_TRIANGLE_CAPACITY = 8_192
    }
}
