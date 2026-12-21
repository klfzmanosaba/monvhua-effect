package com.kuilunfuzhe.monvhua.magic.vision.event

import com.kuilunfuzhe.monvhua.magic.vision.client.ClientVisionState as State
import com.kuilunfuzhe.monvhua.magic.vision.client.VisionMessages
import com.kuilunfuzhe.monvhua.magic.vision.config.ModConfig
import com.kuilunfuzhe.monvhua.magic.vision.gui.PlayerVisionSelectScreen
import com.kuilunfuzhe.monvhua.magic.vision.network.BlockVisionResultS2CPacket
import com.kuilunfuzhe.monvhua.magic.vision.network.ConfigSyncS2CPacket
import com.kuilunfuzhe.monvhua.magic.vision.network.ItemVisionResultS2CPacket
import com.kuilunfuzhe.monvhua.magic.vision.network.OpStatusSyncS2CPacket
import com.kuilunfuzhe.monvhua.magic.vision.network.PlayerVisionCooldownResetS2CPacket
import com.kuilunfuzhe.monvhua.magic.vision.network.PlayerVisionLevelSyncS2CPacket
import com.kuilunfuzhe.monvhua.magic.vision.network.PlayerVisionResultS2CPacket
import com.kuilunfuzhe.monvhua.magic.vision.network.PlayerVisionTellrawSuppressS2CPacket
import com.kuilunfuzhe.monvhua.magic.vision.network.PlayerVisionWarningS2CPacket
import com.kuilunfuzhe.monvhua.magic.vision.network.SceneSyncS2CPacket
import com.kuilunfuzhe.monvhua.magic.vision.util.TextBuilder
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking
import net.minecraft.client.Minecraft
import org.slf4j.LoggerFactory

internal object ClientEventHandlers {
    private val logger = LoggerFactory.getLogger("monvhua/vision")

    fun register() {
        ClientPlayNetworking.registerGlobalReceiver(SceneSyncS2CPacket.ID) { packet, _ ->
            State.scene(packet.running)
            val client = Minecraft.getInstance()
            if (!packet.running && client.screen is PlayerVisionSelectScreen) client.screen?.onClose()
        }
        ClientPlayNetworking.registerGlobalReceiver(OpStatusSyncS2CPacket.ID) { packet, _ ->
            State.isOp = packet.isOp
        }
        ClientPlayNetworking.registerGlobalReceiver(ConfigSyncS2CPacket.ID) { packet, _ ->
            State.cachedConfig = try {
                ModConfig.fromJson(packet.configJson)
            } catch (ex: RuntimeException) {
                logger.error("Ignoring invalid vision configuration", ex)
                null
            }
        }
        ClientPlayNetworking.registerGlobalReceiver(PlayerVisionLevelSyncS2CPacket.ID) { packet, _ ->
            State.syncLevel(packet.visionLevel)
        }
        ClientPlayNetworking.registerGlobalReceiver(PlayerVisionTellrawSuppressS2CPacket.ID) { packet, _ ->
            State.suppressTellraw(packet.durationSeconds)
        }
        ClientPlayNetworking.registerGlobalReceiver(PlayerVisionCooldownResetS2CPacket.ID) { _, _ ->
            State.playerCooldown.clear()
            Minecraft.getInstance().player?.displayClientMessage(TextBuilder.green("人物幻视冷却已重置"), true)
        }
        ClientPlayNetworking.registerGlobalReceiver(BlockVisionResultS2CPacket.ID) { packet, _ ->
            State.blockCharge.release()
            Minecraft.getInstance().player?.let { VisionMessages.block(it, packet) }
        }
        ClientPlayNetworking.registerGlobalReceiver(ItemVisionResultS2CPacket.ID) { packet, _ ->
            Minecraft.getInstance().player?.let { VisionMessages.item(it, packet) }
        }
        ClientPlayNetworking.registerGlobalReceiver(PlayerVisionWarningS2CPacket.ID) { packet, _ ->
            Minecraft.getInstance().player?.let { VisionMessages.warning(it, packet) }
        }
        ClientPlayNetworking.registerGlobalReceiver(PlayerVisionResultS2CPacket.ID) { packet, _ ->
            handlePlayerResult(packet)
        }
    }

    private fun handlePlayerResult(packet: PlayerVisionResultS2CPacket) {
        val player = Minecraft.getInstance().player ?: return
        val config = State.cachedConfig ?: return
        if (packet.success) {
            State.playerCooldown.beginMinutes(config.playerVisionSuccessCooldown)
            State.syncLevel(packet.visionLevel)
            VisionMessages.hotbar(player, packet)
        } else {
            State.playerCooldown.beginMinutes(config.playerVisionFailCooldown)
            // Discovery failures have a separate warning message.
            if (packet.resultType != 1) {
                if (!State.isTellrawSuppressed()) player.displayClientMessage(TextBuilder.playerVisionFail(), true)
                State.suppressTellraw(3)
            }
        }
    }
}
