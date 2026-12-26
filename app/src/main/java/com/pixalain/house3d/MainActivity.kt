package com.pixalain.house3d

import android.Manifest
import android.content.ClipData
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.opengl.GLSurfaceView
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.google.ar.core.ArCoreApk
import com.google.ar.core.exceptions.UnavailableDeviceNotCompatibleException
import com.google.ar.core.exceptions.UnavailableUserDeclinedInstallationException
import com.pixalain.house3d.databinding.ActivityMainBinding
import com.pixalain.house3d.mesh.MeshBuilder
import com.pixalain.house3d.mesh.MeshSnapshot
import com.pixalain.house3d.mesh.MeshStore
import com.pixalain.house3d.mesh.StlExporter
import com.pixalain.house3d.scanner.ScanRenderer
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

class MainActivity : AppCompatActivity() {
    private enum class Operation {
        EXPORT,
        SHARE
    }

    private lateinit var binding: ActivityMainBinding
    private var renderer: ScanRenderer? = null
    private var rendererAttached = false
    private var arCoreReady = false
    private var scannerReady = false
    private var recording = false
    private var tracking = false
    private var operation: Operation? = null
    private var vertexCount = 0
    private var triangleCount = 0
    private var frameCount = 0
    private var errorMessage: String? = null
    private var statusMessage: String? = null
    private var restoredSnapshot: MeshSnapshot? = null
    private var showRestoredStatus = false
    private var restoreFailed = false
    private val ioExecutor = Executors.newSingleThreadExecutor()
    private val meshStore by lazy { MeshStore(File(filesDir, "scans")) }
    private val storageLock = Any()
    private val scanGeneration = AtomicLong(0)
    private val savePending = AtomicBoolean(false)

    @Volatile
    private var lastAutoSave = 0L

    private val isBusy: Boolean
        get() = operation != null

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
                statusMessage = when {
                    restoreFailed -> getString(R.string.error_restore)
                    showRestoredStatus -> getString(R.string.status_scan_restored)
                    else -> null
                }
                refreshUi()
            }
        }

        override fun onStats(vertices: Int, triangles: Int, frames: Int) {
            runOnUiThread {
                vertexCount = vertices
                triangleCount = triangles
                frameCount = frames
                refreshUi()
                if (recording) {
                    scheduleSave()
                }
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
                scheduleSave(force = true)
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
        binding.shareButton.setOnClickListener { shareMesh() }
        binding.resetButton.setOnClickListener { confirmReset() }
        restoreLocalScan()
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
        scheduleSave(force = true)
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
        scheduleSave(force = true)
        renderer?.close()
        ioExecutor.shutdown()
        super.onDestroy()
    }

    private fun restoreLocalScan() {
        try {
            val snapshot = meshStore.load() ?: return
            if (snapshot.vertexCount == 0) {
                return
            }
            MeshBuilder().restore(snapshot)
            restoredSnapshot = snapshot
            vertexCount = snapshot.vertexCount
            triangleCount = snapshot.triangleCount
            frameCount = snapshot.frameCount
            showRestoredStatus = true
            statusMessage = getString(R.string.status_scan_restored)
        } catch (error: Exception) {
            Log.e(TAG, "Unable to restore the local scan", error)
            restoreFailed = true
            statusMessage = getString(R.string.error_restore)
        }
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
            try {
                val newRenderer = ScanRenderer(this, scannerListener, restoredSnapshot)
                restoredSnapshot = null
                renderer = newRenderer
                binding.scannerView.setEGLContextClientVersion(2)
                binding.scannerView.preserveEGLContextOnPause = true
                binding.scannerView.setRenderer(newRenderer)
                binding.scannerView.renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
                rendererAttached = true
            } catch (error: Exception) {
                Log.e(TAG, "Unable to restore the scanner", error)
                restoredSnapshot = null
                restoreFailed = true
                vertexCount = 0
                triangleCount = 0
                frameCount = 0
                errorMessage = getString(R.string.error_restore)
                refreshUi()
                return
            }
        }
        statusMessage = when {
            !scannerReady -> getString(R.string.status_initializing)
            restoreFailed -> getString(R.string.error_restore)
            showRestoredStatus -> getString(R.string.status_scan_restored)
            else -> null
        }
        binding.scannerView.onResume()
        renderer?.resumeRequested = true
        refreshUi()
    }

    private fun toggleRecording() {
        val currentRenderer = renderer ?: return
        if (!scannerReady || isBusy) {
            return
        }
        recording = !recording
        currentRenderer.recording = recording
        statusMessage = null
        errorMessage = null
        showRestoredStatus = false
        restoreFailed = false
        if (!recording) {
            scheduleSave(force = true)
        }
        refreshUi()
    }

    private fun launchExport() {
        if (triangleCount == 0 || isBusy) {
            return
        }
        if (recording) {
            toggleRecording()
        }
        exportLauncher.launch("HOUSE3D-${timestamp()}.stl")
    }

    private fun exportMesh(uri: Uri) {
        val currentRenderer = renderer ?: return
        operation = Operation.EXPORT
        statusMessage = getString(R.string.status_exporting)
        refreshUi()
        ioExecutor.execute {
            try {
                val snapshot = currentRenderer.snapshot()
                val exportedTriangles = contentResolver.openOutputStream(uri, "wt")?.use { output ->
                    StlExporter.write(snapshot, output)
                } ?: throw IOException("Unable to open the selected file")
                runOnUiThread {
                    if (!isDestroyed) {
                        operation = null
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
                        operation = null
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

    private fun shareMesh() {
        val currentRenderer = renderer ?: return
        if (triangleCount == 0 || isBusy) {
            return
        }
        if (recording) {
            toggleRecording()
        }
        operation = Operation.SHARE
        statusMessage = getString(R.string.status_share_preparation)
        refreshUi()
        ioExecutor.execute {
            var sharedFile: File? = null
            try {
                val snapshot = currentRenderer.snapshot()
                val sharedDirectory = File(cacheDir, "shared")
                if (!sharedDirectory.exists() && !sharedDirectory.mkdirs()) {
                    throw IOException("Unable to create the share directory")
                }
                cleanupSharedFiles(sharedDirectory)
                sharedFile = File(sharedDirectory, "HOUSE3D-${timestamp()}.stl")
                sharedFile.outputStream().buffered().use { output ->
                    StlExporter.write(snapshot, output)
                }
                val uri = FileProvider.getUriForFile(
                    this,
                    "$packageName.fileprovider",
                    sharedFile
                )
                runOnUiThread {
                    if (!isDestroyed) {
                        operation = null
                        statusMessage = getString(R.string.status_share_ready)
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "application/octet-stream"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            clipData = ClipData.newUri(contentResolver, "HOUSE3D STL", uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        refreshUi()
                        startActivity(
                            Intent.createChooser(
                                shareIntent,
                                getString(R.string.share_chooser_title)
                            )
                        )
                    }
                }
            } catch (error: Exception) {
                Log.e(TAG, "Unable to share STL", error)
                sharedFile?.delete()
                runOnUiThread {
                    if (!isDestroyed) {
                        operation = null
                        statusMessage = getString(R.string.error_share)
                        refreshUi()
                        Toast.makeText(
                            this,
                            getString(R.string.error_share),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        }
    }

    private fun cleanupSharedFiles(directory: File) {
        val cutoff = System.currentTimeMillis() - SHARE_FILE_RETENTION_MILLIS
        directory.listFiles()?.forEach { file ->
            if (file.isFile && file.name.startsWith("HOUSE3D-") &&
                file.name.endsWith(".stl") && file.lastModified() < cutoff
            ) {
                file.delete()
            }
        }
    }

    private fun scheduleSave(force: Boolean = false) {
        val currentRenderer = renderer ?: return
        if (!force && SystemClock.elapsedRealtime() - lastAutoSave < AUTOSAVE_INTERVAL_MILLIS) {
            return
        }
        if (!savePending.compareAndSet(false, true)) {
            return
        }
        val generation = scanGeneration.get()
        try {
            ioExecutor.execute {
                try {
                    val snapshot = currentRenderer.snapshot()
                    synchronized(storageLock) {
                        if (scanGeneration.get() == generation && snapshot.vertexCount > 0) {
                            meshStore.save(snapshot)
                            lastAutoSave = SystemClock.elapsedRealtime()
                        }
                    }
                } catch (error: Exception) {
                    Log.e(TAG, "Unable to save the local scan", error)
                } finally {
                    savePending.set(false)
                }
            }
        } catch (_: RejectedExecutionException) {
            savePending.set(false)
        }
    }

    private fun confirmReset() {
        if (vertexCount == 0 || recording || isBusy) {
            return
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.reset_dialog_title)
            .setMessage(R.string.reset_dialog_message)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.confirm_reset) { _, _ ->
                recording = false
                renderer?.recording = false
                restoredSnapshot = null
                showRestoredStatus = false
                restoreFailed = false
                scanGeneration.incrementAndGet()
                vertexCount = 0
                triangleCount = 0
                frameCount = 0
                statusMessage = getString(R.string.status_reset)
                binding.scannerView.queueEvent { renderer?.reset() }
                ioExecutor.execute {
                    try {
                        synchronized(storageLock) {
                            meshStore.clear()
                        }
                    } catch (error: Exception) {
                        Log.e(TAG, "Unable to clear the local scan", error)
                    }
                }
                refreshUi()
            }
            .show()
    }

    private fun refreshUi() {
        if (!::binding.isInitialized) {
            return
        }
        binding.recordButton.isEnabled = scannerReady && !isBusy
        binding.recordButton.text = getString(
            if (recording) R.string.stop else R.string.record
        )
        binding.exportButton.isEnabled = triangleCount > 0 && !recording && !isBusy
        binding.shareButton.isEnabled = triangleCount > 0 && !recording && !isBusy
        binding.resetButton.isEnabled = vertexCount > 0 && !recording && !isBusy
        binding.exportProgress.visibility = if (isBusy) View.VISIBLE else View.GONE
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
        val currentOperation = operation
        binding.statusText.text = currentError ?: when {
            currentOperation == Operation.EXPORT -> getString(R.string.status_exporting)
            currentOperation == Operation.SHARE -> getString(R.string.status_share_preparation)
            currentStatus != null -> currentStatus
            !hasCameraPermission() -> getString(R.string.status_permission)
            !scannerReady -> getString(R.string.status_initializing)
            recording && !tracking -> getString(R.string.status_tracking_lost)
            recording -> getString(R.string.status_recording)
            triangleCount > 0 -> getString(R.string.status_scan_paused)
            else -> getString(R.string.status_ready)
        }
    }

    private fun timestamp(): String =
        SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())

    private fun hasCameraPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED

    private companion object {
        const val TAG = "HOUSE3D"
        const val AUTOSAVE_INTERVAL_MILLIS = 10_000L
        const val SHARE_FILE_RETENTION_MILLIS = 7 * 24 * 60 * 60 * 1000L
    }
}
