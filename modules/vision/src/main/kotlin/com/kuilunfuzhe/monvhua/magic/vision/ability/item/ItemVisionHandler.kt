package com.kuilunfuzhe.monvhua.magic.vision.ability.item

import com.kuilunfuzhe.monvhua.magic.vision.ability.ScanAttempts
import com.kuilunfuzhe.monvhua.magic.vision.ability.VisionLevelTracker
import com.kuilunfuzhe.monvhua.magic.vision.config.ModConfigManager
import com.kuilunfuzhe.monvhua.magic.vision.config.VisionLevel
import com.kuilunfuzhe.monvhua.magic.vision.config.VisionSchool
import com.kuilunfuzhe.monvhua.magic.vision.tracking.ItemTracker
import com.kuilunfuzhe.monvhua.magic.vision.tracking.ItemTrackingComponent
import com.kuilunfuzhe.monvhua.magic.vision.util.TextBuilder
import java.util.UUID
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.effect.MobEffectInstance
import net.minecraft.world.effect.MobEffects
import net.minecraft.world.item.ItemStack

object ItemVisionHandler {
    private val attempts = ScanAttempts<UUID>()

    fun reset() = attempts.clear()

    fun getItemVisionLevel(player: ServerPlayer) = VisionLevelTracker.resolve(player, VisionSchool.ITEM)

    fun handleRequest(player: ServerPlayer, stack: ItemStack) {
        if (stack.isEmpty) return
        val itemLevel = getItemVisionLevel(player)
        if (itemLevel == VisionLevel.NONE) return
        if ("Silenced" in player.tags) {
            player.sendSystemMessage(TextBuilder.visionSilenced())
            return
        }

        val config = ModConfigManager.get()
        val name = player.displayName?.string ?: player.gameProfile.name
        val trackingId = ItemTrackingComponent.record(stack, name) ?: return
        when (attempts.attempt(
            player.uuid, trackingId, config.itemCooldownTime, config.itemVisionPercent, config.itemVisionFailAdd
        )) {
            ScanAttempts.Result.WAIT -> {
                player.displayClientMessage(TextBuilder.visionRetryHint(), true)
                return
            }
            ScanAttempts.Result.FAILURE -> {
                player.addEffect(MobEffectInstance(MobEffects.DARKNESS, 60, 0))
                player.displayClientMessage(TextBuilder.itemVisionFail(), true)
                return
            }
            ScanAttempts.Result.SUCCESS -> Unit
        }

        val history = ItemTracker.getHistory(trackingId).filter { it.playerName != name }
        if (history.isEmpty()) {
            // The legacy empty-history hint uses ten minutes regardless of the timed history setting.
            val death = ItemTracker.getPlayerDeathTime(name)
            val interfered = config.visionInterferenceOnDeath && death != null && System.currentTimeMillis() - death < 600_000L
            player.sendSystemMessage(if (interfered) TextBuilder.itemDeathNausea() else TextBuilder.itemNoPrevious())
            return
        }

        when (itemLevel) {
            VisionLevel.ITEM_LEVEL_1 -> ItemVisionLevel1.display(player, history, config)
            VisionLevel.ITEM_LEVEL_2 -> ItemVisionLevel2.display(player, history, config)
            else -> {}
        }
    }
}
