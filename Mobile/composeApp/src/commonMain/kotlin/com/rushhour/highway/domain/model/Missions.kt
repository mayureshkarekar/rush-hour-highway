package com.rushhour.highway.domain.model

/** What a mission counts. [inOneRun] goals must be reached within a single run; the others add up over runs. */
enum class Goal(val inOneRun: Boolean = false) {
    DriveTotal, DriveInRun(inOneRun = true), Coins, NearMisses, Combo(inOneRun = true), HealthPacks
}

/** Reach [target] to earn [reward] coins. */
data class Mission(val goal: Goal, val target: Int, val reward: Int, val progress: Int = 0) {
    val done get() = progress >= target
}

/** The parts of a run that missions count, so far. */
data class RunProgress(val meters: Int = 0, val coins: Int = 0, val nearMisses: Int = 0, val combo: Int = 0, val healthPacks: Int = 0) {
    fun of(goal: Goal) = when (goal) {
        Goal.DriveTotal, Goal.DriveInRun -> meters
        Goal.Coins -> coins
        Goal.NearMisses -> nearMisses
        Goal.Combo -> combo
        Goal.HealthPacks -> healthPacks
    }
}

/** The [active] missions, the [daily] challenge of [day] (days since 1970), and how many missions were [completed] so far. */
data class MissionBoard(val active: List<Mission>, val daily: Mission, val day: Long, val completed: Int = 0) {
    val all get() = active + daily

    /** After the run went on from [before] to [after]. */
    fun advanced(before: RunProgress, after: RunProgress): MissionBoard {
        fun Mission.advanced(): Mission {
            if (done) return this
            val now = after.of(goal)
            val next = if (goal.inOneRun) maxOf(progress, now) else progress + (now - before.of(goal)).coerceAtLeast(0)
            return copy(progress = next.coerceAtMost(target))
        }
        return copy(active = active.map { it.advanced() }, daily = daily.advanced())
    }
}
