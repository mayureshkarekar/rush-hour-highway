package com.rushhour.highway.domain.usecase

import com.rushhour.highway.data.InMemoryKeyValueStore
import com.rushhour.highway.data.KeyValueGameRepository
import com.rushhour.highway.domain.engine.ZoneMap
import com.rushhour.highway.domain.model.GameSettings
import com.rushhour.highway.domain.model.Garage
import com.rushhour.highway.domain.model.Paint
import com.rushhour.highway.domain.model.Scene
import com.rushhour.highway.domain.model.ShopItem
import com.rushhour.highway.domain.model.Vehicle
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ShopTest {
    private val store = InMemoryKeyValueStore()
    private val repo = KeyValueGameRepository(store)
    private val buy = BuyItem(repo)

    @Test fun startsWithTheFreeCarAndColour() {
        val g = repo.garage()
        assertEquals(Garage(), g)
        assertTrue(g.owns(Vehicle.Classic) && g.owns(Paint.Red))
        for (item in ShopItem.all) assertEquals(item == Vehicle.Classic || item == Paint.Red, g.owns(item), "$item")
    }

    @Test fun buyingPaysAndPutsTheItemToUse() {
        repo.addCoins(Vehicle.Pickup.price + 5)
        assertTrue(buy(Vehicle.Pickup))
        assertEquals(5L, repo.coins())
        val kept = KeyValueGameRepository(store).garage()
        assertTrue(kept.owns(Vehicle.Pickup))
        assertEquals(Vehicle.Pickup, kept.vehicle)
        assertTrue(kept.owns(Vehicle.Classic))
    }

    @Test fun tooFewCoinsBuysNothing() {
        repo.addCoins(Paint.Gold.price - 1)
        assertFalse(buy(Paint.Gold))
        assertEquals(Paint.Gold.price - 1L, repo.coins())
        assertEquals(Garage(), repo.garage())
    }

    @Test fun nothingIsPaidTwice() {
        repo.addCoins(Paint.Gold.price * 3)
        assertTrue(buy(Paint.Gold))
        assertFalse(buy(Paint.Gold))
        assertFalse(buy(Vehicle.Classic), "free from the start")
        assertEquals(Paint.Gold.price * 2L, repo.coins())
    }

    @Test fun onlyOwnedItemsCanBeUsed() {
        val g = Garage().using(Vehicle.Racer).using(Paint.Gold).using(Scene.Desert)
        assertEquals(Garage(), g)
        val owned = Garage().adding(Paint.Gold).using(Paint.Red)
        assertEquals(Paint.Red, owned.paint)
        assertEquals(Paint.Gold, owned.using(Paint.Gold).paint)
    }

    @Test fun boughtScenesSwitchOnAndOff() {
        val g = Garage().adding(Scene.Desert)
        assertTrue(g.isUsing(Scene.Desert))
        val off = g.using(Scene.Desert)
        assertFalse(off.isUsing(Scene.Desert))
        assertTrue(off.owns(Scene.Desert))
        assertTrue(off.using(Scene.Desert).isUsing(Scene.Desert))
    }

    @Test fun damagedGarageFallsBackToTheFreeItems() {
        store.putString("garage.owned", "Pickup,Spaceship,,Desert")
        store.putString("garage.vehicle", "Racer") // not owned
        store.putString("garage.paint", "???")
        store.putString("garage.scenes", "Desert,Beach")
        val g = repo.garage()
        assertEquals(setOf<ShopItem>(Vehicle.Pickup, Scene.Desert), g.bought)
        assertEquals(Vehicle.Classic, g.vehicle)
        assertEquals(Paint.Red, g.paint)
        assertEquals(setOf(Scene.Desert), g.scenes)
    }

    @Test fun itemNamesAreUniqueAndPricesMakeSense() {
        assertEquals(ShopItem.all.size, ShopItem.all.map { it.name }.toSet().size, "names identify items in storage")
        assertEquals(listOf(0, 500, 750, 1000, 1500), Vehicle.entries.map { it.price })
        assertEquals(listOf(0, 200, 400, 600, 800, 1000), Paint.entries.map { it.price })
        assertEquals(listOf(1500, 3000, 4500), Scene.entries.map { it.price })
    }

    @Test fun newRunStartsInABoughtSceneThenVisitsTheRest() {
        val start = StartRun(repo, Random(1))
        assertEquals(ZoneMap.ORDER, start(GameSettings()).route)
        repo.saveGarage(Scene.entries.fold(Garage()) { g, s -> g.adding(s) })
        val extra = Scene.entries.map { it.zone }
        val routes = List(30) { start(GameSettings()).route }
        for (r in routes) {
            assertEquals(extra.toSet(), r.take(extra.size).toSet())
            assertEquals(ZoneMap.ORDER, r.drop(extra.size))
        }
        assertEquals(extra.toSet(), routes.map { it.first() }.toSet(), "takes turns being first")
        repo.saveGarage(repo.garage().using(Scene.Desert))
        assertFalse(Scene.Desert.zone in start(GameSettings()).route)
    }
}
