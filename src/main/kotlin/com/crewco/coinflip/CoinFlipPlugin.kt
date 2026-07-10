package com.crewco.coinflip

import com.crewco.coinflip.commands.CoinFlipCommand
import com.crewco.common.command.CommandManager
import com.crewco.coinflip.gui.CoinFlipGuiListener
import com.crewco.common.config.Config
import com.crewco.common.config.Messages
import com.crewco.coinflip.util.Challenge
import com.crewco.coinflip.util.CoinFlipManager
import com.crewco.common.scheduler.Schedulers
import com.crewco.common.update.UpdateChecker
import com.crewco.common.util.Cooldowns
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.minimessage.MiniMessage
import net.milkbowl.vault.economy.Economy
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.server.ServiceRegisterEvent
import org.bukkit.plugin.RegisteredServiceProvider
import org.bukkit.plugin.java.JavaPlugin
import java.util.UUID

/**
 * Entry point. Folia loads this because the generated plugin.yml declares
 * `folia-supported: true` (set via `foliaSupported = true` in build.gradle.kts).
 *
 * Keep onEnable light: create helpers, load config, register commands/listeners.
 * There is no main thread on Folia — for timed work touching the world, use
 * [schedulers] rather than the old Bukkit scheduler.
 */
class CoinFlipPlugin : JavaPlugin(), Listener {
    companion object {
        const val GITHUB_REPO = "Crew-co/FoliaPluginTemplate"   // TODO: "owner/repo" for update checks

        // System Initializers
        lateinit var plugin: JavaPlugin
            private set
        lateinit var schedulers: Schedulers
            private set
        lateinit var commands: CommandManager
            private set
        lateinit var c_config: Config
            private set
        lateinit var messages: Messages
            private set

        // Plugin Inits
        lateinit var challenges: MutableMap<UUID, Challenge>
        lateinit var pluginMsg: Component
        lateinit var CFManager: CoinFlipManager
        lateinit var econ: Economy
    }

    /** Thread-safe per-player cooldowns, shared across the plugin. */
    val cooldowns = Cooldowns()

    @Volatile
    private var economyHooked = false

    override fun onEnable() {
        plugin = this
        schedulers = Schedulers(this)
        commands = CommandManager(this)

        // System Inits
        CFManager = CoinFlipManager(this)
        challenges = mutableMapOf()

        // Copy bundled defaults on first run, then load them into memory.
        saveResource("config.yml", false)
        saveResource("messages.yml", false)
        c_config = Config(this).also { it.loadNow() }
        messages = Messages(this).also { it.loadNow() }

        // Plugin Message
        val mm = MiniMessage.miniMessage()
        pluginMsg = mm.deserialize("<gradient:#FFB000:#8D6200:#3B2900>[CoinFlip]</gradient>")

        // Commands (annotation-driven) + event listeners.
        commands.register(CoinFlipCommand(this))
        server.pluginManager.registerEvents(CoinFlipGuiListener(), this)
        server.pluginManager.registerEvents(this, this)

        // Setup Econ — FoliaEconomyX registers its provider ~1s AFTER startup,
        // so this usually returns false here and the ServiceRegisterEvent below
        // finishes the hook a moment later.
        if (!hookEconomy()) {
            logger.info("No economy provider yet — waiting for one to register (this is normal with FoliaEconomyX).")
        }

        // Optional, async, read-only update check (honors the config toggle).
        if (c_config.current.updateCheck) {
            UpdateChecker(this, schedulers, GITHUB_REPO).checkAsync()
        }

        logger.info("Enabled ${pluginMeta.name} v${pluginMeta.version} (Folia: ${Schedulers.isFolia})")
    }

    override fun onDisable() {
        logger.info("Disabled. Folia cancels this plugin's scheduled tasks automatically.")
    }

    @EventHandler
    fun onServiceRegister(event: ServiceRegisterEvent) {
        if (economyHooked) return
        if (event.provider.service == Economy::class.java) {
            hookEconomy()
        }
    }

    private fun hookEconomy(): Boolean {
        if (economyHooked) return true
        val rsp: RegisteredServiceProvider<Economy> =
            server.servicesManager.getRegistration(Economy::class.java) ?: return false
        econ = rsp.provider
        economyHooked = true
        logger.info("Hooked economy provider: ${econ.javaClass.name}")
        return true
    }
}
