package org.openway.nav

import android.app.Application
import android.util.AtomicFile
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import com.valhalla.api.models.CostingModel
import com.valhalla.api.models.RouteRequest
import com.valhalla.api.models.RoutingWaypoint
import com.valhalla.api.models.ValhallaLanguages
import com.valhalla.config.models.Mjolnir
import com.valhalla.config.models.ValhallaConfig
import com.valhalla.valhalla.Valhalla
import com.valhalla.valhalla.ValhallaException
import com.valhalla.valhalla.ValhallaResponse
import java.io.File
import java.util.zip.GZIPInputStream

class OfflineApplication : Application(), OfflineRoutingProvider {
    // A single actor owns the memory-mapped graph and bounded cache for the process.
    private val engine by lazy {
        val graph = installGraph()
        val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
        val template = assets.open("valhalla-pilot.json").bufferedReader().use {
            requireNotNull(moshi.adapter(ValhallaConfig::class.java).fromJson(it.readText()))
        }
        Valhalla(
            this,
            template.copy(mjolnir = Mjolnir(
                tileExtract = graph.absolutePath,
                maxCacheSize = 32_000_000,
                useLruMemCache = true,
                lruMemCacheHardControl = true,
                admin = null,
                landmarks = null,
                timezone = null,
            )),
        )
    }

    @Synchronized
    override fun calculateOfflineRoute(origin: Point, destination: Point): Route {
        if (!insideRegion(origin) || !insideRegion(destination)) throw OutsideOfflineRegion()
        val request = RouteRequest(
            locations = listOf(origin, destination).map { RoutingWaypoint(it.lat, it.lon, radius = 75) },
            costing = CostingModel.auto,
            language = ValhallaLanguages.ptMinusBR,
        )
        val response = try {
            engine.route(request) as ValhallaResponse.Json
        } catch (failure: ValhallaException) {
            throw RouteUnavailable(failure)
        }
        val trip = response.jsonResponse.trip
        val leg = trip.legs.single()
        return Route(
            decodePolyline6(leg.shape),
            trip.summary.length,
            trip.summary.time,
            leg.maneuvers.map { Maneuver(it.instruction, it.beginShapeIndex, it.endShapeIndex, it.time) },
        )
    }

    private fun insideRegion(point: Point): Boolean =
        point.lat in -23.567..-23.540 && point.lon in -46.659..-46.626

    private fun installGraph(): File {
        val graph = File(noBackupFilesDir, "centro-sp-20261221.tar")
        if (!graph.isFile) {
            val atomic = AtomicFile(graph)
            val output = atomic.startWrite()
            try {
                assets.open("centro-sp.tar.gzip").use { zipped ->
                    GZIPInputStream(zipped).use { it.copyTo(output) }
                }
                atomic.finishWrite(output)
            } catch (failure: Exception) {
                atomic.failWrite(output)
                throw failure
            }
        }
        return graph
    }
}
