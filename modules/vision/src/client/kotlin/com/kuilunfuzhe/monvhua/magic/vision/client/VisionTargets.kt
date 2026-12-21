package com.kuilunfuzhe.monvhua.magic.vision.client

import com.kuilunfuzhe.monvhua.magic.vision.ability.player.VisionGeometry
import net.minecraft.client.Minecraft
import net.minecraft.world.entity.player.Player

internal object VisionTargets {
    /** Selection uses the original 80-degree cone. Discovery uses a wider angle. */
    fun visible(client: Minecraft): List<Player> {
        val caster = client.player ?: return emptyList()
        val world = client.level ?: return emptyList()
        val config = ClientVisionState.cachedConfig ?: return emptyList()
        val level = ClientVisionState.playerLevel(caster)
        if (!VisionGeometry.canSelect(level)) return emptyList()
        return world.players().filter { target ->
            VisionGeometry.withinReach(caster, target, level, config) && VisionGeometry.facing(caster, target) > 0.766
        }
    }
}
