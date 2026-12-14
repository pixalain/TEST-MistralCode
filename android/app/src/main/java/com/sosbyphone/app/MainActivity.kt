package com.sosbyphone.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import android.preference.PreferenceManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import java.time.Instant

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Configuration.getInstance().load(this, PreferenceManager.getDefaultSharedPreferences(this))
        Configuration.getInstance().userAgentValue = packageName
        setContent { SosByPhoneApp() }
    }
}

private const val WORKFLOW_URL =
    "https://api.mistral.ai/v1/workflows/send-gps-position/execute"

@Composable
fun SosByPhoneApp() {
    val context = LocalContext.current
    val settings = remember { SettingsStore(context) }
    val scope = rememberCoroutineScope()

    var apiKey by remember { mutableStateOf("") }
    var token by remember { mutableStateOf("") }
    var loaded by remember { mutableStateOf(false) }
    var position by remember { mutableStateOf<GeoPoint?>(null) }
    var accuracy by remember { mutableStateOf<Float?>(null) }
    var status by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        apiKey = settings.mistralApiKey.first()
        token = settings.apiToken.first()
        loaded = true
    }

    val locationClient = remember { LocationServices.getFusedLocationProviderClient(context) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.values.all { it }) {
            scope.launch { fetchLocation(locationClient, context) { p, a -> position = p; accuracy = a } }
        } else {
            status = "Permission de localisation refusée."
        }
    }

    MaterialTheme {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("SosByPhone", style = MaterialTheme.typography.headlineMedium)

            if (loaded) {
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text("Clé API Mistral") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = token,
                    onValueChange = { token = it },
                    label = { Text("Token API (secret partagé)") },
                    modifier = Modifier.fillMaxWidth()
                )
                Button(onClick = { scope.launch { settings.save(apiKey, token) } }) {
                    Text("Enregistrer les réglages")
                }
            }

            Button(
                enabled = !sending,
                onClick = {
                    sending = true
                    status = "Localisation en cours…"
                    val granted = listOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    ).all {
                        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
                    }
                    if (granted) {
                        scope.launch {
                            fetchLocation(locationClient, context) { p, a -> position = p; accuracy = a }
                            sendPosition(context, apiKey, token, position, accuracy) { result ->
                                status = result
                                sending = false
                            }
                        }
                    } else {
                        permissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                        sending = false
                    }
                }
            ) {
                Text(if (sending) "Envoi…" else "Envoyer ma position par mail")
            }

            position?.let { p ->
                Text("Latitude : ${"%.6f".format(p.latitude)}")
                Text("Longitude : ${"%.6f".format(p.longitude)}")
                accuracy?.let { Text("Précision : ±${"%.0f".format(it)} m") }
                AndroidView(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp),
                    factory = { ctx -> MapView(ctx).apply {
                        setTileSource(TileSourceFactory.MAPNIK)
                        setMultiTouchControls(true)
                        controller.setZoom(17.0)
                        controller.setCenter(p)
                        overlays.add(Marker(this).apply {
                            this.position = p
                            title = "Ma position"
                        })
                    } }
                )
            }

            if (status.isNotEmpty()) {
                Text(status, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

private suspend fun fetchLocation(
    client: FusedLocationProviderClient,
    context: Context,
    onLocation: (GeoPoint, Float?) -> Unit
) {
    withContext(Dispatchers.Main) {
        try {
            val granted = ContextCompat.checkSelfPermission(
                context, Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
            val loc = if (granted) {
                client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null).await()
                    ?: client.lastLocation.await()
            } else {
                client.lastLocation.await()
            }
            loc?.let { onLocation(GeoPoint(it.latitude, it.longitude), it.accuracy) }
        } catch (e: SecurityException) {
            onLocation(GeoPoint(0.0, 0.0), null)
        }
    }
}

private suspend fun sendPosition(
    context: Context,
    apiKey: String,
    token: String,
    position: GeoPoint?,
    accuracy: Float?,
    onResult: (String) -> Unit
) {
    if (apiKey.isBlank() || token.isBlank()) {
        onResult("Renseignez la clé API et le token dans les réglages.")
        return
    }
    if (position == null) {
        onResult("Position GPS indisponible.")
        return
    }
    val result = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject().apply {
                put("input", JSONObject().apply {
                    put("token", token)
                    put("latitude", position.latitude)
                    put("longitude", position.longitude)
                    put("accuracy", accuracy?.toDouble() ?: JSONObject.NULL)
                    put("timestamp", Instant.now().toString())
                })
                put("wait_for_result", true)
            }
            val request = Request.Builder()
                .url(WORKFLOW_URL)
                .header("Authorization", "Bearer $apiKey")
                .header("Content-Type", "application/json")
                .post(payload.toString().toRequestBody("application/json".toMediaType()))
                .build()
            OkHttpClient().newCall(request).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (resp.isSuccessful) "✅ Email envoyé." else "❌ Erreur ${resp.code} : $body"
            }
        } catch (e: Exception) {
            "❌ Erreur réseau : ${e.message}"
        }
    }
    onResult(result)
}
