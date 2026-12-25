package com.rushhour.highway.ui.format

import com.rushhour.highway.domain.model.DistanceUnit
import com.rushhour.highway.domain.model.Goal
import com.rushhour.highway.domain.model.Mission
import kotlin.test.Test
import kotlin.test.assertEquals

class MissionTextTest {
    private fun text(goal: Goal, target: Int, unit: DistanceUnit = DistanceUnit.Kilometers) = missionText(Mission(goal, target, 20), unit)

    @Test fun describesEveryGoal() {
        assertEquals("Drive 3.00 km in total", text(Goal.DriveTotal, 3000))
        assertEquals("Reach 1500 m in one run", text(Goal.DriveInRun, 1500, DistanceUnit.Meters))
        assertEquals("Earn 15 coins", text(Goal.Coins, 15))
        assertEquals("Make 3 near misses", text(Goal.NearMisses, 3))
        assertEquals("Get a x2 combo", text(Goal.Combo, 2))
        assertEquals("Pick up 2 repair kits", text(Goal.HealthPacks, 2))
    }

    @Test fun showsProgressInTheSameUnit() {
        assertEquals("1.20 km / 3.00 km", missionProgress(Mission(Goal.DriveTotal, 3000, 20, 1200), DistanceUnit.Kilometers))
        assertEquals("1 / 3", missionProgress(Mission(Goal.NearMisses, 3, 20, 1), DistanceUnit.Meters))
    }
}
