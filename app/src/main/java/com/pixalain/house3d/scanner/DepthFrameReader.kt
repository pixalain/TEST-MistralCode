package com.pixalain.house3d.scanner

import com.google.ar.core.Coordinates2d
import com.google.ar.core.Frame
import com.pixalain.house3d.mesh.DepthFrame
import java.nio.ByteOrder

object DepthFrameReader {
    fun read(frame: Frame): DepthFrame {
        val image = frame.acquireDepthImage16Bits()
        try {
            val crop = image.cropRect
            val width = crop.width()
            val height = crop.height()
            val plane = image.planes[0]
            val buffer = plane.buffer.duplicate().order(ByteOrder.nativeOrder())
            val depths = IntArray(width * height)
            val textureCoordinates = FloatArray(width * height * 2)

            for (y in 0 until height) {
                for (x in 0 until width) {
                    val index = y * width + x
                    val byteIndex = (crop.top + y) * plane.rowStride +
                        (crop.left + x) * plane.pixelStride
                    depths[index] = buffer.getShort(byteIndex).toInt() and 0xffff
                    val coordinateIndex = index * 2
                    textureCoordinates[coordinateIndex] = (x + 0.5f) / width
                    textureCoordinates[coordinateIndex + 1] = (y + 0.5f) / height
                }
            }

            val imageCoordinates = FloatArray(textureCoordinates.size)
            frame.transformCoordinates2d(
                Coordinates2d.TEXTURE_NORMALIZED,
                textureCoordinates,
                Coordinates2d.IMAGE_PIXELS,
                imageCoordinates
            )
            val intrinsics = frame.camera.imageIntrinsics
            val focalLength = intrinsics.focalLength
            val principalPoint = intrinsics.principalPoint
            val cameraToWorld = FloatArray(16)
            frame.camera.pose.toMatrix(cameraToWorld, 0)
            return DepthFrame(
                width = width,
                height = height,
                depthsMillimeters = depths,
                imageCoordinates = imageCoordinates,
                focalX = focalLength[0],
                focalY = focalLength[1],
                principalX = principalPoint[0],
                principalY = principalPoint[1],
                cameraToWorld = cameraToWorld
            )
        } finally {
            image.close()
        }
    }
}
