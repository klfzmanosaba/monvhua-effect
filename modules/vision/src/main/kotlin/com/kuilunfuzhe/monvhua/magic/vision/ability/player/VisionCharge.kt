package com.kuilunfuzhe.monvhua.magic.vision.ability.player

import com.kuilunfuzhe.monvhua.magic.vision.config.ModConfig
import com.kuilunfuzhe.monvhua.magic.vision.config.VisionLevel
import java.util.UUID

/** Match the client meter. A lost aim pauses the charge, a newly exposed caster resolves early. */
internal class VisionCharge(
    val targetId: UUID, val level: VisionLevel, val seen: Boolean, val started: Int, config: ModConfig
) {
    enum class Decision { REJECT, DISCOVERED, COMPLETE }

    val witnesses = mutableMapOf<UUID, Int>()
    val basic = level == VisionLevel.PLAYER_VISION_LEVEL_1
    private val raidTicks = if (basic) config.playerVisionRaidTime.coerceIn(10, 1200) else 10
    private val sneakTicks = if (basic) config.playerVisionSneakTime.coerceIn(10, 1200) else 10
    private var lastTick = started - 1
    private var progress = 0f

    fun expired(tick: Int) = tick - started > maxOf(raidTicks, sneakTicks) + 100

    fun advance(tick: Int, visible: Boolean) {
        if (tick == lastTick) return
        lastTick = tick
        progress += 1f / if (visible) raidTicks else sneakTicks
    }

    fun decide(target: UUID, current: VisionLevel, visible: Boolean, tick: Int): Decision = when {
        target != targetId || level != current || expired(tick) -> Decision.REJECT
        !seen && visible -> if (basic) Decision.DISCOVERED else Decision.COMPLETE
        // One tick of jitter can put the completion packet ahead of the next server tick.
        progress + 1f / (if (visible) raidTicks else sneakTicks) >= 1f -> Decision.COMPLETE
        else -> Decision.REJECT
    }
}
