package org.openway.nav

import android.graphics.Color
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import org.maplibre.android.annotations.Marker
import org.maplibre.android.annotations.MarkerOptions
import org.maplibre.android.annotations.IconFactory
import org.maplibre.android.annotations.Polyline
import org.maplibre.android.annotations.PolylineOptions
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style

@Suppress("DEPRECATION")
@Composable
fun RouteMap(planner: Planner, dark: Boolean, modifier: Modifier) {
    val activity = LocalActivity.current as MainActivity
    val view = remember(activity) { MapView(activity).apply { onCreate(null) } }
    var map by remember(view) { mutableStateOf<MapLibreMap?>(null) }
    var styleReady by remember(view) { mutableStateOf(false) }
    var mapFailed by remember(view) { mutableStateOf(false) }
    DisposableEffect(view, activity) {
        val lifecycle = object : androidx.lifecycle.DefaultLifecycleObserver {
            override fun onStart(owner: androidx.lifecycle.LifecycleOwner) { view.onStart() }
            override fun onResume(owner: androidx.lifecycle.LifecycleOwner) { view.onResume() }
            override fun onPause(owner: androidx.lifecycle.LifecycleOwner) { view.onPause() }
            override fun onStop(owner: androidx.lifecycle.LifecycleOwner) { view.onStop() }
        }
        val callbacks = object : android.content.ComponentCallbacks2 {
            override fun onConfigurationChanged(configuration: android.content.res.Configuration) = Unit
            override fun onLowMemory() { view.onLowMemory() }
            override fun onTrimMemory(level: Int) { if (level >= 10) view.onLowMemory() }
        }
        activity.registerComponentCallbacks(callbacks)
        activity.lifecycle.addObserver(lifecycle)
        val failure = MapView.OnDidFailLoadingMapListener { mapFailed = true }
        val rendered = MapView.OnDidFinishRenderingMapListener { fully ->
            if (fully && styleReady) activity.reportFullyDrawn()
        }
        view.addOnDidFailLoadingMapListener(failure)
        view.addOnDidFinishRenderingMapListener(rendered)
        view.getMapAsync {
            it.cameraPosition = CameraPosition.Builder().target(LatLng(-23.5505, -46.6333)).zoom(13.0).build()
            it.addOnMapClickListener { point ->
                planner.select(Point(point.latitude, point.longitude))
                true
            }
            map = it
        }
        onDispose {
            activity.lifecycle.removeObserver(lifecycle)
            activity.unregisterComponentCallbacks(callbacks)
            view.removeOnDidFailLoadingMapListener(failure)
            view.removeOnDidFinishRenderingMapListener(rendered)
            if (activity.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) view.onPause()
            if (activity.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) view.onStop()
            view.onDestroy()
        }
    }
    LaunchedEffect(map, dark) {
        styleReady = false
        mapFailed = false
        val style = if (dark) "dark" else "liberty"
        map?.setStyle(Style.Builder().fromUri("https://tiles.openfreemap.org/styles/$style")) {
            styleReady = true
            mapFailed = false
        }
    }
    val ready = map.takeIf { styleReady }
    DisposableEffect(ready, planner.origin, planner.destination) {
        val markers = listOfNotNull(
            planner.origin?.let { ready?.addMarker(MarkerOptions().position(it.latLng()).title("Origem")) },
            planner.destination?.let { ready?.addMarker(MarkerOptions().position(it.latLng()).title("Destino")) },
        )
        onDispose { markers.forEach { ready?.removeAnnotation(it) } }
    }
    DisposableEffect(ready, planner.route) {
        val line: Polyline? = planner.route?.let { route ->
            val coordinates = route.shape.map(Point::latLng)
            if (coordinates.any { it != coordinates.first() }) {
                val bounds = LatLngBounds.Builder().includes(coordinates).build()
                ready?.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds, 48), 450)
            }
            ready?.addPolyline(
                PolylineOptions().addAll(coordinates).width(6f).color(Color.rgb(0, 116, 140)),
            )
        }
        onDispose { line?.let { ready?.removeAnnotation(it) } }
    }
    val inSimulation = planner.phase != Phase.READY
    val simulationIcon = remember(view) {
        val density = activity.resources.displayMetrics.density
        val size = (28 * density).toInt()
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val center = size / 2f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        Canvas(bitmap).apply {
            paint.color = Color.WHITE
            drawCircle(center, center, center - density, paint)
            paint.color = Color.rgb(0, 116, 140)
            drawCircle(center, center, center - 4 * density, paint)
        }
        IconFactory.getInstance(activity).fromBitmap(bitmap)
    }
    var simulatedMarker by remember { mutableStateOf<Marker?>(null) }
    DisposableEffect(ready, inSimulation) {
        val marker = planner.sample?.takeIf { inSimulation }?.let {
            ready?.addMarker(MarkerOptions().position(it.point.latLng()).icon(simulationIcon).title("Posição simulada"))
        }
        simulatedMarker = marker
        onDispose { marker?.let { ready?.removeAnnotation(it) }; simulatedMarker = null }
    }
    SideEffect { planner.sample?.let { simulatedMarker?.position = it.point.latLng() } }
    Box(modifier) {
        AndroidView(factory = { view }, modifier = Modifier.matchParentSize())
        Surface(Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp)) {
            Text("© OpenStreetMap · OpenFreeMap", Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                style = MaterialTheme.typography.labelSmall)
        }
        if (mapFailed || !styleReady) {
            Surface(Modifier.align(Alignment.TopCenter).padding(8.dp)) {
                Text(
                    if (mapFailed) "Não foi possível carregar o mapa." else "Carregando mapa…",
                    Modifier.padding(8.dp),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

private fun Point.latLng() = LatLng(lat, lon)
