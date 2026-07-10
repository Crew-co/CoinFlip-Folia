package com.crewco.coinflip.commands

import com.crewco.coinflip.CoinFlipPlugin
import com.crewco.coinflip.CoinFlipPlugin.Companion.CFManager
import com.crewco.coinflip.CoinFlipPlugin.Companion.challenges
import com.crewco.coinflip.CoinFlipPlugin.Companion.econ
import com.crewco.coinflip.CoinFlipPlugin.Companion.pluginMsg
import com.crewco.coinflip.CoinFlipPlugin.Companion.schedulers
import com.crewco.coinflip.util.Challenge
import com.crewco.coinflip.util.CoinFlipResult
import net.milkbowl.vault.economy.EconomyResponse
import com.crewco.common.command.Command
import com.crewco.common.command.CommandContext
import com.crewco.common.command.Default
import com.crewco.common.command.Subcommand
import net.kyori.adventure.text.Component
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import java.util.UUID

/**
 * Notes on the Folia-safe design:
 *
 *  - Each challenge is stored under BOTH players' UUIDs (see [store]/[clear]),
 *    so accept/deny/cancel can all find it via `challenges[player.uniqueId]`
 *    and then check the caller's role.
 *  - Every state transition (create / accept / deny / cancel / expire) runs on
 *    the global region thread, so the two players — who may be on different
 *    region threads — can't race and double-spend. Replies hop back to each
 *    player's own region via [tell].
 *
 *  `challenges` should be a ConcurrentHashMap (all writes here are on global,
 *  but reads elsewhere may not be).
 */
@Command(
    name = "coinFlip",
    description = "Flips a coin",
    aliases = ["cf"],
    permission = "coinflip.bet",
    playerOnly = true,
    usage = "/cf <player> <amount> | accept | deny | cancel"
)
class CoinFlipCommand(private val plugin: CoinFlipPlugin) {

    @Default
    fun coinFlip(ctx: CommandContext) {
        val player = ctx.requireSenderPlayer()

        if (ctx.args.size < 2) {
            player.sendMessage(Component.text(" Usage: /cf <player> <amount>"))
            return
        }

        val target = Bukkit.getPlayer(ctx.args[0])
        if (target == null) {
            player.sendMessage(Component.text(" That player is not online."))
            return
        }
        if (target.uniqueId == player.uniqueId) {
            player.sendMessage(Component.text(" You cannot challenge yourself."))
            return
        }

        val amount = ctx.args[1].toDoubleOrNull()
        if (amount == null) {
            player.sendMessage(Component.text(" Error: That is not a number."))
            return
        }
        if (amount < 1.0) {
            player.sendMessage(Component.text(" You must bet at least ${money(1.0)}."))
            return
        }

        val challengerId = player.uniqueId
        val targetId = target.uniqueId
        val targetName = target.name

        // Serialize the check + withdraw + store on the global region thread.
        Bukkit.getGlobalRegionScheduler().run(plugin) {
            if (challenges.containsKey(challengerId)) {
                tell(player, Component.text(" You already have a pending challenge."))
                return@run
            }
            if (challenges.containsKey(targetId)) {
                tell(player, Component.text(" $targetName is already involved in a challenge."))
                return@run
            }

            val response = econ.withdrawPlayer(player, amount)
            if (response.type != EconomyResponse.ResponseType.SUCCESS) {
                tell(player, Component.text(" You do not have enough money."))
                return@run
            }

            val challenge = Challenge(challenger = challengerId, target = targetId, bet = amount)
            store(challenge)

            tell(player, Component.text(" You challenged $targetName to a coin flip for ${money(amount)}."))
            tell(player, Component.text(" They can /cf accept or /cf deny. You can /cf cancel while it's pending."))
            tell(targetId, Component.text(" $targetName... ${player.name} challenged you to a coin flip for ${money(amount)}."))
            tell(targetId, Component.text(" Type /cf accept to accept, or /cf deny to decline."))

            scheduleExpiry(challenge)
        }
    }

    @Subcommand("accept", description = "Accept a coin flip challenge.")
    fun accept(ctx: CommandContext) {
        val player = ctx.requireSenderPlayer()
        val playerId = player.uniqueId

        Bukkit.getGlobalRegionScheduler().run(plugin) {
            val challenge = challenges[playerId]
            if (challenge == null || challenge.target != playerId) {
                tell(player, Component.text(" You have no incoming challenge to accept."))
                return@run
            }
            if (challenge.accepted) {
                tell(player,Component.text(" That challenge has already been accepted."))
                return@run
            }

            val response = econ.withdrawPlayer(player, challenge.bet)
            if (response.type != EconomyResponse.ResponseType.SUCCESS) {
                tell(player, Component.text(" You do not have enough money to accept this challenge."))
                return@run
            }

            challenge.accepted = true
            challenge.result = CoinFlipResult.PENDING

            tell(player, Component.text(" You accepted the coin flip for ${money(challenge.bet)}."))
            tell(challenge.challenger, Component.text(" ${player.name} accepted your coin flip challenge!"))

            // Resolve it (flip, animate, pay out). Runs on the global thread too.
            CFManager.handleResult(challenge)
        }
    }

    @Subcommand("deny", description = "Deny an incoming coin flip challenge.")
    fun deny(ctx: CommandContext) {
        val player = ctx.requireSenderPlayer()
        val playerId = player.uniqueId

        Bukkit.getGlobalRegionScheduler().run(plugin) {
            val challenge = challenges[playerId]
            if (challenge == null || challenge.target != playerId) {
                tell(player, Component.text(" You have no incoming challenge to deny."))
                return@run
            }
            if (challenge.accepted) {
                tell(player, Component.text(" That challenge has already been accepted."))
                return@run
            }

            // Only the challenger has paid at this point — refund them.
            econ.depositPlayer(Bukkit.getOfflinePlayer(challenge.challenger), challenge.bet)
            clear(challenge)

            tell(player, Component.text(" You denied the coin flip challenge."))
            tell(challenge.challenger, Component.text(" ${player.name} denied your coin flip challenge. You were refunded ${money(challenge.bet)}."))
        }
    }

    @Subcommand("cancel", description = "Cancel your outgoing coin flip challenge.")
    fun cancel(ctx: CommandContext) {
        val player = ctx.requireSenderPlayer()
        val playerId = player.uniqueId

        Bukkit.getGlobalRegionScheduler().run(plugin) {
            val challenge = challenges[playerId]
            if (challenge == null || challenge.challenger != playerId) {
                tell(player, Component.text(" You have no outgoing challenge to cancel."))
                return@run
            }
            if (challenge.accepted) {
                tell(player, Component.text(" That challenge was already accepted and can no longer be cancelled."))
                return@run
            }

            // Refund yourself (only the challenger has paid in yet).
            econ.depositPlayer(Bukkit.getOfflinePlayer(playerId), challenge.bet)
            clear(challenge)

            tell(player, Component.text(" You cancelled your challenge and were refunded ${money(challenge.bet)}."))
            tell(challenge.target, Component.text(" ${player.name} cancelled their coin flip challenge."))
        }
    }

    // ---- helpers (all called on the global region thread) -------------------

    /** Expire a still-pending challenge after 30s, refunding the challenger. */
    private fun scheduleExpiry(challenge: Challenge) {
        schedulers.globalDelayed(600L){
            val current = challenges[challenge.challenger]
            // Only expire if it's still THIS challenge and hasn't been accepted.
            if (current === challenge && !challenge.accepted) {
                econ.depositPlayer(Bukkit.getOfflinePlayer(challenge.challenger), challenge.bet)
                clear(challenge)
                tell(challenge.challenger, Component.text(" Your coin flip challenge expired. You were refunded ${money(challenge.bet)}."))
                tell(challenge.target,Component.text(" A coin flip challenge sent to you has expired."))
            }
        } // 30 seconds
    }

    private fun store(challenge: Challenge) {
        challenges[challenge.challenger] = challenge
        challenges[challenge.target] = challenge
    }

    private fun clear(challenge: Challenge) {
        challenges.remove(challenge.challenger)
        challenges.remove(challenge.target)
    }

    /** Message a player on their own region thread. */
    private fun tell(player: Player, message: Component) {
        schedulers.entity(player) { player.sendMessage(pluginMsg.append(message)) }
    }

    /** Message a (possibly offline) player by UUID; no-op if they're offline. */
    private fun tell(id: UUID, message: Component) {
        Bukkit.getPlayer(id)?.let { tell(it, message) }
    }

    private fun money(amount: Double): String = "$" + "%.2f".format(amount)
}
