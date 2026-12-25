package com.rushhour.highway.data

import com.rushhour.highway.domain.engine.CoinState
import com.rushhour.highway.domain.engine.ModeState
import com.rushhour.highway.domain.engine.ObstacleState
import com.rushhour.highway.domain.engine.PackState
import com.rushhour.highway.domain.engine.PlayerState
import com.rushhour.highway.domain.engine.RivalState
import com.rushhour.highway.domain.engine.RunSnapshot
import com.rushhour.highway.domain.engine.SceneryState
import com.rushhour.highway.domain.engine.Side
import com.rushhour.highway.domain.engine.StatsState
import com.rushhour.highway.domain.engine.VehicleState
import com.rushhour.highway.domain.engine.Zone
import com.rushhour.highway.domain.engine.ZoneMap
import com.rushhour.highway.domain.model.SavedRun

/**
 * Saved run as text: one line per part, fields separated by commas, list items by semicolons.
 * Raise [VERSION] when the format changes; much older or damaged saves are then ignored.
 */
internal object SavedRunCodec {
    private const val VERSION = "6"
    private const val PARTS = 15

    fun encode(run: SavedRun): String = with(run.engine) {
        listOf(
            VERSION,
            row(run.startSeason, run.startTime, worldW, worldH, level, distance, roadOffset, lastMilestone, nextObstacleAt, nextCoinsAt, spawnsSinceTruck, narrowWarned, combo, comboLeft),
            recentCrashes.joinToString(";"),
            with(player) { row(x, speed, health, nitro, nitroLock, invuln) },
            with(stats) { row(crashes, healthPacks, coins, nearMisses, nearMissBonus, maxSpeed, elapsedSeconds) },
            traffic.joinToString(";") { with(it) { row(x, y, targetX, lane, type, speed, cruiseSpeed, color, laneTimer, edgeSide ?: "", ghost, nmPassed, nmAwarded) } },
            obstacles.joinToString(";") { row(it.x, it.y, it.type) },
            packs.joinToString(";") { row(it.x, it.y, it.rotation) },
            coins.joinToString(";") { row(it.x, it.y) },
            scenery.joinToString(";") { with(it) { row(x, y, type, w, h, color, roofColor, walkSpeed, anim) } },
            route.joinToString(";"),
            run.coinsBanked,
            modeState.cans.joinToString(";") { row(it.x, it.y) },
            modeState.rival?.let { row(it.x, it.lane, it.position, it.speed, it.freeFor, it.heldFor) } ?: "",
            with(modeState) { row(mode, timeLeft, checkpoints, fuel, nextCanAt) }, // last: never empty, so no storage can trim it away
        ).joinToString("\n")
    }

    /** Null when [text] is damaged or from another version. */
    fun decode(text: String): SavedRun? = try {
        val parts = upgrade(text.split("\n"))
        require(parts.size == PARTS && parts[0] == VERSION)
        val run = Fields(parts[1])
        val player = Fields(parts[3])
        val stats = Fields(parts[4])
        SavedRun(
            run.enum(), run.enum(),
            RunSnapshot(
                worldW = run.float(), worldH = run.float(), level = run.enum(), distance = run.float(), roadOffset = run.float(),
                lastMilestone = run.int(), nextObstacleAt = run.float(), nextCoinsAt = run.float(), spawnsSinceTruck = run.int(), narrowWarned = run.bool(),
                combo = run.int(), comboLeft = run.float(),
                recentCrashes = items(parts[2]) { float() },
                player = with(player) { PlayerState(float(), float(), float(), float(), bool(), float()) },
                stats = with(stats) { StatsState(int(), int(), int(), int(), float(), float(), float()) },
                traffic = items(parts[5]) {
                    VehicleState(
                        float(), float(), float(), int(), enum(), float(), float(), long(), float(),
                        next().let { if (it.isEmpty()) null else Side.valueOf(it) }, bool(), bool(), bool(),
                    )
                },
                obstacles = items(parts[6]) { ObstacleState(float(), float(), enum()) },
                packs = items(parts[7]) { PackState(float(), float(), float()) },
                coins = items(parts[8]) { CoinState(float(), float()) },
                scenery = items(parts[9]) { SceneryState(float(), float(), enum(), float(), float(), long(), long(), float(), float()) },
                route = items<Zone>(parts[10]) { enum() }.also { require(it.isNotEmpty()) },
                modeState = with(Fields(parts[14])) {
                    ModeState(
                        enum(), float(), int(), float(), float(),
                        cans = items(parts[12]) { CoinState(float(), float()) },
                        rival = items(parts[13]) { RivalState(float(), int(), float(), float(), float(), float()) }.firstOrNull(),
                    )
                },
            ),
            coinsBanked = parts[11].toInt(),
        )
    } catch (_: IllegalArgumentException) { // also covers malformed numbers
        null
    } catch (_: IndexOutOfBoundsException) {
        null
    }

    /** Adds what older versions didn't have: the route (before 4), the coins already in the wallet (before 5) and the mode (before 6). */
    private fun upgrade(parts: List<String>): List<String> {
        val added = when (parts[0]) {
            "3" -> listOf(ZoneMap.ORDER.joinToString(";"), "0") + CLASSIC
            "4" -> listOf("0") + CLASSIC
            "5" -> CLASSIC
            else -> return parts
        }
        return listOf(VERSION) + parts.drop(1) + added
    }

    /** The mode parts of a Classic run. */
    private val CLASSIC = listOf("", "", "Classic,0,0,0,0")

    private fun row(vararg fields: Any) = fields.joinToString(",")

    private fun <T> items(part: String, read: Fields.() -> T): List<T> =
        if (part.isEmpty()) emptyList() else part.split(";").map { Fields(it).read() }

    /** Reads the fields of one row in order. */
    private class Fields(row: String) {
        private val values = row.split(",")
        private var at = 0
        fun next() = values[at++]
        fun float() = next().toFloat().also { require(it.isFinite()) }
        fun int() = next().toInt()
        fun long() = next().toLong()
        fun bool() = next().toBooleanStrict()
        inline fun <reified E : Enum<E>> enum(): E = enumValueOf(next())
    }
}
