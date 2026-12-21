package com.kuilunfuzhe.monvhua.magic.vision.ability.player

import com.kuilunfuzhe.monvhua.magic.vision.config.ModConfig
import com.kuilunfuzhe.monvhua.magic.vision.config.VisionLevel
import net.minecraft.world.entity.player.Player
import kotlin.math.abs

object VisionGeometry {
    fun canSelect(level: VisionLevel) = level == VisionLevel.PLAYER_VISION_LEVEL_2 ||
        level == VisionLevel.PLAYER_VISION_LEVEL_3

    fun facing(viewer: Player, subject: Player): Double =
        viewer.lookAngle.dot(subject.eyePosition.subtract(viewer.eyePosition).normalize())

    fun isSeenBy(caster: Player, target: Player) = facing(target, caster) > 0.2

    fun withinReach(caster: Player, target: Player, level: VisionLevel, config: ModConfig): Boolean {
        if (caster === target || caster.level() !== target.level() || !caster.isAlive || !target.isAlive ||
            caster.isSpectator || target.isSpectator
        ) return false
        return when (level) {
            VisionLevel.PLAYER_VISION_LEVEL_3 -> caster.distanceToSqr(target) <= 196.0
            VisionLevel.PLAYER_VISION_LEVEL_2 -> caster.distanceToSqr(target) <= 49.0
            VisionLevel.PLAYER_VISION_LEVEL_1 ->
                abs(target.x - caster.x) <= config.playerVisionRangeX / 2.0 &&
                    abs(target.eyeY - caster.eyeY) <= config.playerVisionRangeY / 2.0 &&
                    abs(target.z - caster.z) <= config.playerVisionRangeZ / 2.0
            else -> false
        }
    }
}
