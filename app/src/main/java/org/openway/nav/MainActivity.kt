package org.openway.nav

import android.os.Bundle
import android.content.Intent
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlinx.coroutines.delay
import org.maplibre.android.MapLibre

class MainActivity : ComponentActivity() {
    private val planner by viewModels<Planner>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        MapLibre.getInstance(this)
        setContent {
            OpenWayTheme {
                Surface(Modifier.fillMaxSize()) {
                    Box(Modifier.safeDrawingPadding()) { OpenWay(planner, isSystemInDarkTheme()) }
                }
            }
        }
    }
}

@Composable
internal fun OpenWayTheme(content: @Composable () -> Unit) {
    val colors = if (isSystemInDarkTheme()) {
        darkColorScheme(primary = Color(0xFF8AD5E4), onPrimary = Color(0xFF003641))
    } else {
        lightColorScheme(primary = Color(0xFF00677A), surface = Color(0xFFF5FAFB))
    }
    MaterialTheme(colorScheme = colors, content = content)
}

@Composable
private fun OpenWay(planner: Planner, dark: Boolean) {
    LaunchedEffect(planner.phase) {
        if (planner.phase != Phase.RUNNING) return@LaunchedEffect
        var last = SystemClock.elapsedRealtime()
        while (planner.phase == Phase.RUNNING) {
            delay(100)
            val now = SystemClock.elapsedRealtime()
            planner.advance((now - last) / 100.0) // Demonstração a 10×.
            last = now
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth >= 480.dp && maxWidth > maxHeight) {
            val panelWidth = (maxWidth * 0.45f).coerceAtMost(320.dp)
            Row(Modifier.fillMaxSize()) {
                RouteMap(planner, dark, Modifier.weight(1f).fillMaxHeight())
                Controls(planner, Modifier.width(panelWidth).fillMaxHeight())
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                RouteMap(planner, dark, Modifier.weight(1f).fillMaxWidth())
                Controls(planner, Modifier.weight(0.9f).fillMaxWidth())
            }
        }
    }
}

@Composable
private fun Controls(planner: Planner, modifier: Modifier) {
    Column(
        modifier.verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("OpenWay Nav", style = MaterialTheme.typography.headlineSmall)
        val phase = planner.phase
        if (phase != Phase.READY) {
            val sample = planner.sample
            Text(positionSource(phase).label, style = MaterialTheme.typography.titleMedium)
            Text(when (phase) {
                Phase.RUNNING -> "Simulação em andamento"
                Phase.PAUSED -> "Simulação pausada"
                Phase.ARRIVED -> "Chegada"
                Phase.READY -> ""
            })
            if (sample != null) {
                Text(sample.instruction, style = MaterialTheme.typography.headlineSmall)
                if (phase != Phase.ARRIVED) Text("${sample.metersToManeuver.toInt()} m até a manobra")
                LinearProgressIndicator(progress = { sample.progress }, modifier = Modifier.fillMaxWidth())
                Text("${(sample.progress * 100).toInt()}% do percurso")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (phase == Phase.RUNNING) Button(onClick = planner::pause) { Text("Pausar") }
                if (phase == Phase.PAUSED) Button(onClick = planner::resume) { Text("Retomar") }
                OutlinedButton(onClick = planner::end) { Text("Encerrar") }
            }
        } else {
            PlanningControls(planner)
        }
    }
}

@Composable
private fun PlanningControls(planner: Planner) {
    Text(positionSource(planner.phase).label)
    val context = LocalContext.current
    TextButton(onClick = { context.startActivity(Intent(context, GnssActivity::class.java)) }) {
        Text("Diagnóstico GNSS")
    }
    Text(when {
        planner.origin == null -> "Toque no mapa para marcar a origem."
        planner.destination == null -> "Toque no mapa para marcar o destino."
        else -> "Origem e destino selecionados."
    })
    val feedback = when (planner.status) {
        RouteStatus.LOADING -> "Calculando rota…"
        RouteStatus.UNAVAILABLE -> "Rota indisponível. Confira os pontos e tente novamente."
        RouteStatus.CONNECTION_ERROR -> "Erro de conexão com Valhalla. Tente novamente."
        RouteStatus.INVALID_SERVER -> "Endereço do Valhalla inválido."
        RouteStatus.OUTSIDE_OFFLINE_REGION -> "Os dois pontos precisam estar no Centro de São Paulo para calcular offline."
        RouteStatus.OFFLINE_ERROR -> "Não foi possível carregar os dados de roteamento offline."
        else -> null
    }
    feedback?.let { Text(it) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            enabled = planner.destination != null && planner.status != RouteStatus.LOADING,
            onClick = planner::calculate,
        ) {
            Text(if (planner.status in listOf(RouteStatus.UNAVAILABLE, RouteStatus.CONNECTION_ERROR))
                "Tentar novamente" else "Calcular rota")
        }
        OutlinedButton(enabled = planner.origin != null, onClick = planner::clear) { Text("Limpar") }
    }
    if (planner.supportsOfflineRouting) {
        OutlinedButton(
            enabled = planner.destination != null && planner.status != RouteStatus.LOADING,
            onClick = planner::calculateOffline,
        ) { Text("Calcular offline") }
    }
    planner.route?.let { route ->
        if (planner.locallyCalculated) Text("Rota calculada neste aparelho")
        val distance = String.format(Locale.forLanguageTag("pt-BR"), "%.1f", route.kilometers)
        Text("$distance km · ${(route.seconds / 60).toInt().coerceAtLeast(1)} min estimados")
        Button(onClick = planner::start, enabled = !planner.storageBusy) { Text("Iniciar simulação") }
        OutlinedButton(onClick = planner::saveRoute, enabled = !planner.storageBusy) { Text("Salvar rota") }
    }
    HorizontalDivider()
    Text("Disponibilidade offline", style = MaterialTheme.typography.titleMedium)
    Text(if (planner.hasSavedRoute) "Rota salva neste aparelho" else "Nenhuma rota salva")
    Text("Mapa-base offline: ${OfflineBasemap.region}")
    Text(if (planner.supportsOfflineRouting) "Recálculo offline: ${OfflineBasemap.region}"
        else "Recálculo offline: indisponível")
    if (planner.hasSavedRoute) {
        Button(onClick = planner::openSavedRoute, enabled = !planner.storageBusy) { Text("Abrir rota salva") }
        TextButton(onClick = planner::deleteSavedRoute, enabled = !planner.storageBusy) { Text("Remover rota salva") }
    }
    planner.storageMessage?.let { Text(it) }
    planner.route?.let { route ->
        Text("Manobras", style = MaterialTheme.typography.titleMedium)
        route.maneuvers.forEach { Text(it.instruction) }
    }
    var showServer by remember { mutableStateOf(false) }
    TextButton(onClick = { showServer = !showServer }) {
        Text(if (showServer) "Fechar configuração" else "Configurar Valhalla")
    }
    if (showServer) {
        OutlinedTextField(
            value = planner.server,
            onValueChange = planner::setEndpoint,
            label = { Text("Servidor Valhalla") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Text("Ao calcular, os dois pontos selecionados são enviados a esse servidor.")
    }
}
