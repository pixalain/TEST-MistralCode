package com.pixalain.house3d.mesh

data class CaptureResult(
    val acceptedPoints: Int,
    val addedVertices: Int,
    val addedTriangles: Int,
    val totalVertices: Int,
    val totalTriangles: Int,
    val capturedFrames: Int
)
