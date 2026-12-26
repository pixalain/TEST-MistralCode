package com.pixalain.house3d.mesh

data class DepthFrame(
    val width: Int,
    val height: Int,
    val depthsMillimeters: IntArray,
    val imageCoordinates: FloatArray,
    val focalX: Float,
    val focalY: Float,
    val principalX: Float,
    val principalY: Float,
    val cameraToWorld: FloatArray
) {
    init {
        require(width > 0 && height > 0)
        require(depthsMillimeters.size == width * height)
        require(imageCoordinates.size == width * height * 2)
        require(cameraToWorld.size == 16)
        require(focalX > 0f && focalY > 0f)
    }
}
