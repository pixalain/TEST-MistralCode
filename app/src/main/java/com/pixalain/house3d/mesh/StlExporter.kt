package com.pixalain.house3d.mesh

import java.io.BufferedOutputStream
import java.io.OutputStream
import kotlin.math.min
import kotlin.math.sqrt

object StlExporter {
    private const val HEADER_SIZE = 80
    private const val DEFAULT_SCALE_TO_MILLIMETERS = 1_000f

    fun write(
        snapshot: MeshSnapshot,
        output: OutputStream,
        scale: Float = DEFAULT_SCALE_TO_MILLIMETERS
    ): Int {
        require(scale > 0f && scale.isFinite())
        val validTriangles = IntArray(snapshot.triangleCount)
        var validCount = 0
        for (triangleIndex in 0 until snapshot.triangleCount) {
            if (isValidTriangle(snapshot, triangleIndex)) {
                validTriangles[validCount] = triangleIndex
                validCount++
            }
        }
        require(validCount > 0) { "Le maillage ne contient aucun triangle exportable." }

        val bufferedOutput = BufferedOutputStream(output)
        val header = ByteArray(HEADER_SIZE)
        val title = "HOUSE3D binary STL - millimeters".toByteArray(Charsets.US_ASCII)
        title.copyInto(header, 0, 0, min(title.size, HEADER_SIZE))
        bufferedOutput.write(header)
        writeIntLittleEndian(bufferedOutput, validCount)

        for (index in 0 until validCount) {
            writeTriangle(snapshot, validTriangles[index], bufferedOutput, scale)
        }
        bufferedOutput.flush()
        return validCount
    }

    private fun isValidTriangle(snapshot: MeshSnapshot, triangleIndex: Int): Boolean {
        val triangleOffset = triangleIndex * 3
        val a = snapshot.triangles[triangleOffset]
        val b = snapshot.triangles[triangleOffset + 1]
        val c = snapshot.triangles[triangleOffset + 2]
        if (a == b || b == c || a == c ||
            a < 0 || b < 0 || c < 0 ||
            a >= snapshot.vertexCount || b >= snapshot.vertexCount || c >= snapshot.vertexCount
        ) {
            return false
        }

        val aOffset = a * 3
        val bOffset = b * 3
        val cOffset = c * 3
        if (!snapshot.vertices[aOffset].isFinite() ||
            !snapshot.vertices[aOffset + 1].isFinite() ||
            !snapshot.vertices[aOffset + 2].isFinite() ||
            !snapshot.vertices[bOffset].isFinite() ||
            !snapshot.vertices[bOffset + 1].isFinite() ||
            !snapshot.vertices[bOffset + 2].isFinite() ||
            !snapshot.vertices[cOffset].isFinite() ||
            !snapshot.vertices[cOffset + 1].isFinite() ||
            !snapshot.vertices[cOffset + 2].isFinite()
        ) {
            return false
        }

        val abX = snapshot.vertices[bOffset] - snapshot.vertices[aOffset]
        val abY = snapshot.vertices[bOffset + 1] - snapshot.vertices[aOffset + 1]
        val abZ = snapshot.vertices[bOffset + 2] - snapshot.vertices[aOffset + 2]
        val acX = snapshot.vertices[cOffset] - snapshot.vertices[aOffset]
        val acY = snapshot.vertices[cOffset + 1] - snapshot.vertices[aOffset + 1]
        val acZ = snapshot.vertices[cOffset + 2] - snapshot.vertices[aOffset + 2]
        val normalX = abY * acZ - abZ * acY
        val normalY = abZ * acX - abX * acZ
        val normalZ = abX * acY - abY * acX
        return normalX * normalX + normalY * normalY + normalZ * normalZ > 1e-14f
    }

    private fun writeTriangle(
        snapshot: MeshSnapshot,
        triangleIndex: Int,
        output: OutputStream,
        scale: Float
    ) {
        val triangleOffset = triangleIndex * 3
        val aOffset = snapshot.triangles[triangleOffset] * 3
        val bOffset = snapshot.triangles[triangleOffset + 1] * 3
        val cOffset = snapshot.triangles[triangleOffset + 2] * 3
        val aX = snapshot.vertices[aOffset] * scale
        val aY = snapshot.vertices[aOffset + 1] * scale
        val aZ = snapshot.vertices[aOffset + 2] * scale
        val bX = snapshot.vertices[bOffset] * scale
        val bY = snapshot.vertices[bOffset + 1] * scale
        val bZ = snapshot.vertices[bOffset + 2] * scale
        val cX = snapshot.vertices[cOffset] * scale
        val cY = snapshot.vertices[cOffset + 1] * scale
        val cZ = snapshot.vertices[cOffset + 2] * scale
        val abX = bX - aX
        val abY = bY - aY
        val abZ = bZ - aZ
        val acX = cX - aX
        val acY = cY - aY
        val acZ = cZ - aZ
        var normalX = abY * acZ - abZ * acY
        var normalY = abZ * acX - abX * acZ
        var normalZ = abX * acY - abY * acX
        val length = sqrt(normalX * normalX + normalY * normalY + normalZ * normalZ)
        normalX /= length
        normalY /= length
        normalZ /= length

        writeFloatLittleEndian(output, normalX)
        writeFloatLittleEndian(output, normalY)
        writeFloatLittleEndian(output, normalZ)
        writeFloatLittleEndian(output, aX)
        writeFloatLittleEndian(output, aY)
        writeFloatLittleEndian(output, aZ)
        writeFloatLittleEndian(output, bX)
        writeFloatLittleEndian(output, bY)
        writeFloatLittleEndian(output, bZ)
        writeFloatLittleEndian(output, cX)
        writeFloatLittleEndian(output, cY)
        writeFloatLittleEndian(output, cZ)
        output.write(0)
        output.write(0)
    }

    private fun writeFloatLittleEndian(output: OutputStream, value: Float) {
        writeIntLittleEndian(output, value.toRawBits())
    }

    private fun writeIntLittleEndian(output: OutputStream, value: Int) {
        output.write(value and 0xff)
        output.write(value ushr 8 and 0xff)
        output.write(value ushr 16 and 0xff)
        output.write(value ushr 24 and 0xff)
    }
}
