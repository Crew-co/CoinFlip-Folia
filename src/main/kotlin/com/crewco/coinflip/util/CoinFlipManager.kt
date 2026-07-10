package com.crewco.coinflip.util

import com.crewco.coinflip.CoinFlipPlugin
import com.crewco.coinflip.CoinFlipPlugin.Companion.challenges
import com.crewco.coinflip.CoinFlipPlugin.Companion.econ
import com.crewco.coinflip.CoinFlipPlugin.Companion.pluginMsg
import com.crewco.coinflip.CoinFlipPlugin.Companion.schedulers
import com.crewco.coinflip.gui.CoinFlipGui
import net.kyori.adventure.text.Component
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import java.util.UUID
import kotlin.random.Random

/**
 * Resolves accepted coin flips.
 *
 * Folia threading model:
 *  - ALL game state and money movement happen on the global region thread, so
 *    inputs from the two players (who may be on different region threads) are
 *    serialized and need no locks. That's why every step below runs inside
 *    `Bukkit.getGlobalRegionScheduler()`.
 *  - Per-player GUI updates hop out to each player's own region via
 *    `schedulers.entity { ... }` (opening/updating an inventory must run on the
 *    owning player's region).
 *
 * Call [handleResult] from `/cf accept` AFTER both players have paid in.
 */
class CoinFlipManager(private val plugin: CoinFlipPlugin) {

    // Per-player GUIs for the flip currently animating. Touched ONLY on global.
    private val guis = HashMap<UUID, CoinFlipGui>()

    fun handleResult(challenge: Challenge) {
        schedulers.global  {
            // Only resolve an accepted challenge that hasn't been resolved yet.
            if (!challenge.accepted || challenge.result != CoinFlipResult.PENDING) return@global

            // Decide once, server-side. HEADS = challenger wins, TAILS = target.
            challenge.result = coinToss()
            val winnerId = if (challenge.result == CoinFlipResult.HEADS) challenge.challenger else challenge.target

            // Build + open a fresh GUI for each online participant.
            guis.clear()
            forEachOnline(challenge) { player ->
                val gui = CoinFlipGui()
                guis[player.uniqueId] = gui
                schedulers.entity(player) { gui.open(player) }
            }

            animate(challenge, winnerId)
        }
    }

    private fun animate(challenge: Challenge, winnerId: UUID) {
        var frame = 0
        Bukkit.getGlobalRegionScheduler().runAtFixedRate(plugin, { task ->
            if (frame < FLIP_FRAMES) {
                val current = frame // snapshot for the per-player lambda
                forEachOnline(challenge) { player ->
                    val gui = guis[player.uniqueId] ?: return@forEachOnline
                    schedulers.entity(player) { gui.showFlipping(current) }
                }
                frame++
            } else {
                task.cancel()
                settle(challenge, winnerId)
            }
        }, 1L, FLIP_PERIOD_TICKS)
    }

    private fun settle(challenge: Challenge, winnerId: UUID) {
        // Both stakes are already withdrawn (challenger on challenge, target on
        // accept), so the winner simply receives the full pot.
        val pot = challenge.bet * 2
        econ.depositPlayer(Bukkit.getOfflinePlayer(winnerId), pot)

        forEachOnline(challenge) { player ->
            val won = player.uniqueId == winnerId
            val gui = guis[player.uniqueId]
            schedulers.entity(player) {
                gui?.showResult(challenge.result, won)
                if (won) player.sendMessage(pluginMsg.append(Component.text(" You won \$${"%.2f".format(pot)}!")))
                else player.sendMessage(pluginMsg.append(Component.text(" You lost the coin flip.")))
            }
        }

        challenges.remove(challenge.challenger)
        challenges.remove(challenge.target)
        guis.clear()
    }

    private inline fun forEachOnline(challenge: Challenge, action: (Player) -> Unit) {
        Bukkit.getPlayer(challenge.challenger)?.let(action)
        Bukkit.getPlayer(challenge.target)?.let(action)
    }

    private fun coinToss(): CoinFlipResult =
        if (Random.nextInt(2) == 0) CoinFlipResult.HEADS else CoinFlipResult.TAILS

    private companion object {
        const val FLIP_FRAMES = 12        // number of animation frames
        const val FLIP_PERIOD_TICKS = 4L  // ticks between frames (~2.4s total)
    }
}
