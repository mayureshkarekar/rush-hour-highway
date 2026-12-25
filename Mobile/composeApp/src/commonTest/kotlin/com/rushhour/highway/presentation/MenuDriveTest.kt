package com.rushhour.highway.presentation

import com.rushhour.highway.domain.engine.overlaps
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MenuDriveTest {
    private fun drive(seed: Int) = MenuDrive(rng = Random(seed)).apply { resize(1080, 2400) }

    @Test fun drivesOnByItselfThroughTraffic() {
        var touches = 0; var before = false; 
        for (seed in 1..10) {
            val d = drive(seed)
            val e = d.engine!!
            for (i in 0 until 60 * 180) {
                d.onFrame(1L + i * 16_666_667L)
                val touch = e.traffic.any { overlaps(e.player, it) }
                if (touch && !before) touches++
                before = touch
            }
            assertTrue(!e.isGameOver)
            assertTrue(e.distance > 500f, "${e.distance}")
            assertTrue(e.coins.isEmpty() && e.obstacles.isEmpty() && e.packs.isEmpty())
        }
        assertTrue(touches <= 10, "drove into $touches cars in 30 minutes")
    }

    @Test fun trafficIsThereFromTheStart() {
        assertTrue(drive(1).engine!!.traffic.size >= 2)
    }

    @Test fun keepsDrivingAfterAResize() {
        val d = drive(1)
        val e = d.engine
        d.resize(1080, 2000)
        assertEquals(e, d.engine)
    }
}
