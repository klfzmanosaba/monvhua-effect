package com.kuilunfuzhe.monvhua.magic.vision.ability

import java.util.UUID
import kotlin.random.Random

/** All mutations are on the server thread. Retries on a failed target do not spend another roll. */
internal class ScanAttempts<T> {
    enum class Result { SUCCESS, FAILURE, WAIT }

    private class History<T> {
        var readyAt = 0L
        var percent: Int? = null
        val failed = mutableMapOf<T, Long>()
    }

    private val histories = mutableMapOf<UUID, History<T>>()

    fun attempt(
        caster: UUID, target: T, cooldownSeconds: Int, chance: Int, increment: Int,
        now: Long = System.currentTimeMillis(), roll: () -> Int = { Random.nextInt(100) }
    ): Result {
        val history = histories.getOrPut(caster) { History() }
        if (now < history.readyAt || now < (history.failed[target] ?: 0L)) return Result.WAIT
        history.failed.values.removeIf { it <= now }
        history.readyAt = now + cooldownSeconds * 1000L
        val percent = history.percent ?: chance
        if (roll() < percent) {
            history.percent = null
            return Result.SUCCESS
        }
        history.percent = (percent + increment).coerceAtMost(100)
        history.failed[target] = now + 120_000L
        return Result.FAILURE
    }

    fun clear() = histories.clear()
}
