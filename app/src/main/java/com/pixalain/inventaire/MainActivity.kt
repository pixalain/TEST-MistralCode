package com.pixalain.inventaire

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private lateinit var previewView: PreviewView
    private lateinit var recyclerView: RecyclerView
    private lateinit var countText: TextView
    private lateinit var adapter: BarcodeAdapter

    private val cameraExecutor = Executors.newSingleThreadExecutor()
    private var lastCode: String? = null
    private var lastCodeTime = 0L

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startCamera()
        } else {
            Toast.makeText(this, R.string.permission_refusee, Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        previewView = findViewById(R.id.previewView)
        recyclerView = findViewById(R.id.recyclerView)
        countText = findViewById(R.id.textCount)

        adapter = BarcodeAdapter { position ->
            adapter.removeAt(position)
            updateCount()
        }
        recyclerView.layoutManager = LinearLayoutManager(this)
        recyclerView.adapter = adapter

        findViewById<MaterialButton>(R.id.buttonClear).setOnClickListener {
            adapter.clear()
            updateCount()
        }
        findViewById<MaterialButton>(R.id.buttonCsv).setOnClickListener { exportCsv() }
        findViewById<MaterialButton>(R.id.buttonEmail).setOnClickListener { sendEmail() }

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            startCamera()
        } else {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        cameraExecutor.shutdown()
    }

    private fun startCamera() {
        val providerFuture = ProcessCameraProvider.getInstance(this)
        providerFuture.addListener({
            val provider = providerFuture.get()

            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(previewView.surfaceProvider)
            }

            val analysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()

            val scanner = BarcodeScanning.getClient()
            analysis.setAnalyzer(cameraExecutor) { imageProxy ->
                val mediaImage = imageProxy.image
                if (mediaImage != null) {
                    val image = InputImage.fromMediaImage(
                        mediaImage,
                        imageProxy.imageInfo.rotationDegrees
                    )
                    scanner.process(image)
                        .addOnSuccessListener { barcodes ->
                            for (barcode in barcodes) {
                                val code = barcode.rawValue ?: continue
                                val now = System.currentTimeMillis()
                                if (code == lastCode && now - lastCodeTime < DEBOUNCE_MS) continue
                                lastCode = code
                                lastCodeTime = now
                                runOnUiThread {
                                    adapter.add(ScannedBarcode(code, formatHeure(now)))
                                    updateCount()
                                }
                            }
                        }
                        .addOnCompleteListener { imageProxy.close() }
                } else {
                    imageProxy.close()
                }
            }

            provider.unbindAll()
            provider.bindToLifecycle(
                this,
                CameraSelector.DEFAULT_BACK_CAMERA,
                preview,
                analysis
            )
        }, ContextCompat.getMainExecutor(this))
    }

    private fun updateCount() {
        countText.text = getString(R.string.compteur, adapter.itemCount)
    }

    private fun formatHeure(millis: Long): String =
        SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()).format(Date(millis))

    private fun csvFile(): File {
        val file = File(cacheDir, "inventaire.csv")
        file.writeText(buildString {
            appendLine("code_barres;horodatage")
            adapter.items.forEach { appendLine("${it.code};${it.horodatage}") }
        })
        return file
    }

    private fun exportCsv() {
        if (adapter.itemCount == 0) {
            Toast.makeText(this, R.string.liste_vide, Toast.LENGTH_SHORT).show()
            return
        }
        val file = csvFile()
        Toast.makeText(
            this,
            getString(R.string.csv_exporte, file.name),
            Toast.LENGTH_LONG
        ).show()
    }

    private fun sendEmail() {
        if (adapter.itemCount == 0) {
            Toast.makeText(this, R.string.liste_vide, Toast.LENGTH_SHORT).show()
            return
        }
        val file = csvFile()
        val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_SUBJECT, getString(R.string.sujet_email))
            putExtra(Intent.EXTRA_TEXT, getString(R.string.corps_email, adapter.itemCount))
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(intent, getString(R.string.choisir_email)))
    }

    private companion object {
        const val DEBOUNCE_MS = 2000L
    }
}
