package com.pixalain.house3d

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.opengl.GLSurfaceView
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.ar.core.ArCoreApk
import com.google.ar.core.exceptions.UnavailableDeviceNotCompatibleException
import com.google.ar.core.exceptions.UnavailableUserDeclinedInstallationException
import com.pixalain.house3d.databinding.ActivityMainBinding
import com.pixalain.house3d.mesh.StlExporter
import com.pixalain.house3d.scanner.ScanRenderer
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding
    private var renderer: ScanRenderer? = null
    private var rendererAttached = false
    private var arCoreReady = false
    private var scannerReady = false
    private var recording = false
    private var tracking = false
    private var exporting = false
    private var vertexCount = 0
    private var triangleCount = 0
    private var frameCount = 0
    private var errorMessage: String? = null
    private var statusMessage: String? = null
    private val exportExecutor = Executors.newSingleThreadExecutor()

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            prepareArCore()
        } else {
            errorMessage = getString(R.string.error_camera_permission)
            refreshUi()
        }
    }

    private val exportLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri == null) {
            statusMessage = getString(R.string.status_export_canceled)
            refreshUi()
        } else {
            exportMesh(uri)
        }
    }

    private val scannerListener = object : ScanRenderer.Listener {
        override fun onReady() {
            runOnUiThread {
                scannerReady = true
                errorMessage = null
                statusMessage = null
                refreshUi()
            }
        }

        override fun onStats(vertices: Int, triangles: Int, frames: Int) {
            runOnUiThread {
                vertexCount = vertices
                triangleCount = triangles
                frameCount = frames
                refreshUi()
            }
        }

        override fun onTrackingChanged(tracking: Boolean) {
            runOnUiThread {
                this@MainActivity.tracking = tracking
                refreshUi()
            }
        }

        override fun onError(message: String) {
            runOnUiThread {
                scannerReady = false
                recording = false
                errorMessage = message
                refreshUi()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.recordButton.setOnClickListener { toggleRecording() }
        binding.exportButton.setOnClickListener { launchExport() }
        binding.resetButton.setOnClickListener { confirmReset() }
        refreshUi()
        if (!hasCameraPermission()) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    override fun onResume() {
        super.onResume()
        if (hasCameraPermission()) {
            prepareArCore()
        }
    }

    override fun onPause() {
        recording = false
        renderer?.pauseSession()
        if (rendererAttached) {
            binding.scannerView.onPause()
        }
        if (scannerReady) {
            statusMessage = getString(R.string.status_paused)
        }
        refreshUi()
        super.onPause()
    }

    override fun onDestroy() {
        renderer?.close()
        exportExecutor.shutdownNow()
        super.onDestroy()
    }

    private fun prepareArCore() {
        if (arCoreReady) {
            startScanner()
            return
        }
        statusMessage = getString(R.string.status_installing_arcore)
        refreshUi()
        try {
            when (ArCoreApk.getInstance().requestInstall(this, true)) {
                ArCoreApk.InstallStatus.INSTALLED -> {
                    arCoreReady = true
                    errorMessage = null
                    startScanner()
                }
                ArCoreApk.InstallStatus.INSTALL_REQUESTED -> refreshUi()
            }
        } catch (_: UnavailableUserDeclinedInstallationException) {
            errorMessage = getString(R.string.error_arcore_declined)
            refreshUi()
        } catch (_: UnavailableDeviceNotCompatibleException) {
            errorMessage = getString(R.string.error_arcore_incompatible)
            refreshUi()
        } catch (error: Exception) {
            Log.e(TAG, "Unable to prepare ARCore", error)
            errorMessage = getString(R.string.error_arcore_initialization)
            refreshUi()
        }
    }

    private fun startScanner() {
        if (!arCoreReady || !hasCameraPermission()) {
            return
        }
        if (!rendererAttached) {
            val newRenderer = ScanRenderer(this, scannerListener)
            renderer = newRenderer
            binding.scannerView.setEGLContextClientVersion(2)
            binding.scannerView.preserveEGLContextOnPause = true
            binding.scannerView.setRenderer(newRenderer)
            binding.scannerView.renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
            rendererAttached = true
        }
        statusMessage = if (scannerReady) null else getString(R.string.status_initializing)
        binding.scannerView.onResume()
        renderer?.resumeRequested = true
        refreshUi()
    }

    private fun toggleRecording() {
        val currentRenderer = renderer ?: return
        if (!scannerReady || exporting) {
            return
        }
        recording = !recording
        currentRenderer.recording = recording
        statusMessage = null
        errorMessage = null
        refreshUi()
    }

    private fun launchExport() {
        if (triangleCount == 0 || exporting) {
            return
        }
        if (recording) {
            toggleRecording()
        }
        val timestamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        exportLauncher.launch("HOUSE3D-$timestamp.stl")
    }

    private fun exportMesh(uri: Uri) {
        val currentRenderer = renderer ?: return
        exporting = true
        statusMessage = getString(R.string.status_exporting)
        refreshUi()
        exportExecutor.execute {
            try {
                val snapshot = currentRenderer.snapshot()
                val exportedTriangles = contentResolver.openOutputStream(uri, "wt")?.use { output ->
                    StlExporter.write(snapshot, output)
                } ?: throw IOException("Unable to open the selected file")
                runOnUiThread {
                    if (!isDestroyed) {
                        exporting = false
                        val exportedLabel = resources.getQuantityString(
                            R.plurals.exported_triangle_count,
                            exportedTriangles,
                            exportedTriangles
                        )
                        statusMessage = getString(
                            R.string.status_export_success,
                            exportedLabel
                        )
                        refreshUi()
                        Toast.makeText(
                            this,
                            getString(R.string.export_success_toast),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            } catch (error: Exception) {
                Log.e(TAG, "Unable to export STL", error)
                runOnUiThread {
                    if (!isDestroyed) {
                        exporting = false
                        statusMessage = getString(R.string.error_export)
                        refreshUi()
                        Toast.makeText(
                            this,
                            getString(R.string.error_export),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        }
    }

    private fun confirmReset() {
        if (vertexCount == 0 || recording || exporting) {
            return
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.reset_dialog_title)
            .setMessage(R.string.reset_dialog_message)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.confirm_reset) { _, _ ->
                recording = false
                renderer?.recording = false
                vertexCount = 0
                triangleCount = 0
                frameCount = 0
                statusMessage = getString(R.string.status_reset)
                binding.scannerView.queueEvent { renderer?.reset() }
                refreshUi()
            }
            .show()
    }

    private fun refreshUi() {
        if (!::binding.isInitialized) {
            return
        }
        binding.recordButton.isEnabled = scannerReady && !exporting
        binding.recordButton.text = getString(
            if (recording) R.string.stop else R.string.record
        )
        binding.exportButton.isEnabled = triangleCount > 0 && !recording && !exporting
        binding.resetButton.isEnabled = vertexCount > 0 && !recording && !exporting
        binding.exportProgress.visibility = if (exporting) View.VISIBLE else View.GONE
        val points = resources.getQuantityString(
            R.plurals.point_count,
            vertexCount,
            vertexCount
        )
        val triangles = resources.getQuantityString(
            R.plurals.triangle_count,
            triangleCount,
            triangleCount
        )
        val frames = resources.getQuantityString(
            R.plurals.frame_count,
            frameCount,
            frameCount
        )
        binding.statsText.text = getString(R.string.stats_format, points, triangles, frames)
        val currentError = errorMessage
        val currentStatus = statusMessage
        binding.statusText.text = currentError ?: when {
            exporting -> getString(R.string.status_exporting)
            currentStatus != null -> currentStatus
            !hasCameraPermission() -> getString(R.string.status_permission)
            !scannerReady -> getString(R.string.status_initializing)
            recording && !tracking -> getString(R.string.status_tracking_lost)
            recording -> getString(R.string.status_recording)
            triangleCount > 0 -> getString(R.string.status_scan_paused)
            else -> getString(R.string.status_ready)
        }
    }

    private fun hasCameraPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED

    private companion object {
        const val TAG = "HOUSE3D"
    }
}
