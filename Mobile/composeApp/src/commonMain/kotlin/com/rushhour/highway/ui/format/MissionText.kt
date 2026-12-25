package com.rushhour.highway.ui.format

import com.rushhour.highway.domain.model.DistanceUnit
import com.rushhour.highway.domain.model.Goal
import com.rushhour.highway.domain.model.Mission

/** What to do, in a few words. */
fun missionText(m: Mission, unit: DistanceUnit): String = when (m.goal) {
    Goal.DriveTotal -> "Drive ${amount(m.goal, m.target, unit)} in total"
    Goal.DriveInRun -> "Reach ${amount(m.goal, m.target, unit)} in one run"
    Goal.Coins -> "Earn ${m.target} coins"
    Goal.NearMisses -> "Make ${m.target} near misses"
    Goal.Combo -> "Get a x${m.target} combo"
    Goal.HealthPacks -> "Pick up ${m.target} repair kits"
}

fun missionProgress(m: Mission, unit: DistanceUnit): String = "${amount(m.goal, m.progress, unit)} / ${amount(m.goal, m.target, unit)}"

private fun amount(goal: Goal, n: Int, unit: DistanceUnit) = when (goal) {
    Goal.DriveTotal, Goal.DriveInRun -> formatDistance(n.toDouble(), unit)
    else -> n.toString()
}
