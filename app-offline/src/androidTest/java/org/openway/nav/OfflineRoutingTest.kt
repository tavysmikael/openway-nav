package org.openway.nav

import android.net.ConnectivityManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OfflineRoutingTest {
    @Test
    fun calculatesAndRecalculatesWithNoNetwork() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        val connectivity = app.getSystemService(ConnectivityManager::class.java)
        check(connectivity.activeNetwork == null) { "Run this test on a disconnected emulator." }
        val router = app as OfflineRoutingProvider
        val start = Point(-23.54450, -46.64280)
        val finish = Point(-23.55047, -46.63393)
        val alternate = Point(-23.55806, -46.64311)

        val first = router.calculateOfflineRoute(start, finish)
        val second = router.calculateOfflineRoute(start, alternate)

        assertTrue(first.kilometers > 0 && first.seconds > 0 && first.shape.size > 2)
        assertFalse(first.maneuvers.isEmpty())
        assertNotEquals(first.shape.last(), second.shape.last())
        assertThrows(OutsideOfflineRegion::class.java) {
            router.calculateOfflineRoute(start, Point(-22.9, -43.2))
        }
    }
}
