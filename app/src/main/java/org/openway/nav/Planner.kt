package org.openway.nav

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

enum class RouteStatus {
    IDLE, LOADING, READY, UNAVAILABLE, CONNECTION_ERROR, INVALID_SERVER, OUTSIDE_OFFLINE_REGION, OFFLINE_ERROR
}

class Planner(application: Application) : AndroidViewModel(application) {
    var origin by mutableStateOf<Point?>(null)
        private set
    var destination by mutableStateOf<Point?>(null)
        private set
    var route by mutableStateOf<Route?>(null)
        private set
    var status by mutableStateOf(RouteStatus.IDLE)
        private set
    var server by mutableStateOf("https://valhalla1.openstreetmap.de")
        private set
    var phase by mutableStateOf(Phase.READY)
        private set
    var sample by mutableStateOf<Sample?>(null)
        private set
    var hasSavedRoute by mutableStateOf(false)
        private set
    var storageBusy by mutableStateOf(false)
        private set
    var storageMessage by mutableStateOf<String?>(null)
        private set
    private val savedRoutes = SavedRouteStore(application.noBackupFilesDir)
    private val offlineRouter = application as? OfflineRoutingProvider
    val supportsOfflineRouting: Boolean get() = offlineRouter != null
    var locallyCalculated by mutableStateOf(false)
        private set
    private var simulation: Simulation? = null
    private var request: Job? = null

    init {
        storageAction("Não foi possível verificar a rota salva.") {
            hasSavedRoute = withContext(Dispatchers.IO) { savedRoutes.exists() }
        }
    }

    fun saveRoute() {
        val origin = origin ?: return
        val destination = destination ?: return
        val route = route ?: return
        storageAction("Não foi possível salvar a rota.") {
            withContext(Dispatchers.IO) { savedRoutes.save(SavedPlan(origin, destination, route)) }
            hasSavedRoute = true
            storageMessage = "Rota salva neste aparelho."
        }
    }

    fun openSavedRoute() {
        storageAction("Não foi possível abrir a rota salva.") {
            val plan = withContext(Dispatchers.IO) { savedRoutes.read() }
            if (phase == Phase.READY) {
                invalidate()
                origin = plan.origin
                destination = plan.destination
                loadRoute(plan.route)
                storageMessage = "Rota salva aberta. Nenhum recálculo foi necessário."
            }
        }
    }

    fun deleteSavedRoute() {
        storageAction("Não foi possível remover a rota salva.") {
            withContext(Dispatchers.IO) { savedRoutes.delete() }
            hasSavedRoute = false
            storageMessage = "Rota salva removida deste aparelho."
        }
    }

    private fun storageAction(errorMessage: String, action: suspend () -> Unit) {
        if (storageBusy) return
        storageBusy = true
        storageMessage = null
        viewModelScope.launch {
            try {
                action()
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                storageMessage = errorMessage
            } finally {
                storageBusy = false
            }
        }
    }

    fun select(point: Point) {
        if (phase != Phase.READY) return
        invalidate()
        if (origin == null || destination != null) {
            origin = point
            destination = null
        } else {
            destination = point
        }
    }

    fun clear() {
        invalidate()
        origin = null
        destination = null
    }

    fun setEndpoint(value: String) {
        if (value == server) return
        invalidate()
        server = value
    }

    private fun invalidate() {
        request?.cancel()
        route = null
        status = RouteStatus.IDLE
        simulation = null
        sample = null
        phase = Phase.READY
        storageMessage = null
        locallyCalculated = false
    }

    private fun loadRoute(value: Route) {
        route = value
        simulation = Simulation(value)
        status = RouteStatus.READY
    }

    fun calculate() {
        val start = origin ?: return
        val finish = destination ?: return
        invalidate()
        val endpoint = runCatching { URI(server.trim().trimEnd('/') + "/route") }.getOrNull()
        if (endpoint == null || endpoint.scheme !in listOf("http", "https") ||
            endpoint.host == null || endpoint.userInfo != null || endpoint.query != null || endpoint.fragment != null
        ) {
            status = RouteStatus.INVALID_SERVER
            return
        }
        requestRoute { Valhalla.route(endpoint, start, finish) }
    }

    fun calculateOffline() {
        val start = origin ?: return
        val finish = destination ?: return
        val router = offlineRouter ?: return
        invalidate()
        requestRoute(local = true) { router.calculateOfflineRoute(start, finish) }
    }

    private fun requestRoute(local: Boolean = false, fetch: () -> Route) {
        status = RouteStatus.LOADING
        request = viewModelScope.launch {
            try {
                loadRoute(withContext(Dispatchers.IO) { fetch() })
                locallyCalculated = local
            } catch (_: OutsideOfflineRegion) {
                status = RouteStatus.OUTSIDE_OFFLINE_REGION
            } catch (_: RouteUnavailable) {
                status = RouteStatus.UNAVAILABLE
            } catch (_: IOException) {
                status = if (local) RouteStatus.OFFLINE_ERROR else RouteStatus.CONNECTION_ERROR
            } catch (_: JSONException) {
                status = RouteStatus.UNAVAILABLE
            } catch (_: IllegalArgumentException) {
                status = RouteStatus.UNAVAILABLE
            } catch (_: IllegalStateException) {
                status = RouteStatus.UNAVAILABLE
            }
        }
    }

    fun start() = update { start() }
    fun pause() = update { pause() }
    fun resume() = update { resume() }
    fun end() = update { end() }
    fun advance(seconds: Double) = update { advance(seconds) }

    private fun update(action: Simulation.() -> Unit) {
        val current = simulation ?: return
        current.action()
        phase = current.phase
        sample = if (phase == Phase.READY) null else current.sample()
    }
}

private object Valhalla {
    fun route(endpoint: URI, origin: Point, destination: Point): Route {
        val request = JSONObject()
            .put("locations", JSONArray(listOf(location(origin), location(destination))))
            .put("costing", "auto")
            .put("units", "kilometers")
            .put("language", "pt-BR")
            .put("shape_format", "polyline6")
        val connection = endpoint.toURL().openConnection() as HttpURLConnection
        val response = try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 20_000
            connection.instanceFollowRedirects = false
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.outputStream.use { it.write(request.toString().toByteArray(Charsets.UTF_8)) }
            when (connection.responseCode) {
                200 -> connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                400, 404, 422 -> throw RouteUnavailable()
                else -> throw IOException("Valhalla HTTP ${connection.responseCode}")
            }
        } finally {
            connection.disconnect()
        }
        val trip = JSONObject(response).getJSONObject("trip")
        val summary = trip.getJSONObject("summary")
        val leg = trip.getJSONArray("legs").getJSONObject(0)
        val steps = leg.getJSONArray("maneuvers")
        return Route(
            decodePolyline6(leg.getString("shape")),
            summary.getDouble("length"),
            summary.getDouble("time"),
            List(steps.length()) { index ->
                val step = steps.getJSONObject(index)
                Maneuver(
                    step.getString("instruction"),
                    step.getInt("begin_shape_index"),
                    step.getInt("end_shape_index"),
                    step.getDouble("time"),
                )
            },
        )
    }

    private fun location(point: Point) = JSONObject().put("lat", point.lat).put("lon", point.lon)
}
