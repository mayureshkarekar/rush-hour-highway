package com.rushhour.highway.domain.usecase

import com.rushhour.highway.domain.model.ShopItem
import com.rushhour.highway.domain.repository.GameRepository

/** Pays for a shop item from the wallet and puts it to use. Returns false when it is already owned or too expensive. */
class BuyItem(private val repo: GameRepository) {
    operator fun invoke(item: ShopItem): Boolean {
        val garage = repo.garage()
        if (garage.owns(item) || !repo.spendCoins(item.price)) return false
        repo.saveGarage(garage.adding(item))
        return true
    }
}
