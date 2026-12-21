package com.kuilunfuzhe.monvhua.magic.vision.ability.player

import com.kuilunfuzhe.monvhua.magic.vision.config.ModConfigManager
import com.kuilunfuzhe.monvhua.magic.vision.network.PlayerVisionResultS2CPacket
import com.kuilunfuzhe.monvhua.magic.vision.util.ManosabaCharacters
import com.kuilunfuzhe.monvhua.magic.vision.util.ManosabaMagics
import com.kuilunfuzhe.monvhua.magic.vision.util.TextBuilder
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.network.chat.Component
import net.minecraft.server.MinecraftServer
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.effect.MobEffectInstance
import net.minecraft.world.effect.MobEffects
import java.util.UUID
import kotlin.random.Random

internal object VisionEffects {
    private val suffocation = mutableMapOf<UUID, Int>()

    fun name(player: ServerPlayer): Component {
        val config = ModConfigManager.get()
        if (!config.manosabaEnabled) return player.name
        val tags = config.playerTags[player.gameProfile.name] ?: config.playerTags[player.displayName?.string]
        val character = ManosabaCharacters.findMatchingTag(tags.orEmpty() + player.tags) ?: return player.name
        return ManosabaCharacters.buildColoredName(character) ?: player.name
    }

    fun warn(target: ServerPlayer, caster: ServerPlayer, selector: Boolean, seen: Boolean) {
        val roll = Random.nextInt(100)
        val warning = when {
            selector && seen && roll < 60 -> TextBuilder.playerVisionPKeyWarningFront(name(caster))
            selector && !seen && roll < 45 -> TextBuilder.playerVisionPKeyWarningBehind()
            !selector && seen && roll < 70 -> TextBuilder.playerVisionVKeyWarningFront(name(caster))
            !selector && !seen && roll < 25 -> TextBuilder.playerVisionVKeyWarningBehind()
            else -> return
        }
        target.displayClientMessage(warning, true)
    }

    fun notifyTarget(target: ServerPlayer, caster: ServerPlayer, discovered: Boolean, seen: Boolean) {
        val result = when {
            discovered -> TextBuilder.playerVisionDiscoverySuccess(name(caster))
            seen -> TextBuilder.playerVisionInViewSuccess(name(caster))
            else -> null
        }
        target.sendSystemMessage(result?.component ?: TextBuilder.playerVisionTargetSuccess())
        if (result?.shouldDamage != true) return
        suffocation[target.uuid] = target.server?.tickCount ?: return
        target.addEffect(MobEffectInstance(MobEffects.DARKNESS, 40, 0, false, false, true))
        target.addEffect(MobEffectInstance(MobEffects.SLOWNESS, 100, 2, false, false, true))
        target.displayClientMessage(TextBuilder.playerVisionNeckSuffocationStart(), true)
    }

    fun tick(server: MinecraftServer) {
        suffocation.entries.removeIf { (id, start) ->
            val target = server.playerList.getPlayer(id) ?: return@removeIf true
            if (!target.isAlive) return@removeIf true
            val elapsed = server.tickCount - start
            if (elapsed in 10..20 && elapsed % 10 == 0 && target.health > 1f) {
                target.hurt(target.damageSources().magic(), 1f)
            }
            if (elapsed >= 40) target.sendSystemMessage(TextBuilder.playerVisionNeckSuffocationEnd())
            elapsed >= 40
        }
    }

    fun success(caster: ServerPlayer, target: ServerPlayer, rank: Int) {
        val display = target.displayName?.string ?: target.gameProfile.name
        if ("Silenced" in caster.tags) {
            ServerPlayNetworking.send(caster, PlayerVisionResultS2CPacket(true, 2, display, "", rank))
            return
        }
        val config = ModConfigManager.get()
        val magic = ManosabaMagics.findMatchingTag(target.tags)
        val tag = if (magic != null) ManosabaMagics.getMagicName(magic)
            else config.playerVisionPlayerTags[target.gameProfile.name] ?: config.playerVisionPlayerTags[display]
        val color = if (magic != null) ManosabaMagics.getMagicColor(magic) else config.playerVisionTags[tag]
        caster.sendSystemMessage(TextBuilder.playerVisionBroadcast(name(target), tag ?: "无", color ?: -1))

        val slots = when (rank) {
            3 -> 3
            2 -> 1
            else -> 0
        }
        val hotbar = List(slots) { index ->
            val stack = target.inventory.getItem(index)
            if (stack.isEmpty) "empty" else "${BuiltInRegistries.ITEM.getKey(stack.item)}|${stack.count}"
        }
        ServerPlayNetworking.send(caster, PlayerVisionResultS2CPacket(true, 2, display, tag ?: "无", rank, hotbar))
    }

    fun disconnect(id: UUID) { suffocation.remove(id) }
    fun reset() = suffocation.clear()
}
