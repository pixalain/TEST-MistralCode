package com.pixalain.house3d.scanner

import android.app.Activity
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.util.Log
import com.google.ar.core.Config
import com.google.ar.core.Session
import com.google.ar.core.TrackingState
import com.google.ar.core.exceptions.CameraNotAvailableException
import com.google.ar.core.exceptions.NotYetAvailableException
import com.pixalain.house3d.R
import com.pixalain.house3d.mesh.MeshBuilder
import com.pixalain.house3d.mesh.MeshSnapshot
import com.pixalain.house3d.rendering.CameraBackgroundRenderer
import com.pixalain.house3d.rendering.PointCloudRenderer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

class ScanRenderer(
    private val activity: Activity,
    private val listener: Listener,
    initialSnapshot: MeshSnapshot? = null
) : GLSurfaceView.Renderer {
    interface Listener {
        fun onReady()
        fun onStats(vertices: Int, triangles: Int, frames: Int)
        fun onTrackingChanged(tracking: Boolean)
        fun onError(message: String)
    }

    private val meshBuilder = MeshBuilder()

    init {
        initialSnapshot?.let(meshBuilder::restore)
    }

    private var session: Session? = null
    private var backgroundRenderer: CameraBackgroundRenderer? = null
    private var pointCloudRenderer: PointCloudRenderer? = null
    private var sessionResumed = false
    private var lastCaptureTimestamp = 0L
    private var lastTracking: Boolean? = null
    private var failed = false

    @Volatile
    var resumeRequested = false

    @Volatile
    var recording = false
        set(value) {
            field = value
            if (value) {
                lastCaptureTimestamp = 0L
            }
        }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(0.03f, 0.04f, 0.06f, 1f)
        failed = false
        session?.close()
        session = null
        sessionResumed = false
        lastTracking = null
        try {
            val background = CameraBackgroundRenderer()
            val pointCloud = PointCloudRenderer()
            backgroundRenderer = background
            pointCloudRenderer = pointCloud
            pointCloud.updateVertices(meshBuilder.vertexSnapshot())
            val newSession = Session(activity)
            if (!newSession.isDepthModeSupported(Config.DepthMode.AUTOMATIC)) {
                newSession.close()
                fail(activity.getString(R.string.error_depth_unsupported))
                return
            }
            val sessionConfig = Config(newSession)
            sessionConfig.depthMode = Config.DepthMode.AUTOMATIC
            sessionConfig.focusMode = Config.FocusMode.AUTO
            sessionConfig.updateMode = Config.UpdateMode.BLOCKING
            newSession.configure(sessionConfig)
            newSession.setCameraTextureName(background.textureId())
            session = newSession
            listener.onReady()
        } catch (error: Exception) {
            Log.e(TAG, "Unable to initialize ARCore", error)
            fail(activity.getString(R.string.error_arcore_initialization))
        }
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
    }

    override fun onDrawFrame(gl: GL10?) {
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        if (failed) {
            return
        }
        val currentSession = session ?: return
        try {
            if (resumeRequested && !sessionResumed) {
                currentSession.resume()
                sessionResumed = true
            }
            if (!sessionResumed) {
                return
            }
            val frame = currentSession.update()
            val camera = frame.camera
            val tracking = camera.trackingState == TrackingState.TRACKING
            if (lastTracking != tracking) {
                lastTracking = tracking
                listener.onTrackingChanged(tracking)
            }
            backgroundRenderer?.draw(frame)

            if (recording && tracking &&
                frame.timestamp - lastCaptureTimestamp >= CAPTURE_INTERVAL_NANOS
            ) {
                lastCaptureTimestamp = frame.timestamp
                try {
                    val depthFrame = DepthFrameReader.read(frame)
                    val result = meshBuilder.addFrame(depthFrame, SAMPLING_STRIDE)
                    pointCloudRenderer?.updateVertices(meshBuilder.vertexSnapshot())
                    listener.onStats(
                        result.totalVertices,
                        result.totalTriangles,
                        result.capturedFrames
                    )
                } catch (_: NotYetAvailableException) {
                }
            }
            if (tracking) {
                pointCloudRenderer?.draw(camera)
            }
        } catch (error: CameraNotAvailableException) {
            Log.e(TAG, "Camera unavailable", error)
            fail(activity.getString(R.string.error_camera_unavailable))
        } catch (error: Exception) {
            Log.e(TAG, "Unable to process ARCore frame", error)
            fail(activity.getString(R.string.error_frame_processing))
        }
    }

    fun reset() {
        recording = false
        meshBuilder.clear()
        pointCloudRenderer?.updateVertices(FloatArray(0))
        listener.onStats(0, 0, 0)
    }

    fun snapshot(): MeshSnapshot = meshBuilder.snapshot()

    fun pauseSession() {
        resumeRequested = false
        recording = false
        if (sessionResumed) {
            session?.pause()
            sessionResumed = false
        }
    }

    fun close() {
        resumeRequested = false
        recording = false
        session?.close()
        session = null
        sessionResumed = false
    }

    private fun fail(message: String) {
        if (failed) {
            return
        }
        failed = true
        recording = false
        listener.onError(message)
    }

    private companion object {
        const val TAG = "HOUSE3D"
        const val CAPTURE_INTERVAL_NANOS = 700_000_000L
        const val SAMPLING_STRIDE = 3
    }
}
