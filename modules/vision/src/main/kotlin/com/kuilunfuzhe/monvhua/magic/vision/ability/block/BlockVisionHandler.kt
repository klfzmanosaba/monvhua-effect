package com.kuilunfuzhe.monvhua.magic.vision.ability.block

import com.kuilunfuzhe.monvhua.magic.vision.ability.ScanAttempts
import com.kuilunfuzhe.monvhua.magic.vision.ability.VisionLevelTracker
import com.kuilunfuzhe.monvhua.magic.vision.config.ModConfigManager
import com.kuilunfuzhe.monvhua.magic.vision.config.VisionLevel
import com.kuilunfuzhe.monvhua.magic.vision.config.VisionSchool
import com.kuilunfuzhe.monvhua.magic.vision.network.BlockVisionResultS2CPacket
import com.kuilunfuzhe.monvhua.magic.vision.util.TextBuilder
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking
import net.minecraft.core.BlockPos
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.effect.MobEffectInstance
import net.minecraft.world.effect.MobEffects

object BlockVisionHandler {
    private val attempts = ScanAttempts<BlockPos>()

    fun reset() = attempts.clear()

    fun getBlockVisionLevel(player: ServerPlayer) = VisionLevelTracker.resolve(player, VisionSchool.BLOCK)

    fun handleRequest(player: ServerPlayer, blockPos: BlockPos) {
        val level = getBlockVisionLevel(player)
        if (level == VisionLevel.NONE) return
        if ("Silenced" in player.tags) {
            player.sendSystemMessage(TextBuilder.visionSilenced())
            return
        }
        val config = ModConfigManager.get()
        val key = blockPos.immutable()
        when (attempts.attempt(
            player.uuid, key, config.blockCooldownTime, config.blockVisionPercent, config.blockVisionFailAdd
        )) {
            ScanAttempts.Result.WAIT -> player.displayClientMessage(TextBuilder.visionRetryHint(), true)
            ScanAttempts.Result.FAILURE -> {
                player.addEffect(MobEffectInstance(MobEffects.NAUSEA, 140, 0))
                player.displayClientMessage(TextBuilder.blockVisionFail(), true)
            }
            ScanAttempts.Result.SUCCESS -> ServerPlayNetworking.send(player, executeSearch(player, blockPos, level))
        }
    }

    private fun executeSearch(
        player: ServerPlayer,
        blockPos: BlockPos,
        level: VisionLevel
    ): BlockVisionResultS2CPacket {
        val config = ModConfigManager.get()
        val now = System.currentTimeMillis()

        return when (level) {
            VisionLevel.BLOCK_LEVEL_1 -> BlockVisionLevel1.search(player, blockPos, config, now)
            VisionLevel.BLOCK_LEVEL_2 -> BlockVisionLevel2.search(player, blockPos, config, now)
            VisionLevel.BLOCK_LEVEL_3 -> BlockVisionLevel3.search(player, blockPos, config, now)
            else -> BlockVisionResultS2CPacket(0, emptyList())
        }
    }
}
