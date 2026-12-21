package com.kuilunfuzhe.monvhua.magic.vision.ability

import com.kuilunfuzhe.monvhua.magic.vision.config.ModConfigManager
import com.kuilunfuzhe.monvhua.magic.vision.config.VisionLevel
import com.kuilunfuzhe.monvhua.magic.vision.config.VisionSchool
import com.kuilunfuzhe.monvhua.magic.vision.event.VisionScene
import com.kuilunfuzhe.monvhua.magic.vision.network.ModPackets
import com.kuilunfuzhe.monvhua.magic.vision.network.PlayerVisionLevelSyncS2CPacket
import com.kuilunfuzhe.monvhua.magic.vision.util.ScoreboardChecker
import com.kuilunfuzhe.monvhua.magic.vision.util.TextBuilder
import java.util.UUID
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking
import net.minecraft.server.MinecraftServer
import net.minecraft.server.level.ServerPlayer

object VisionLevelTracker {
    private class LastSeen {
        val levels = mutableMapOf<VisionSchool, VisionLevel>()
        var lastDowngrade = 0L
        var admin = false
    }

    private val seen = mutableMapOf<UUID, LastSeen>()

    fun resolve(player: ServerPlayer, school: VisionSchool): VisionLevel {
        if (!VisionScene.recording()) return VisionLevel.NONE
        val config = ModConfigManager.get()
        val name = player.gameProfile.name
        val display = player.displayName?.string ?: name
        if (!config.enabled || name in config.excludedPlayers || display in config.excludedPlayers) return VisionLevel.NONE
        val key = if (name in school.overrides(config) || name in config.playerTags) name else display
        return school.resolve(config, key, player.tags) { objective ->
            player.server?.scoreboard?.getObjective(objective)?.let { ScoreboardChecker.getScore(player, it) }
        }
    }

    fun refresh(player: ServerPlayer, force: Boolean = false) {
        val previous = seen.getOrPut(player.uuid) { LastSeen() }
        val admin = player.hasPermissions(2)
        var changed = force || previous.admin != admin
        previous.admin = admin
        for (school in VisionSchool.entries) {
            val level = resolve(player, school)
            val old = previous.levels.put(school, level)
            if (old == level) continue
            changed = true
            val config = ModConfigManager.get()
            val hasAccess = config.mode == com.kuilunfuzhe.monvhua.magic.vision.config.AccessMode.ALL_MEMBERS ||
                config.hasVisionAccess(player.displayName?.string ?: player.gameProfile.name)
            if (hasAccess && old != null && old != VisionLevel.NONE && level != VisionLevel.NONE) {
                if (school.levels.indexOf(old) > school.levels.indexOf(level)) {
                    val now = System.currentTimeMillis()
                    if (now - previous.lastDowngrade >= 3000L) {
                        player.sendSystemMessage(TextBuilder.visionLevelDown())
                        previous.lastDowngrade = now
                    }
                } else announce(player, old, level)
            }
        }
        if (!changed) return
        ModPackets.syncConfigToPlayer(player, previous.levels, admin)
        val rank = VisionSchool.PLAYER.levels.indexOf(previous.levels.getValue(VisionSchool.PLAYER)) + 1
        ServerPlayNetworking.send(player, PlayerVisionLevelSyncS2CPacket(rank))
    }

    private fun announce(player: ServerPlayer, old: VisionLevel, level: VisionLevel) {
        when (level) {
            VisionLevel.BLOCK_LEVEL_2 -> player.sendSystemMessage(TextBuilder.blockVisionLevelUp1to2())
            VisionLevel.BLOCK_LEVEL_3 -> {
                player.sendSystemMessage(TextBuilder.blockVisionLevelUpTo3_line1())
                player.sendSystemMessage(TextBuilder.blockVisionLevelUpTo3_line2())
                player.sendSystemMessage(TextBuilder.blockVisionLevelUpTo3_line3())
            }
            VisionLevel.ITEM_LEVEL_2 -> player.sendSystemMessage(TextBuilder.itemVisionLevelUp1to2())
            VisionLevel.PLAYER_VISION_LEVEL_2, VisionLevel.PLAYER_VISION_LEVEL_3 -> {
                if (old == VisionLevel.PLAYER_VISION_LEVEL_2) {
                    player.sendSystemMessage(TextBuilder.playerVisionLevelUp2to3())
                } else {
                    player.sendSystemMessage(TextBuilder.playerVisionLevelUpEnhanced())
                    player.sendSystemMessage(TextBuilder.playerVisionLevelUpKeyHint())
                }
            }
            else -> Unit
        }
    }

    fun tickLevelChecks(server: MinecraftServer) {
        server.playerList.players.forEach { refresh(it) }
    }

    fun disconnect(player: ServerPlayer) { seen.remove(player.uuid) }
    fun reset() { seen.clear() }
}
