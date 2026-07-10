package com.crewco.coinflip.gui

import com.crewco.coinflip.gui.CoinFlipGui


import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryDragEvent

/**
 * Makes the coin-flip GUIs display-only by cancelling all interaction with them.
 * Register once in your plugin's onEnable:
 *
 *   server.pluginManager.registerEvents(CoinFlipGuiListener(), this)
 *
 * Inventory events for a player fire on that player's region thread on Folia, so
 * this handler is already on the correct thread.
 */
class CoinFlipGuiListener : Listener {

    @EventHandler
    fun onClick(event: InventoryClickEvent) {
        if (event.view.topInventory.holder is CoinFlipGui) event.isCancelled = true
    }

    @EventHandler
    fun onDrag(event: InventoryDragEvent) {
        if (event.view.topInventory.holder is CoinFlipGui) event.isCancelled = true
    }
}
