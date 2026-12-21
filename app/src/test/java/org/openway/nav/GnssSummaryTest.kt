package org.openway.nav

import org.junit.Assert.assertEquals
import org.junit.Test

class GnssSummaryTest {
    @Test fun detectionDoesNotImplyUseAndMultipleSignalsCountOncePerSatellite() {
        val gps = 1
        val galileo = 6
        val result = summarizeSatellites(listOf(
            Satellite(galileo, 12, false),
            Satellite(galileo, 12, true),
            Satellite(galileo, 31, false),
            Satellite(gps, 12, false),
        ))
        assertEquals(listOf(
            ConstellationCount(gps, detected = 1, usedInFix = 0),
            ConstellationCount(galileo, detected = 2, usedInFix = 1),
        ), result)
    }
}
