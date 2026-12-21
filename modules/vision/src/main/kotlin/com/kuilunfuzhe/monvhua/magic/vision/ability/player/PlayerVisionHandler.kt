package com.kuilunfuzhe.monvhua.magic.vision.ability.player

import com.kuilunfuzhe.monvhua.magic.vision.ability.VisionLevelTracker
import com.kuilunfuzhe.monvhua.magic.vision.ability.player.VisionEffects.name
import com.kuilunfuzhe.monvhua.magic.vision.config.ModConfigManager
import com.kuilunfuzhe.monvhua.magic.vision.config.VisionLevel
import com.kuilunfuzhe.monvhua.magic.vision.config.VisionSchool
import com.kuilunfuzhe.monvhua.magic.vision.network.PlayerVisionRequestC2SPacket
import com.kuilunfuzhe.monvhua.magic.vision.network.PlayerVisionResultS2CPacket
import com.kuilunfuzhe.monvhua.magic.vision.network.PlayerVisionTellrawSuppressS2CPacket
import com.kuilunfuzhe.monvhua.magic.vision.util.TextBuilder
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking
import net.minecraft.network.chat.Component
import net.minecraft.server.MinecraftServer
import net.minecraft.server.level.ServerPlayer
import java.util.UUID

object PlayerVisionHandler {
    private data class Discovery(val target: UUID, val deadline: Int)

    private val cooldowns = mutableMapOf<String, Long>()
    private val charges = mutableMapOf<UUID, VisionCharge>()
    private val discoveries = mutableMapOf<UUID, Discovery>()

    fun getPlayerVisionLevel(player: ServerPlayer) = VisionLevelTracker.resolve(player, VisionSchool.PLAYER)

    private fun findTarget(caster: ServerPlayer, profile: String, level: VisionLevel): ServerPlayer? {
        if (level == VisionLevel.NONE || caster.uuid in discoveries || profile.isBlank()) return null
        val remaining = (cooldowns[caster.gameProfile.name] ?: 0L) - System.currentTimeMillis()
        if (remaining > 0L) {
            caster.displayClientMessage(Component.literal("人物幻视冷却还剩 ${remaining / 1000}秒"), true)
            return null
        }
        val players = caster.server?.playerList ?: return null
        val target = players.getPlayerByName(profile)
            ?: players.players.singleOrNull { it.displayName?.string == profile }
            ?: return null
        return target.takeIf { VisionGeometry.withinReach(caster, it, level, ModConfigManager.get()) }
    }

    private fun aiming(caster: ServerPlayer, target: ServerPlayer): Boolean =
        caster.isShiftKeyDown && caster.mainHandItem.isEmpty &&
            VisionGeometry.facing(caster, target) > 0.3 && caster.hasLineOfSight(target)

    fun handleChargeStart(caster: ServerPlayer, targetName: String) {
        if (caster.uuid in charges) return
        val server = caster.server ?: return
        val level = getPlayerVisionLevel(caster)
        val target = findTarget(caster, targetName, level) ?: return
        if (!aiming(caster, target)) return
        val seen = VisionGeometry.isSeenBy(caster, target)
        val charge = VisionCharge(target.uuid, level, seen, server.tickCount, ModConfigManager.get())
        charge.advance(server.tickCount, seen)
        charges[caster.uuid] = charge
        if (charge.basic && seen) {
            target.displayClientMessage(TextBuilder.playerVisionInViewWarning(name(caster)), true)
            notifyWitnesses(server, caster, target, charge)
        }
    }

    fun handleChargeCancel(caster: ServerPlayer) { charges.remove(caster.uuid) }

    fun handleRequest(caster: ServerPlayer, packet: PlayerVisionRequestC2SPacket) {
        val server = caster.server ?: return
        val level = getPlayerVisionLevel(caster)
        val target = findTarget(caster, packet.targetName, level) ?: return
        val seen = VisionGeometry.isSeenBy(caster, target)
        if (packet.fromPKey) {
            if (!VisionGeometry.canSelect(level) || VisionGeometry.facing(caster, target) <= 0.766) return
            charges.remove(caster.uuid)
        } else {
            val charge = charges.remove(caster.uuid) ?: return
            if (!aiming(caster, target)) return
            charge.advance(server.tickCount, seen)
            when (charge.decide(target.uuid, level, seen, server.tickCount)) {
                VisionCharge.Decision.REJECT -> return
                VisionCharge.Decision.DISCOVERED -> return discover(caster, target, server.tickCount)
                VisionCharge.Decision.COMPLETE -> Unit
            }
        }
        if (VisionGeometry.canSelect(level)) VisionEffects.warn(target, caster, packet.fromPKey, seen)
        else VisionEffects.notifyTarget(target, caster, discovered = false, seen = seen)
        success(caster, target, level)
    }

    private fun success(caster: ServerPlayer, target: ServerPlayer, level: VisionLevel) {
        setCooldown(caster, ModConfigManager.get().playerVisionSuccessCooldown)
        VisionEffects.success(caster, target, VisionSchool.PLAYER.levels.indexOf(level) + 1)
    }

    private fun discover(caster: ServerPlayer, target: ServerPlayer, tick: Int) {
        val seconds = ModConfigManager.get().playerVisionReactionTime
        discoveries[caster.uuid] = Discovery(target.uuid, tick + seconds * 20)
        target.displayClientMessage(TextBuilder.playerVisionDiscovered(name(caster)), true)
        caster.displayClientMessage(TextBuilder.playerVisionDiscoveredCaster(name(target)), true)
        val packet = PlayerVisionTellrawSuppressS2CPacket(seconds)
        ServerPlayNetworking.send(caster, packet)
        ServerPlayNetworking.send(target, packet)
        ServerPlayNetworking.send(caster, PlayerVisionResultS2CPacket(false, 1, target.gameProfile.name, "", 1))
    }

    fun onAttack(attacker: ServerPlayer, victim: ServerPlayer) {
        val server = attacker.server ?: return
        val attempt = discoveries[attacker.uuid]
        if (attempt?.target == victim.uuid) {
            discoveries.remove(attacker.uuid)
            val level = getPlayerVisionLevel(attacker)
            if (server.tickCount < attempt.deadline && level == VisionLevel.PLAYER_VISION_LEVEL_1 &&
                attacker.level() === victim.level()
            ) {
                VisionEffects.notifyTarget(victim, attacker, discovered = true, seen = true)
                success(attacker, victim, level)
            } else fail(attacker, victim)
        }

        val pending = discoveries.remove(victim.uuid)
        if (charges.remove(victim.uuid) != null || pending != null) {
            attacker.sendSystemMessage(TextBuilder.playerVisionInterrupted(name(victim)))
            fail(victim, pending?.let { server.playerList.getPlayer(it.target) })
        }
    }

    private fun fail(caster: ServerPlayer, target: ServerPlayer?) {
        setCooldown(caster, ModConfigManager.get().playerVisionFailCooldown)
        val suppression = PlayerVisionTellrawSuppressS2CPacket(3)
        for (player in listOfNotNull(caster, target)) {
            player.displayClientMessage(TextBuilder.playerVisionFail(), true)
            ServerPlayNetworking.send(player, suppression)
        }
        ServerPlayNetworking.send(caster, PlayerVisionResultS2CPacket(false, 0, target?.gameProfile?.name.orEmpty(), ""))
    }

    private fun notifyWitnesses(server: MinecraftServer, caster: ServerPlayer, target: ServerPlayer, charge: VisionCharge) {
        val config = ModConfigManager.get()
        for (witness in server.playerList.players) {
            if (witness === target || witness === caster) continue
            if (witness.level() !== caster.level() || witness.distanceTo(caster) > config.playerVisionThirdPerspectiveDistance ||
                !VisionGeometry.isSeenBy(target, witness) || !VisionGeometry.isSeenBy(caster, witness) ||
                !witness.hasLineOfSight(caster)
            ) {
                charge.witnesses.remove(witness.uuid)
                continue
            }
            if (charge.seen) {
                witness.sendSystemMessage(TextBuilder.playerVisionThirdPartyRaid(name(caster), name(target)))
            } else {
                val ticks = charge.witnesses.getOrDefault(witness.uuid, 0) + 5
                charge.witnesses[witness.uuid] = ticks
                if (ticks >= config.playerVisionDiscoverTime) {
                    charge.witnesses.remove(witness.uuid)
                    witness.sendSystemMessage(TextBuilder.playerVisionThirdPartySneak(name(caster), name(target)))
                }
            }
        }
    }

    fun tick(server: MinecraftServer) {
        VisionEffects.tick(server)
        val tick = server.tickCount
        discoveries.entries.removeIf { (id, state) ->
            if (tick < state.deadline) return@removeIf false
            server.playerList.getPlayer(id)?.let { fail(it, server.playerList.getPlayer(state.target)) }
            true
        }
        charges.entries.removeIf { (id, charge) ->
            val caster = server.playerList.getPlayer(id) ?: return@removeIf true
            val target = server.playerList.getPlayer(charge.targetId) ?: return@removeIf true
            if (charge.expired(tick) || !VisionGeometry.withinReach(caster, target, charge.level, ModConfigManager.get()) ||
                charge.level != getPlayerVisionLevel(caster)
            ) return@removeIf true
            if (aiming(caster, target)) charge.advance(tick, VisionGeometry.isSeenBy(caster, target))
            if (tick % 5 == 0 && charge.basic && !charge.seen) notifyWitnesses(server, caster, target, charge)
            false
        }
    }

    private fun setCooldown(player: ServerPlayer, minutes: Int) {
        cooldowns[player.gameProfile.name] = System.currentTimeMillis() + minutes * 60_000L
    }

    fun clearCooldown(playerName: String) { cooldowns.remove(playerName) }

    fun disconnect(player: ServerPlayer) {
        val id = player.uuid
        charges.entries.removeIf { it.key == id || it.value.targetId == id }
        discoveries.entries.removeIf { it.key == id || it.value.target == id }
        VisionEffects.disconnect(id)
    }

    fun reset() {
        charges.clear()
        discoveries.clear()
        cooldowns.clear()
        VisionEffects.reset()
    }
}
