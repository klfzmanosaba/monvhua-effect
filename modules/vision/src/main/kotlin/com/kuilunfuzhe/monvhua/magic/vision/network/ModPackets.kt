package com.kuilunfuzhe.monvhua.magic.vision.network

import com.kuilunfuzhe.monvhua.magic.vision.ability.VisionLevelTracker
import com.kuilunfuzhe.monvhua.magic.vision.ability.block.BlockVisionHandler
import com.kuilunfuzhe.monvhua.magic.vision.ability.item.ItemVisionHandler
import com.kuilunfuzhe.monvhua.magic.vision.ability.player.PlayerVisionHandler
import com.kuilunfuzhe.monvhua.magic.vision.config.ModConfig
import com.kuilunfuzhe.monvhua.magic.vision.config.ModConfigManager
import com.kuilunfuzhe.monvhua.magic.vision.config.VisionLevel
import com.kuilunfuzhe.monvhua.magic.vision.config.VisionSchool
import com.kuilunfuzhe.monvhua.magic.vision.config.VisionSettings
import com.kuilunfuzhe.monvhua.magic.vision.event.VisionScene
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking
import net.minecraft.network.chat.Component
import net.minecraft.server.MinecraftServer
import net.minecraft.server.level.ServerPlayer

object ModPackets {
    fun registerServer() {
        PayloadTypeRegistry.playS2C().register(SceneSyncS2CPacket.ID, SceneSyncS2CPacket.STREAM_CODEC)
        PayloadTypeRegistry.playS2C().register(ConfigSyncS2CPacket.ID, ConfigSyncS2CPacket.STREAM_CODEC)
        PayloadTypeRegistry.playS2C().register(OpStatusSyncS2CPacket.ID, OpStatusSyncS2CPacket.STREAM_CODEC)
        PayloadTypeRegistry.playS2C().register(BlockVisionResultS2CPacket.ID, BlockVisionResultS2CPacket.STREAM_CODEC)
        PayloadTypeRegistry.playS2C().register(BlockVisionProgressS2CPacket.ID, BlockVisionProgressS2CPacket.STREAM_CODEC)
        PayloadTypeRegistry.playS2C().register(ItemVisionResultS2CPacket.ID, ItemVisionResultS2CPacket.STREAM_CODEC)
        PayloadTypeRegistry.playS2C().register(PlayerVisionResultS2CPacket.ID, PlayerVisionResultS2CPacket.STREAM_CODEC)
        PayloadTypeRegistry.playS2C().register(PlayerVisionCooldownResetS2CPacket.ID, PlayerVisionCooldownResetS2CPacket.STREAM_CODEC)
        PayloadTypeRegistry.playS2C().register(PlayerVisionWarningS2CPacket.ID, PlayerVisionWarningS2CPacket.STREAM_CODEC)
        PayloadTypeRegistry.playS2C().register(PlayerVisionTellrawSuppressS2CPacket.ID, PlayerVisionTellrawSuppressS2CPacket.STREAM_CODEC)
        PayloadTypeRegistry.playS2C().register(PlayerVisionLevelSyncS2CPacket.ID, PlayerVisionLevelSyncS2CPacket.STREAM_CODEC)

        // Register C2S packet types
        PayloadTypeRegistry.playC2S().register(BlockVisionRequestC2SPacket.ID, BlockVisionRequestC2SPacket.STREAM_CODEC)
        PayloadTypeRegistry.playC2S().register(ItemVisionRequestC2SPacket.ID, ItemVisionRequestC2SPacket.STREAM_CODEC)
        PayloadTypeRegistry.playC2S().register(ConfigUpdateC2SPacket.ID, ConfigUpdateC2SPacket.STREAM_CODEC)
        PayloadTypeRegistry.playC2S().register(PlayerVisionRequestC2SPacket.ID, PlayerVisionRequestC2SPacket.STREAM_CODEC)
        PayloadTypeRegistry.playC2S().register(PlayerVisionChargeStartC2SPacket.ID, PlayerVisionChargeStartC2SPacket.STREAM_CODEC)
        PayloadTypeRegistry.playC2S().register(PlayerVisionChargeCancelC2SPacket.ID, PlayerVisionChargeCancelC2SPacket.STREAM_CODEC)
        PayloadTypeRegistry.playC2S().register(PlayerVisionLookC2SPacket.ID, PlayerVisionLookC2SPacket.STREAM_CODEC)
        ServerPlayNetworking.registerGlobalReceiver(BlockVisionRequestC2SPacket.ID) { packet, ctx ->
            val player = ctx.player()
            val pos = packet.pos
            if (pos.x == packet.blockPosX && pos.y == packet.blockPosY && pos.z == packet.blockPosZ &&
                player.isAlive && !player.isSpectator && player.canInteractWithBlock(pos, 0.0)
            ) BlockVisionHandler.handleRequest(player, pos)
        }
        ServerPlayNetworking.registerGlobalReceiver(ItemVisionRequestC2SPacket.ID) { packet, ctx ->
            val player = ctx.player()
            if (!player.isAlive || player.isSpectator) return@registerGlobalReceiver
            val item = when (val slot = packet.slotIndex) {
                -1 -> player.mainHandItem
                in 0 until player.inventory.containerSize -> player.inventory.getItem(slot)
                else -> return@registerGlobalReceiver
            }
            ItemVisionHandler.handleRequest(player, item)
        }
        ServerPlayNetworking.registerGlobalReceiver(PlayerVisionRequestC2SPacket.ID) { packet, ctx ->
            PlayerVisionHandler.handleRequest(ctx.player(), packet)
        }
        ServerPlayNetworking.registerGlobalReceiver(PlayerVisionChargeStartC2SPacket.ID) { packet, ctx ->
            PlayerVisionHandler.handleChargeStart(ctx.player(), packet.targetName)
        }
        ServerPlayNetworking.registerGlobalReceiver(PlayerVisionChargeCancelC2SPacket.ID) { _, ctx ->
            PlayerVisionHandler.handleChargeCancel(ctx.player())
        }
        // Retain the legacy look packet; target selection is entirely local.
        ServerPlayNetworking.registerGlobalReceiver(PlayerVisionLookC2SPacket.ID) { _, _ -> }
        ServerPlayNetworking.registerGlobalReceiver(ConfigUpdateC2SPacket.ID) { packet, ctx ->
            changeSettings(ctx.player(), packet.settingKey, packet.value)
        }
    }

    private fun changeSettings(player: ServerPlayer, key: String, value: String) {
        val server = player.server ?: return
        if (!player.hasPermissions(2)) {
            player.displayClientMessage(Component.literal("你没有权限更改设置").withStyle { it.withColor(0xFF5555) }, true)
            return
        }
        val failure = applySetting(server, key, value)
        if (failure != null) {
            player.displayClientMessage(Component.literal(failure), true)
            VisionLevelTracker.refresh(player, force = true)
        }
    }

    fun applySetting(server: MinecraftServer, key: String, value: String): String? {
        val failure = ModConfigManager.update { VisionSettings.change(this, key, value) }
        if (failure != null) return failure
        if (key == "player_tag_add" || key == "player_tag_remove") {
            val player = server.playerList.getPlayerByName(value.substringBefore('|'))
            val tag = value.substringAfter('|')
            if (key == "player_tag_add") player?.addTag(tag) else player?.removeTag(tag)
        }
        if (key != "disable" || !VisionScene.change(server, false)) syncConfigToAll(server)
        return null
    }

    fun syncConfigToPlayer(player: ServerPlayer, levels: Map<VisionSchool, VisionLevel>, admin: Boolean) {
        val current = ModConfigManager.get()
        val config = if (admin) current else current.forPlayer(player.gameProfile.name, levels)
        ServerPlayNetworking.send(player, SceneSyncS2CPacket(VisionScene.recording()))
        ServerPlayNetworking.send(player, ConfigSyncS2CPacket(ModConfig.toJson(config)))
        ServerPlayNetworking.send(player, OpStatusSyncS2CPacket(admin))
    }

    fun syncConfigToAll(server: MinecraftServer) {
        server.playerList.players.forEach { VisionLevelTracker.refresh(it, force = true) }
    }
}
