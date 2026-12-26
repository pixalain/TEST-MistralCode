package com.pixalain.house3d.mesh

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream

object MeshCodec {
    private const val MAGIC = 0x48334400
    private const val VERSION = 1

    fun write(snapshot: MeshSnapshot, output: OutputStream) {
        require(snapshot.frameCount >= 0 && snapshot.frameCount <= MeshLimits.MAX_FRAMES)
        require(snapshot.vertexCount <= MeshLimits.MAX_VERTICES)
        require(snapshot.triangleCount <= MeshLimits.MAX_TRIANGLES)
        val data = DataOutputStream(BufferedOutputStream(output))
        data.writeInt(MAGIC)
        data.writeInt(VERSION)
        data.writeInt(snapshot.frameCount)
        data.writeInt(snapshot.vertexCount)
        data.writeInt(snapshot.triangleCount)
        for (vertex in snapshot.vertices) {
            data.writeFloat(vertex)
        }
        for (index in snapshot.triangles) {
            data.writeInt(index)
        }
        data.flush()
    }

    fun read(input: InputStream): MeshSnapshot {
        val data = DataInputStream(BufferedInputStream(input))
        require(data.readInt() == MAGIC) { "Format de sauvegarde HOUSE3D invalide." }
        require(data.readInt() == VERSION) { "Version de sauvegarde HOUSE3D non prise en charge." }
        val frameCount = data.readInt()
        val vertexCount = data.readInt()
        val triangleCount = data.readInt()
        require(frameCount >= 0 && frameCount <= MeshLimits.MAX_FRAMES)
        require(vertexCount >= 0 && vertexCount <= MeshLimits.MAX_VERTICES)
        require(triangleCount >= 0 && triangleCount <= MeshLimits.MAX_TRIANGLES)
        val vertices = FloatArray(vertexCount * 3)
        val triangles = IntArray(triangleCount * 3)
        for (index in vertices.indices) {
            vertices[index] = data.readFloat()
        }
        for (index in triangles.indices) {
            triangles[index] = data.readInt()
        }
        require(data.read() == -1) { "Données inattendues après la sauvegarde HOUSE3D." }
        return MeshSnapshot(vertices, triangles, frameCount)
    }
}
