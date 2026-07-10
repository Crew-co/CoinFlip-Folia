package com.crewco.coinflip.util

import java.util.UUID

/**
 * A pending or in-progress coin flip.
 *
 * NOTE: field names are `target` and `bet` to match how CoinFlipCommand builds
 * and reads this (`Challenge(challenger = ..., target = ..., bet = ...)`,
 * `challenge.target`, `challenge.bet`). The previously-pasted version used
 * `opponent`/`wager`, which would not compile against the command.
 */
data class Challenge(
    val challenger: UUID,
    val target: UUID,
    val bet: Double,
    var result: CoinFlipResult = CoinFlipResult.PENDING,
    var accepted: Boolean = false,
)
