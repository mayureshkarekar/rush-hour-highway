package com.rushhour.highway.data

import com.rushhour.highway.domain.model.Goal
import com.rushhour.highway.domain.model.Mission
import com.rushhour.highway.domain.model.MissionBoard

/** Missions as text: completed;day;daily;mission;mission;... with each mission as goal,target,reward,progress. */
internal object MissionsCodec {
    fun encode(b: MissionBoard): String =
        (listOf(b.completed, b.day) + (listOf(b.daily) + b.active).map { "${it.goal},${it.target},${it.reward},${it.progress}" }).joinToString(";")

    /** Null when [text] is damaged. */
    fun decode(text: String): MissionBoard? = try {
        val parts = text.split(";")
        require(parts.size > 3)
        val missions = parts.drop(2).map { part ->
            val f = part.split(",")
            require(f.size == 4)
            Mission(Goal.valueOf(f[0]), f[1].toInt(), f[2].toInt(), f[3].toInt())
        }
        MissionBoard(missions.drop(1), missions.first(), parts[1].toLong(), parts[0].toInt())
    } catch (_: IllegalArgumentException) { // also covers malformed numbers
        null
    }
}
