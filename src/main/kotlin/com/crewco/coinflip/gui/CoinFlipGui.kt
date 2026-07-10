package com.crewco.coinflip.gui

import com.crewco.coinflip.util.CoinFlipResult
import net.kyori.adventure.text.Component
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.InventoryHolder
import org.bukkit.inventory.ItemStack

/**
 * The coin-flip GUI for ONE player.
 *
 * Create a separate instance per player (never share one across both players),
 * so each inventory is only ever touched on that player's region thread. Every
 * method here must be called on the viewer's region — CoinFlipManager does that
 * by wrapping calls in `schedulers.entity(player) { ... }`.
 *
 * Identification is holder-based: the GUI IS its inventory's holder, so
 * CoinFlipGuiListener recognises it with `topInventory.holder is CoinFlipGui`.
 */
class CoinFlipGui : InventoryHolder {

    private val inv: Inventory = Bukkit.createInventory(this, SIZE, Component.text("Coin Flip"))

    override fun getInventory(): Inventory = inv

    /** Open with the initial "get ready" state. Run on the player's region. */
    fun open(player: Player) {
        fillBorder()
        inv.setItem(COIN_SLOT, item(Material.GOLD_INGOT, "Get ready..."))
        player.openInventory(inv)
    }

    /** One animation frame — alternate the coin face. Run on the viewer's region. */
    fun showFlipping(frame: Int) {
        val face = if (frame % 2 == 0) Material.GOLD_NUGGET else Material.GOLD_INGOT
        inv.setItem(COIN_SLOT, item(face, "Flipping..."))
    }

    /** Final state for THIS viewer. Run on the viewer's region. */
    fun showResult(result: CoinFlipResult, won: Boolean) {
        val coin = if (result == CoinFlipResult.HEADS) Material.GOLD_BLOCK else Material.IRON_BLOCK
        inv.setItem(COIN_SLOT, item(coin, "Result: ${result.name}"))
        inv.setItem(
            if (won) LEFT_SLOT else RIGHT_SLOT,
            item(
                if (won) Material.EMERALD_BLOCK else Material.REDSTONE_BLOCK,
                if (won) "You won!" else "You lost",
            ),
        )
    }

    private fun fillBorder() {
        val pane = item(Material.GRAY_STAINED_GLASS_PANE, " ")
        for (i in 0 until inv.size) inv.setItem(i, pane)
    }

    private fun item(material: Material, name: String): ItemStack {
        val stack = ItemStack(material)
        stack.editMeta { it.displayName(Component.text(name)) }
        return stack
    }

    private companion object {
        const val SIZE = 27
        const val COIN_SLOT = 13
        const val LEFT_SLOT = 11
        const val RIGHT_SLOT = 15
    }
}
