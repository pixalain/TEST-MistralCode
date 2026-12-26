package com.pixalain.house3d.rendering

import android.opengl.GLES20
import android.opengl.Matrix
import com.google.ar.core.Camera
import java.nio.FloatBuffer

class PointCloudRenderer {
    private val program = ShaderProgram.create(VERTEX_SHADER, FRAGMENT_SHADER)
    private val positionHandle = GLES20.glGetAttribLocation(program, "aPosition")
    private val viewProjectionHandle = GLES20.glGetUniformLocation(program, "uViewProjection")
    private val colorHandle = GLES20.glGetUniformLocation(program, "uColor")
    private val projectionMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val viewProjectionMatrix = FloatArray(16)
    private var vertexBuffer: FloatBuffer? = null
    private var vertexCount = 0

    fun updateVertices(vertices: FloatArray) {
        vertexCount = vertices.size / 3
        vertexBuffer = if (vertexCount == 0) null else ShaderProgram.floatBuffer(vertices)
    }

    fun draw(camera: Camera) {
        val buffer = vertexBuffer ?: return
        camera.getProjectionMatrix(projectionMatrix, 0, 0.05f, 50f)
        camera.getViewMatrix(viewMatrix, 0)
        Matrix.multiplyMM(viewProjectionMatrix, 0, projectionMatrix, 0, viewMatrix, 0)
        GLES20.glUseProgram(program)
        GLES20.glUniformMatrix4fv(viewProjectionHandle, 1, false, viewProjectionMatrix, 0)
        GLES20.glUniform4f(colorHandle, 0.2f, 0.9f, 1f, 0.9f)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        buffer.position(0)
        GLES20.glEnableVertexAttribArray(positionHandle)
        GLES20.glVertexAttribPointer(positionHandle, 3, GLES20.GL_FLOAT, false, 12, buffer)
        GLES20.glDrawArrays(GLES20.GL_POINTS, 0, vertexCount)
        GLES20.glDisableVertexAttribArray(positionHandle)
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glUseProgram(0)
    }

    fun release() {
        GLES20.glDeleteProgram(program)
    }

    private companion object {
        const val VERTEX_SHADER = """
            attribute vec3 aPosition;
            uniform mat4 uViewProjection;
            void main() {
                gl_Position = uViewProjection * vec4(aPosition, 1.0);
                gl_PointSize = 4.0;
            }
        """

        const val FRAGMENT_SHADER = """
            precision mediump float;
            uniform vec4 uColor;
            void main() {
                gl_FragColor = uColor;
            }
        """
    }
}
