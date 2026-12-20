package org.openway.nav

import org.junit.Assert.*
import org.junit.Test

class RouteTest {
    private val shape = listOf(Point(-23.55, -46.64), Point(-23.55, -46.63), Point(-23.55, -46.62))
    private val route = Route(shape, 2.0, 30.0, listOf(
        Maneuver("Siga em frente", 0, 1, 10.0),
        Maneuver("Vire à direita", 1, 2, 20.0),
        Maneuver("Seu destino está à frente", 2, 2, 0.0),
    ))

    @Test fun simulationUsesManeuverTimingAndArrivesAfterResume() {
        val simulation = Simulation(route)
        simulation.start()
        simulation.advance(5.0)
        val halfway = simulation.sample()
        assertEquals(-46.635, halfway.point.lon, 0.000001)
        assertEquals("Vire à direita", halfway.instruction)
        assertTrue(halfway.metersToManeuver in 500.0..520.0)
        simulation.pause()
        simulation.advance(100.0)
        assertEquals(Phase.PAUSED, simulation.phase)
        assertEquals(halfway, simulation.sample())
        simulation.resume()
        simulation.advance(25.0)
        assertEquals(Phase.ARRIVED, simulation.phase)
        assertEquals(shape.last(), simulation.sample().point)
        assertEquals(1f, simulation.sample().progress)
        simulation.end()
        assertEquals(Phase.READY, simulation.phase)
        assertEquals(shape.first(), simulation.sample().point)
    }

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
