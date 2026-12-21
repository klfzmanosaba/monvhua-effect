package com.kuilunfuzhe.monvhua.magic.vision.event

import com.kuilunfuzhe.monvhua.magic.vision.ability.VisionLevelTracker
import com.kuilunfuzhe.monvhua.magic.vision.ability.block.BlockVisionHandler
import com.kuilunfuzhe.monvhua.magic.vision.ability.item.ItemVisionHandler
import com.kuilunfuzhe.monvhua.magic.vision.ability.player.PlayerVisionHandler
import com.kuilunfuzhe.monvhua.magic.vision.config.ModConfigManager
import com.kuilunfuzhe.monvhua.magic.vision.tracking.ItemTracker
import com.kuilunfuzhe.monvhua.magic.vision.tracking.ItemTrackingComponent
import com.kuilunfuzhe.monvhua.magic.vision.tracking.PlayerPathTracker
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents
import net.minecraft.server.MinecraftServer
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.level.storage.LevelResource

object ServerEventHandlers {
    fun register() {
        ServerPlayConnectionEvents.JOIN.register { handler, _, _ ->
            VisionLevelTracker.refresh(handler.player, force = true)
        }
        ServerPlayConnectionEvents.DISCONNECT.register { handler, _ ->
            VisionLevelTracker.disconnect(handler.player)
            PlayerVisionHandler.disconnect(handler.player)
        }
        ServerTickEvents.END_SERVER_TICK.register { server ->
            val tick = server.tickCount
            if (tick % 20 == 0) VisionLevelTracker.tickLevelChecks(server)
            if (tick % 1200 == 0) {
                val config = ModConfigManager.get()
                ItemTracker.pruneOldRecords(maxOf(180, config.blockL1AfterTime, config.blockL3AfterTime, config.itemL2VisionTime) + 60)
            }
            if (tick % 25 == 0 && ModConfigManager.isEnabled()) record(server)
            PlayerVisionHandler.tick(server)
        }
        ServerLifecycleEvents.SERVER_STARTED.register { server ->
            ItemTracker.load(server.getWorldPath(LevelResource.ROOT).normalize().toFile())
        }
        ServerLifecycleEvents.SERVER_STOPPING.register { server ->
            ItemTracker.save(server.getWorldPath(LevelResource.ROOT).normalize().toFile())
            VisionLevelTracker.reset()
            PlayerVisionHandler.reset()
            BlockVisionHandler.reset()
            ItemVisionHandler.reset()
        }
        ServerLivingEntityEvents.AFTER_DAMAGE.register { entity, source, _, _, _ ->
            val attacker = source.entity
            if (entity is ServerPlayer && attacker is ServerPlayer) PlayerVisionHandler.onAttack(attacker, entity)
        }
        ServerLivingEntityEvents.AFTER_DEATH.register { entity, _ ->
            if (entity is ServerPlayer) {
                PlayerVisionHandler.disconnect(entity)
                entity.server?.let { onPlayerDeath(entity, it) }
            }
        }
    }

    private fun record(server: MinecraftServer) {
        val now = System.currentTimeMillis()
        val excluded = ModConfigManager.get().excludedPlayers
        for (player in server.playerList.players) {
            val playerName = player.displayName?.string ?: player.gameProfile.name
            if (!player.isAlive || playerName in excluded || player.gameProfile.name in excluded) continue
            PlayerPathTracker.recordPosition(player, now)

            // Ensure main hand and offhand items have tracking UUIDs
            checkAndRecordItem(player.mainHandItem, playerName, now)
            checkAndRecordItem(player.offhandItem, playerName, now)
        }
    }

    private fun checkAndRecordItem(stack: net.minecraft.world.item.ItemStack, playerName: String, timestamp: Long) {
        if (stack.isEmpty) return
        ItemTrackingComponent.record(stack, playerName, timestamp)
    }

    private fun onPlayerDeath(player: ServerPlayer, server: MinecraftServer) {
        val config = ModConfigManager.get()

        // Clear ALL players' paths (same as /vision_optimize PathClear)
        if (config.pathClearOnDeath) {
            PlayerPathTracker.clearAllPaths(server)
        }

        // Clear all item holder records and record this death
        // (does NOT touch item tracking UUIDs — only clears the holder history)
        if (config.visionInterferenceOnDeath) {
            ItemTracker.clearAll()
            ItemTracker.clearDeathTimestamps()
            ItemTracker.recordPlayerDeath(player.displayName?.string ?: return, System.currentTimeMillis())
        }
    }
}
