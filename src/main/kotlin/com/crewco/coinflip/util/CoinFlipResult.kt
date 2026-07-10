package com.crewco.coinflip.util

/**
 * If you already have this enum, keep yours — it just needs these three values.
 * The manager treats HEADS as "challenger wins" and TAILS as "target wins".
 */
enum class CoinFlipResult {
    PENDING,
    HEADS,
    TAILS,
}
