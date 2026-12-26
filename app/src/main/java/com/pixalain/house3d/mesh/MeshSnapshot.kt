package com.pixalain.house3d.mesh

data class MeshSnapshot(
    val vertices: FloatArray,
    val triangles: IntArray,
    val frameCount: Int = 0
) {
    val vertexCount: Int
        get() = vertices.size / 3

    val triangleCount: Int
        get() = triangles.size / 3

    init {
        require(vertices.size % 3 == 0)
        require(triangles.size % 3 == 0)
        require(frameCount >= 0)
    }
}
