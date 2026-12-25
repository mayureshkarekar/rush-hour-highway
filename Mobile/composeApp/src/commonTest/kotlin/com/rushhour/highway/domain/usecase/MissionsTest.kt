package com.rushhour.highway.domain.usecase

import com.rushhour.highway.data.InMemoryKeyValueStore
import com.rushhour.highway.data.KeyValueGameRepository
import com.rushhour.highway.domain.engine.MissionConfig
import com.rushhour.highway.domain.model.Goal
import com.rushhour.highway.domain.model.Mission
import com.rushhour.highway.domain.model.MissionBoard
import com.rushhour.highway.domain.model.RunProgress
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MissionsTest {
    private val store = InMemoryKeyValueStore()
    private val repo = KeyValueGameRepository(store)
    private var day = 100L
    private val refresh = RefreshMissions(repo, { day }, Random(1))
    private val advance = AdvanceMissions(repo)

    private fun board(vararg m: Mission, daily: Mission = Mission(Goal.Coins, 75, 100)) = MissionBoard(m.toList(), daily, day)

    @Test fun startsWithThreeDifferentMissionsAndADailyOne() {
        assertNull(repo.loadMissions())
        val b = refresh(null, replaceDone = true)
        assertEquals(MissionConfig.ACTIVE, b.active.size)
        assertEquals(3, b.active.map { it.goal }.toSet().size)
        assertTrue(b.all.all { it.progress == 0 && it.target > 0 && it.reward > 0 })
        assertEquals(MissionConfig.DAILY_REWARD, b.daily.reward)
        assertEquals(b, repo.loadMissions(), "saved")
        assertEquals(b, refresh(b, replaceDone = true), "nothing to change")
    }

    @Test fun totalsAddUpOverRunsButSingleRunGoalsKeepTheBestRun() {
        var b = board(Mission(Goal.DriveTotal, 3000, 20), Mission(Goal.DriveInRun, 1500, 20), Mission(Goal.Combo, 3, 20))
        val none = RunProgress()
        b = advance(b, none, RunProgress(meters = 1000, combo = 2)).board
        b = advance(b, none, RunProgress(meters = 700, combo = 1)).board // the next run
        assertEquals(listOf(1700, 1000, 2), b.active.map { it.progress })
        assertEquals(0L, repo.coins())
    }

    @Test fun aDoneMissionPaysOnce() {
        val b = board(Mission(Goal.NearMisses, 3, 20, progress = 1), daily = Mission(Goal.NearMisses, 4, 100))
        val first = advance(b, RunProgress(), RunProgress(nearMisses = 2))
        assertEquals(listOf(Goal.NearMisses), first.done.map { it.goal })
        assertEquals(20L, repo.coins())
        assertEquals(1, first.board.completed)
        assertEquals(first.board, repo.loadMissions(), "saved with the coins")
        val second = advance(first.board, RunProgress(nearMisses = 2), RunProgress(nearMisses = 4))
        assertEquals(listOf(100), second.done.map { it.reward }, "only the daily one")
        assertEquals(120L, repo.coins())
        assertEquals(1, second.board.completed, "the daily one doesn't make missions harder")
        assertEquals(3, second.board.active.first().progress, "stops at the target")
    }

    @Test fun doneMissionsAreReplacedByOtherGoals() {
        val b = board(Mission(Goal.Coins, 15, 20, progress = 15), Mission(Goal.Combo, 2, 20), Mission(Goal.DriveTotal, 3000, 20, progress = 5))
        assertEquals(b, refresh(b, replaceDone = false), "stay ticked during a run")
        val next = refresh(b, replaceDone = true)
        assertEquals(b.active.drop(1), next.active.drop(1))
        assertTrue(next.active.first().goal !in b.active.map { it.goal })
        assertFalse(next.active.first().done)
    }

    @Test fun laterMissionsAreHarderAndPayMore() {
        fun first(completed: Int) = refresh(board().copy(completed = completed), replaceDone = true).active
        val easy = first(0); val hard = first(1000)
        assertTrue(easy.all { it.reward == MissionConfig.REWARDS.first() })
        assertTrue(hard.all { it.reward == MissionConfig.REWARDS.last() })
        for ((goal, targets) in MissionConfig.TARGETS) {
            assertEquals(MissionConfig.REWARDS.size, targets.size, "$goal")
            (targets + MissionConfig.DAILY_TARGETS.getValue(goal)).zipWithNext { a, b -> assertTrue(b > a, "$goal") }
        }
        assertEquals(Goal.entries.toSet(), MissionConfig.TARGETS.keys)
    }

    @Test fun aNewDayBringsANewDailyChallenge() {
        val b = refresh(null, replaceDone = true).let { it.copy(daily = it.daily.copy(progress = 1)) }
        assertEquals(1, refresh(b, replaceDone = false).daily.progress)
        day++
        val next = refresh(b, replaceDone = false)
        assertEquals(0, next.daily.progress)
        assertEquals(b.active, next.active)
        assertEquals(day, next.day)
        val goals = (1L..60L).map { day = it; refresh(null, true).daily.goal }
        assertEquals(Goal.entries.toSet(), goals.toSet(), "varies")
        assertNotEquals(goals.take(30).toSet().size, 1)
        day = 7
        assertEquals(RefreshMissions(repo, { 7L }, Random(99))(null, true).daily, refresh(null, true).daily, "same for everyone on a day")
    }

    @Test fun damagedMissionsStartOver() {
        for (bad in listOf("", "x", "1;2", "0;100;Coins,1,1,0;Flying,1,1,0", "0;100;Coins,a,1,0;")) {
            store.putString("missions", bad)
            assertNull(repo.loadMissions(), bad)
        }
    }
}
