package org.openway.nav.car

import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.car.app.AppManager
import androidx.car.app.CarAppService
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.Distance
import androidx.car.app.model.MessageTemplate
import androidx.car.app.model.Template
import androidx.car.app.navigation.NavigationManager
import androidx.car.app.navigation.NavigationManagerCallback
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.car.app.navigation.model.RoutingInfo
import androidx.car.app.navigation.model.Step
import androidx.car.app.validation.HostValidator
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import org.json.JSONObject
import org.openway.nav.Maneuver
import org.openway.nav.Phase
import org.openway.nav.Route
import org.openway.nav.Simulation
import org.openway.nav.decodePolyline6
import org.openway.nav.positionSource

class OpenWayCarService : CarAppService() {
    override fun createHostValidator(): HostValidator =
        if (BuildConfig.DEBUG) HostValidator.ALLOW_ALL_HOSTS_VALIDATOR else HostValidator.Builder(this).build()

    override fun onCreateSession(): Session = object : Session() {
        override fun onCreateScreen(intent: Intent): Screen = DemoScreen(carContext)
    }
}

private class DemoScreen(context: CarContext) : Screen(context), DefaultLifecycleObserver {
    private val route = loadRoute()
    private val simulation = Simulation(route)
    private val surface = DemoSurface(route)
    private val appManager = carContext.getCarService(AppManager::class.java)
    private val navigation = carContext.getCarService(NavigationManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var guidanceStarted = false
    private var lastTick = 0L
    private var lastTemplate = 0L

    private val ticker = object : Runnable {
        override fun run() {
            if (simulation.phase != Phase.RUNNING) return
            val now = SystemClock.elapsedRealtime()
            simulation.advance((now - lastTick) / 100.0)
            lastTick = now
            updateSurface()
            if (simulation.phase == Phase.ARRIVED || now - lastTemplate >= 1_000) {
                lastTemplate = now
                invalidate()
            }
            if (simulation.phase == Phase.RUNNING) handler.postDelayed(this, 200)
        }
    }

    init { lifecycle.addObserver(this) }

    override fun onStart(owner: LifecycleOwner) {
        appManager.setSurfaceCallback(surface)
        navigation.setNavigationManagerCallback(object : NavigationManagerCallback {
            override fun onStopNavigation() { end() }
        })
    }

    override fun onStop(owner: LifecycleOwner) {
        if (simulation.phase == Phase.RUNNING) pause()
        appManager.setSurfaceCallback(null)
    }

    override fun onDestroy(owner: LifecycleOwner) {
        handler.removeCallbacks(ticker)
        stopGuidance()
        navigation.clearNavigationManagerCallback()
    }

    override fun onGetTemplate(): Template {
        val phase = simulation.phase
        if (phase == Phase.READY) {
            return MessageTemplate.Builder("Posição Galileo indisponível. Prévia de um trajeto gravado em São Paulo; não é orientação ao vivo.")
                .setTitle("OpenWay Nav")
                .setHeaderAction(Action.APP_ICON)
                .addAction(action("Simular trajeto") { start() })
                .build()
        }

        val sample = simulation.sample()
        val actions = ActionStrip.Builder()
        if (phase == Phase.RUNNING) actions.addAction(action("Pausar", ::pause))
        if (phase == Phase.PAUSED) actions.addAction(action("Retomar", ::resume))
        actions.addAction(action("Encerrar", ::end))

        val cue = when (phase) {
            Phase.ARRIVED -> "Chegada simulada"
            Phase.PAUSED -> "Simulação pausada"
            else -> sample.instruction
        }
        val step = Step.Builder(cue).setRoad(positionSource(phase).label).build()
        val info = RoutingInfo.Builder()
            .setCurrentStep(step, Distance.create(sample.metersToManeuver, Distance.UNIT_METERS))
            .build()
        return NavigationTemplate.Builder()
            .setNavigationInfo(info)
            .setActionStrip(actions.build())
            .build()
    }

    private fun start() {
        navigation.navigationStarted()
        guidanceStarted = true
        simulation.start()
        updateSurface()
        schedule()
        invalidate()
    }

    private fun pause() {
        handler.removeCallbacks(ticker)
        simulation.pause()
        updateSurface()
        invalidate()
    }

    private fun resume() {
        simulation.resume()
        updateSurface()
        schedule()
        invalidate()
    }

    private fun end() {
        handler.removeCallbacks(ticker)
        simulation.end()
        surface.update(null, Phase.READY)
        stopGuidance()
        invalidate()
    }

    private fun updateSurface() = surface.update(simulation.sample(), simulation.phase)

    private fun stopGuidance() {
        if (!guidanceStarted) return
        guidanceStarted = false
        navigation.navigationEnded()
    }

    private fun schedule() {
        handler.removeCallbacks(ticker)
        lastTick = SystemClock.elapsedRealtime()
        handler.postDelayed(ticker, 200)
    }

    private fun action(title: String, click: () -> Unit) =
        Action.Builder().setTitle(title).setOnClickListener { click() }.build()

    private fun loadRoute(): Route {
        val json = carContext.resources.openRawResource(R.raw.portfolio_route)
            .bufferedReader().use { JSONObject(it.readText()) }
        val steps = json.getJSONArray("maneuvers")
        return Route(
            decodePolyline6(json.getString("shape")), json.getDouble("kilometers"), json.getDouble("seconds"),
            List(steps.length()) {
                val step = steps.getJSONObject(it)
                Maneuver(step.getString("instruction"), step.getInt("start"), step.getInt("end"), step.getDouble("seconds"))
            },
        )
    }
}
