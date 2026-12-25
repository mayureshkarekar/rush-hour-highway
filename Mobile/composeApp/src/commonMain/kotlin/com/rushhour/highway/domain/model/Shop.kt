package com.rushhour.highway.domain.model

import com.rushhour.highway.domain.engine.ShopConfig
import com.rushhour.highway.domain.engine.Zone

/** Something coins can unlock. Looks only: nothing in the shop changes how the game plays. */
sealed interface ShopItem {
    /** Identifies the item in storage, so never rename one. */
    val name: String
    val label: String
    /** In coins; 0 is owned from the start. */
    val price: Int

    companion object {
        val all: List<ShopItem> get() = Vehicle.entries + Paint.entries + Scene.entries
    }
}

/** What the player drives. All are the same size and equally fast. */
enum class Vehicle(override val label: String, override val price: Int) : ShopItem {
    Classic("Classic", 0),
    Pickup("Pickup", ShopConfig.PICKUP),
    Convertible("Convertible", ShopConfig.CONVERTIBLE),
    Muscle("Muscle car", ShopConfig.MUSCLE),
    Racer("Race car", ShopConfig.RACER),
}

/** The player's colour. Apart from red, none is used by traffic. */
enum class Paint(override val label: String, override val price: Int, val argb: Long) : ShopItem {
    Red("Red", 0, 0xFFFF3333),
    White("White", ShopConfig.WHITE, 0xFFF4F4F4),
    Turquoise("Turquoise", ShopConfig.TURQUOISE, 0xFF1FC8B4),
    Pink("Pink", ShopConfig.PINK, 0xFFFF5FA8),
    Lime("Lime", ShopConfig.LIME, 0xFFA6E22E),
    Gold("Gold", ShopConfig.GOLD, 0xFFE0A92E),
}

/** Extra scenery for the route. */
enum class Scene(override val label: String, override val price: Int, val zone: Zone) : ShopItem {
    Desert("Desert", ShopConfig.DESERT, Zone.Desert),
    Beach("Beach", ShopConfig.BEACH, Zone.Beach),
    Blossom("Blossom", ShopConfig.BLOSSOM, Zone.Blossom),
}

/** What the player has unlocked and what is in use. [scenes] are the bought scenes switched on. */
data class Garage(
    val bought: Set<ShopItem> = emptySet(),
    val vehicle: Vehicle = Vehicle.Classic,
    val paint: Paint = Paint.Red,
    val scenes: Set<Scene> = emptySet(),
) {
    fun owns(item: ShopItem) = item.price == 0 || item in bought

    fun isUsing(item: ShopItem) = when (item) {
        is Vehicle -> item == vehicle
        is Paint -> item == paint
        is Scene -> item in scenes
    }

    /** With [item] in use; a scene that is on switches off instead. No change when it isn't owned. */
    fun using(item: ShopItem): Garage = when {
        !owns(item) -> this
        item is Vehicle -> copy(vehicle = item)
        item is Paint -> copy(paint = item)
        item is Scene -> copy(scenes = if (item in scenes) scenes - item else scenes + item)
        else -> this
    }

    /** With [item] bought and in use. */
    fun adding(item: ShopItem): Garage = if (owns(item)) this else copy(bought = bought + item).using(item)
}
