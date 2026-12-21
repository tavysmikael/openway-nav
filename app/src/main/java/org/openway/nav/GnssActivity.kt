package org.openway.nav

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.location.GnssMeasurementsEvent
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.location.GnssStatusCompat
import androidx.core.location.LocationManagerCompat
import kotlinx.coroutines.delay

class GnssActivity : ComponentActivity() {
    private val manager by lazy { getSystemService(LocationManager::class.java) }
    private var requested = false
    private var resumed = false
    private var session: GnssSession? = null
    private var state by mutableStateOf(DiagnosticState())
    private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (hasPreciseLocation()) {
            startIfRequested()
        } else {
            requested = false
            state = DiagnosticState(DiagnosticStatus.PERMISSION)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requested = savedInstanceState?.getBoolean("requested") == true
        setContent {
            OpenWayTheme {
                Surface(Modifier.fillMaxSize()) {
                    DiagnosticPanel(
                        state = state,
                        onStart = ::requestDiagnostic,
                        onStop = { requested = false; stopDiagnostic() },
                        onBack = ::finish,
                        openSettings = { startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) },
                        openAppSettings = {
                            val uri = Uri.fromParts("package", packageName, null)
                            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri))
                        },
                    )
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("requested", requested)
        super.onSaveInstanceState(outState)
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        startIfRequested()
    }

    override fun onPause() {
        resumed = false
        stopDiagnostic()
        super.onPause()
    }

    private fun hasPreciseLocation(): Boolean = ContextCompat.checkSelfPermission(
        this, Manifest.permission.ACCESS_FINE_LOCATION,
    ) == PackageManager.PERMISSION_GRANTED

    private fun requestDiagnostic() {
        if (Build.VERSION.SDK_INT < 24 || manager?.allProviders?.contains(LocationManager.GPS_PROVIDER) != true) {
            state = DiagnosticState(DiagnosticStatus.UNSUPPORTED)
            return
        }
        requested = true
        if (hasPreciseLocation()) startIfRequested() else permissions.launch(
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
        )
    }

    @SuppressLint("MissingPermission")
    private fun startIfRequested() {
        if (!resumed || !requested || session != null || Build.VERSION.SDK_INT < 24) return
        if (!hasPreciseLocation()) {
            state = DiagnosticState(DiagnosticStatus.PERMISSION)
            return
        }
        val locationManager = manager ?: return
        if (!locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
            state = DiagnosticState(DiagnosticStatus.DISABLED)
            return
        }
        val active = GnssSession(locationManager, ContextCompat.getMainExecutor(this)) { state = it }
        session = active
        if (!active.start()) session = null
    }

    private fun stopDiagnostic() {
        if (Build.VERSION.SDK_INT >= 24) session?.close()
        session = null
        state = DiagnosticState()
    }
}

private enum class DiagnosticStatus { IDLE, PERMISSION, UNSUPPORTED, DISABLED, ACTIVE, ERROR }
private data class DiagnosticState(
    val status: DiagnosticStatus = DiagnosticStatus.IDLE,
    val statusRegistered: Boolean = false,
    val rawRegistered: Boolean = false,
    val satellites: List<ConstellationCount>? = null,
    val statusAt: Long? = null,
    val rawCount: Int? = null,
    val rawAt: Long? = null,
)

@RequiresApi(24)
private class GnssSession(
    private val manager: LocationManager,
    private val executor: java.util.concurrent.Executor,
    private val publish: (DiagnosticState) -> Unit,
) {
    private var closed = false
    private var state = DiagnosticState(DiagnosticStatus.ACTIVE)

    private val statusCallback = object : GnssStatusCompat.Callback() {
        override fun onSatelliteStatusChanged(status: GnssStatusCompat) {
            update {
                copy(
                    satellites = summarizeSatellites(List(status.satelliteCount) { index ->
                        Satellite(status.getConstellationType(index), status.getSvid(index), status.usedInFix(index))
                    }),
                    statusAt = SystemClock.elapsedRealtime(),
                )
            }
        }

        override fun onStopped() = update {
            copy(satellites = null, statusAt = null, rawCount = null, rawAt = null)
        }
    }

    private val measurementCallback = object : GnssMeasurementsEvent.Callback() {
        override fun onGnssMeasurementsReceived(event: GnssMeasurementsEvent) {
            update { copy(rawCount = event.measurements.size, rawAt = SystemClock.elapsedRealtime()) }
        }
    }

    private val receiver = object : LocationListener {
        // A foreground GPS request keeps the receiver active. No coordinates are read or retained.
        override fun onLocationChanged(location: Location) = Unit
        override fun onProviderDisabled(provider: String) {
            update { DiagnosticState(status = DiagnosticStatus.DISABLED) }
        }
        override fun onProviderEnabled(provider: String) {
            update {
                copy(
                    status = DiagnosticStatus.ACTIVE,
                    statusRegistered = this@GnssSession.statusRegistered,
                    rawRegistered = this@GnssSession.rawRegistered,
                )
            }
        }
        @Deprecated("Legacy LocationListener callback")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
    }

    private var statusRegistered = false
    private var rawRegistered = false

    @SuppressLint("MissingPermission")
    fun start(): Boolean =
        try {
            statusRegistered = LocationManagerCompat.registerGnssStatusCallback(manager, executor, statusCallback)
            rawRegistered = LocationManagerCompat.registerGnssMeasurementsCallback(manager, executor, measurementCallback)
            manager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1_000L, 0f, receiver, Looper.getMainLooper())
            update { copy(statusRegistered = this@GnssSession.statusRegistered, rawRegistered = this@GnssSession.rawRegistered) }
            true
        } catch (_: SecurityException) {
            close()
            publish(DiagnosticState(DiagnosticStatus.PERMISSION))
            false
        } catch (_: IllegalArgumentException) {
            close()
            publish(DiagnosticState(DiagnosticStatus.ERROR))
            false
        }

    private fun update(change: DiagnosticState.() -> DiagnosticState) {
        if (closed) return
        state = state.change()
        publish(state)
    }

    fun close() {
        if (closed) return
        closed = true
        if (statusRegistered) LocationManagerCompat.unregisterGnssStatusCallback(manager, statusCallback)
        if (rawRegistered) LocationManagerCompat.unregisterGnssMeasurementsCallback(manager, measurementCallback)
        manager.removeUpdates(receiver)
    }
}

@Composable
private fun DiagnosticPanel(
    state: DiagnosticState,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onBack: () -> Unit,
    openSettings: () -> Unit,
    openAppSettings: () -> Unit,
) {
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(state.status) {
        while (state.status == DiagnosticStatus.ACTIVE) {
            now = SystemClock.elapsedRealtime()
            delay(1_000)
        }
    }
    fun fresh(timestamp: Long?): Boolean = timestamp != null && now - timestamp < 5_000

    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TextButton(onClick = onBack) { Text("Voltar ao planejamento") }
        Text("Diagnóstico GNSS", style = MaterialTheme.typography.headlineSmall)
        Text("Posição Galileo indisponível")
        Text("O painel não calcula posição. Satélites Galileo detectados ou usados pelo Android não comprovam uma solução exclusivamente Galileo.")
        when (state.status) {
            DiagnosticStatus.IDLE -> {
                Text("A localização precisa é necessária apenas para ler o receptor enquanto este painel estiver aberto. Nenhuma coordenada é armazenada ou enviada.")
                Button(onClick = onStart) { Text("Iniciar diagnóstico") }
            }
            DiagnosticStatus.PERMISSION -> {
                Text("Permita a localização precisa para ler o receptor. O planejamento e a simulação não precisam dela.")
                Button(onClick = onStart) { Text("Tentar novamente") }
                TextButton(onClick = openAppSettings) { Text("Abrir permissões do aplicativo") }
            }
            DiagnosticStatus.UNSUPPORTED -> Text("Requer um receptor GNSS e Android 7.0 ou superior.")
            DiagnosticStatus.DISABLED -> {
                Text("O provedor GNSS está desativado.")
                Button(onClick = openSettings) { Text("Abrir configurações de localização") }
                OutlinedButton(onClick = onStop) { Text("Encerrar diagnóstico") }
            }
            DiagnosticStatus.ERROR -> {
                Text("Não foi possível iniciar o receptor.")
                OutlinedButton(onClick = onStop) { Text("Encerrar diagnóstico") }
            }
            DiagnosticStatus.ACTIVE -> {
                Text("Constelações", style = MaterialTheme.typography.titleMedium)
                val counts = state.satellites?.takeIf { fresh(state.statusAt) }
                when {
                    !state.statusRegistered -> Text("O sistema não aceitou o monitoramento de satélites.")
                    counts == null -> Text("Aguardando dados recentes dos satélites.")
                    counts.isEmpty() -> Text("Nenhum satélite detectado no último relatório.")
                    else -> counts.forEach {
                        Text("${constellationName(it.constellation)}: ${it.detected} detectados · ${it.usedInFix} usados na última solução reportada pelo Android")
                    }
                }

                Text("Medições brutas", style = MaterialTheme.typography.titleMedium)
                Text(when {
                    !state.rawRegistered -> "O sistema não aceitou o monitoramento de medições."
                    !fresh(state.rawAt) -> "Nenhum lote recente recebido; o receptor pode não disponibilizar medições."
                    state.rawCount == 0 -> "O último lote não continha medições."
                    else -> "${state.rawCount} medições recebidas no último lote. Não são uma posição."
                })
                OutlinedButton(onClick = onStop) { Text("Encerrar diagnóstico") }
            }
        }
    }
}

private fun constellationName(constellation: Int): String = when (constellation) {
    GnssStatusCompat.CONSTELLATION_GPS -> "GPS"
    GnssStatusCompat.CONSTELLATION_GLONASS -> "GLONASS"
    GnssStatusCompat.CONSTELLATION_GALILEO -> "Galileo"
    GnssStatusCompat.CONSTELLATION_BEIDOU -> "BeiDou"
    GnssStatusCompat.CONSTELLATION_QZSS -> "QZSS"
    GnssStatusCompat.CONSTELLATION_SBAS -> "SBAS"
    GnssStatusCompat.CONSTELLATION_IRNSS -> "NavIC"
    else -> "Desconhecida ($constellation)"
}
