# CoinFlip-Folia

A lightweight **Folia** plugin that lets players challenge each other to coin flip bets using your server's economy. Two players ante up, a coin is flipped, and the winner takes the whole pot — shown off with a little animated GUI for both players.

Built in Kotlin for **Minecraft 1.21.11** and designed from the ground up to be Folia-safe: every bet, withdrawal, and payout is serialized on the global region thread, so two players on different region threads can never race or double-spend.

## Features

- Player-vs-player coin flip betting backed by your economy plugin
- Challenge / accept / deny / cancel flow with a 30-second pending timeout
- Animated coin-flip GUI shown to both participants
- Winner takes the full pot (2× the bet); loser's stake is only ever withdrawn once the flip is locked in
- Automatic refunds on deny, cancel, or timeout
- Fully Folia-compatible threading — no main-thread assumptions
- Optional startup update check against GitHub releases
## Requirements

| Requirement | Notes |
|-------------|-------|
| **Folia** | Minecraft `1.21.11` (`api-version: 1.21`) |
| **Java 21** | Required by Folia 1.21.11 |
| **Vault / VaultUnlocked** | Loaded before this plugin; provides the economy service |
| **An economy provider** | Any plugin that registers a Vault economy provider. [FoliaEconomyX](https://modrinth.com/) is the tested/recommended one |

> **Note:** FoliaEconomyX registers its economy provider roughly one second after startup. That's expected — the plugin hooks the provider automatically as soon as it becomes available, so you may see a brief "waiting for an economy provider" line in the console on boot.

## Installation

1. Make sure your server is running **Folia 1.21.11** on **Java 21**.
2. Install **Vault (VaultUnlocked)** and a compatible economy plugin (e.g. FoliaEconomyX).
3. Download the latest `CoinFlip-Folia` jar from the [Releases](https://github.com/Crew-co/CoinFlip-Folia/releases) page.
4. Drop the jar into your server's `plugins/` folder.
5. Restart the server. Default `config.yml` and `messages.yml` files are generated on first run.

## Commands

The base command is `/coinflip`, aliased to `/cf`. All commands are player-only.

| Command | Description |
|---------|-------------|
| `/cf <player> <amount>` | Challenge another online player to a coin flip. Minimum bet is `$1.00`. Your stake is withdrawn immediately. |
| `/cf accept` | Accept an incoming challenge. Your stake is withdrawn and the flip resolves. |
| `/cf deny` | Decline an incoming challenge. The challenger is refunded. |
| `/cf cancel` | Cancel your own outgoing (not-yet-accepted) challenge and get refunded. |

## Permissions

| Permission | Description | Default |
|------------|-------------|---------|
| `coinflip.bet` | Allows using `/coinflip` and all of its subcommands | op |

## How it works

1. **Challenge** — When you run `/cf <player> <amount>`, your bet is withdrawn right away and the target is notified.
2. **Response** — The target can `/cf accept` or `/cf deny`. While it's still pending, you can `/cf cancel`. If nobody responds within **30 seconds**, the challenge expires and you're refunded.
3. **Flip** — On accept, the target's stake is withdrawn and a coin is flipped server-side (a fair 50/50). Both players see an animated GUI (~2.4s) while it resolves.
4. **Payout** — The winner receives the full pot (both stakes). Heads means the challenger wins; tails means the target wins.

Because both stakes are withdrawn up front, there's nothing to claw back later — the winner simply receives the combined pot, and any cancel/deny/timeout refunds only whoever had already paid in.

## Configuration

### `config.yml`

```yaml
# Check GitHub for a newer release on startup (async, read-only, non-blocking).
update-check: true
```

### `messages.yml`

User-facing text supports [MiniMessage](https://docs.advntr.dev/minimessage/format.html) formatting and `{placeholders}`.

```yaml
reloaded: "<green>Reloaded config and messages.</green>"
coinflip: "<gradient:#FFB000:#8D6200:#3B2900>[CoinFlip]</gradient>"
```

## Building from source

The project uses Gradle with the Kotlin DSL and produces a shaded (fat) jar containing the Kotlin runtime.

```bash
git clone https://github.com/Crew-co/CoinFlip-Folia.git
cd CoinFlip-Folia
./gradlew build
```

The finished jar is written to `build/libs/`.

Useful tasks:

- `./gradlew build` — compile, run unit tests, and produce the shaded jar
- `./gradlew test` — run the JUnit 5 unit tests
- `./gradlew runFolia` — download and launch a Folia test server with the plugin loaded
- `./gradlew runServer` — same, but on a Paper server

CI builds every push and pull request; pushing a version bump in `gradle.properties` to `main`/`master` automatically publishes a tagged GitHub release with the jar attached.

## Credits

- **Author:** XS-T
- **Organization:** [Crew-co](https://github.com/Crew-co/)

## License

See the repository for license details.
