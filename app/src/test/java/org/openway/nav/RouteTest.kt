package org.openway.nav

import java.io.File
import java.io.InputStreamReader
import java.util.Properties
import org.junit.Assert.*
import org.junit.Test

class RouteTest {
    private val scenario = Properties().apply {
        File(checkNotNull(System.getProperty("openway.simulation.fixture"))).inputStream().use { stream ->
            load(InputStreamReader(stream, Charsets.UTF_8))
        }
    }
    private val shape = scenario.getProperty("shape").split(";").map {
        val (longitude, latitude) = it.split(",").map(String::toDouble)
        Point(latitude, longitude)
    }
    private val route = Route(shape, 2.0, value("totalSeconds"), listOf(
        Maneuver("Siga em frente", 0, 1, 10.0),
        Maneuver(scenario.getProperty("nextInstruction"), 1, 2, 20.0),
        Maneuver("Seu destino está à frente", 2, 2, 0.0),
    ))

    @Test fun simulationUsesManeuverTimingAndArrivesAfterResume() {
        val simulation = Simulation(route)
        simulation.start()
        simulation.advance(value("halfwaySeconds"))
        val halfway = simulation.sample()
        assertEquals(value("halfwayLongitude"), halfway.point.lon, 0.000001)
        assertEquals(scenario.getProperty("nextInstruction"), halfway.instruction)
        assertTrue(halfway.metersToManeuver in value("minMeters")..value("maxMeters"))
        simulation.pause()
        simulation.advance(100.0)
        assertEquals(Phase.PAUSED, simulation.phase)
        assertEquals(halfway, simulation.sample())
        simulation.resume()
        simulation.advance(route.seconds - value("halfwaySeconds"))
        assertEquals(Phase.ARRIVED, simulation.phase)
        assertEquals(shape.last(), simulation.sample().point)
        assertEquals(1f, simulation.sample().progress)
        simulation.end()
        assertEquals(Phase.READY, simulation.phase)
        assertEquals(shape.first(), simulation.sample().point)
    }

    private fun value(key: String) = scenario.getProperty(key).toDouble()

    @Test fun polylineDecodesNegativeDeltasAndRepeatedPoints() {
        assertEquals(
            listOf(Point(0.0, 0.0), Point(-0.000001, 0.000001), Point(-0.000001, 0.000001)),
            decodePolyline6("??@A??"),
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun truncatedPolylineIsRejected() {
        decodePolyline6("??_")
    }
}
