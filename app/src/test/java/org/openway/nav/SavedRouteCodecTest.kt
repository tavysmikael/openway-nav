package org.openway.nav

import org.junit.Assert.assertEquals
import org.junit.Test

class SavedRouteCodecTest {
    private val origin = Point(-23.55, -46.64)
    private val destination = Point(-23.56, -46.65)
    private val plan = SavedPlan(
        origin, destination,
        Route(listOf(origin, destination), 1.5, 120.0, listOf(Maneuver("Siga em frente", 0, 1, 120.0))),
    )

    @Test fun keepsEndpointsGeometryAndInstructions() {
        assertEquals(plan, SavedRouteCodec.decode(SavedRouteCodec.encode(plan)))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsUnsupportedVersion() {
        val payload = SavedRouteCodec.encode(plan).replace("\"version\":1", "\"version\":2")
        SavedRouteCodec.decode(payload)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsOutOfBoundsManeuver() {
        val payload = SavedRouteCodec.encode(plan).replace("\"end\":1", "\"end\":9")
        SavedRouteCodec.decode(payload)
    }
}
