package com.kuilunfuzhe.monvhua.magic.vision.client

import com.kuilunfuzhe.monvhua.magic.vision.ability.player.VisionGeometry
import com.kuilunfuzhe.monvhua.magic.vision.client.ClientVisionState as State
import com.kuilunfuzhe.monvhua.magic.vision.gui.PlayerVisionSelectScreen
import com.kuilunfuzhe.monvhua.magic.vision.gui.VisionSettingsScreen
import com.kuilunfuzhe.monvhua.magic.vision.network.BlockVisionRequestC2SPacket
import com.kuilunfuzhe.monvhua.magic.vision.network.ItemVisionRequestC2SPacket
import com.kuilunfuzhe.monvhua.magic.vision.network.PlayerVisionLookC2SPacket
import com.kuilunfuzhe.monvhua.network.SafeClientNetworking
import net.minecraft.client.Minecraft
import net.minecraft.client.player.LocalPlayer
import net.minecraft.network.chat.Component
import net.minecraft.world.phys.BlockHitResult
import net.minecraft.world.phys.HitResult

internal object VisionInput {
    fun tick(client: Minecraft) {
        val player = client.player ?: return
        State.silenceNotice.tick()
        while (VisionKeyBindings.settingsKey.consumeClick()) {
            if (State.isOp) VisionSettingsScreen.open()
            else player.notice("你没有权限打开设置页面")
        }
        while (VisionKeyBindings.playerSelectKey.consumeClick()) {
            selectPlayer(client, player)
        }
        State.itemCooldown.tick()
        // Always consume V clicks. Holding V with an empty hand is a separate action.
        while (VisionKeyBindings.itemVisionKey.consumeClick()) {
            if (!player.mainHandItem.isEmpty) inspectItem(player)
        }
        chargeBlock(client, player)
        PlayerCharge.tick(client, player)
    }

    private fun inspectItem(player: LocalPlayer) {
        val config = State.cachedConfig ?: return
        if (!State.canInspectItem(player)) return
        when {
            "Silenced" in player.tags -> if (State.silenceNotice.ready) {
                State.silenceNotice.beginSeconds(30)
                player.notice("因为某种援引幻视失效了...")
            }
            !State.itemCooldown.ready -> State.itemCooldown.notice()?.let {
                player.notice("物品幻视冷却还剩 " + it + " 秒")
            }
            SafeClientNetworking.send(ItemVisionRequestC2SPacket(-1)) ->
                State.itemCooldown.beginSeconds(config.itemCooldownTime)
        }
    }

    private fun chargeBlock(client: Minecraft, player: LocalPlayer) {
        val charge = State.blockCharge
        if ("Silenced" in player.tags) {
            if (charge.locked) charge.release()
            return
        }
        State.blockCooldown.tick()
        if (!State.canInspectBlock(player)) return
        val hit = client.hitResult as? BlockHitResult
        val held = client.options.keyUse.isDown
        if (!held || charge.locked || !player.isCrouching || hit == null || hit.type != HitResult.Type.BLOCK) {
            State.blockCooldown.resetNotice()
            if (!held) charge.release()
            return
        }
        if (!State.blockCooldown.ready) {
            State.blockCooldown.notice()?.let { player.notice("方块幻视冷却还剩 " + it + " 秒") }
            return
        }
        State.blockCooldown.resetNotice()
        val config = State.cachedConfig ?: return
        val duration = config.blockSearchTime.coerceIn(1, 60) * 20
        val pos = charge.target ?: hit.blockPos
        if (charge.target == null) charge.start(pos, duration)
        if (charge.advance(duration) && SafeClientNetworking.send(BlockVisionRequestC2SPacket(pos, pos.x, pos.y, pos.z))) {
            State.blockCooldown.beginSeconds(config.blockCooldownTime)
        }
    }

    private fun selectPlayer(client: Minecraft, player: LocalPlayer) {
        if (!VisionGeometry.canSelect(State.playerLevel(player))) return
        if (!State.playerCooldown.ready) {
            player.notice("人物幻视冷却还剩 " + State.playerCooldown.seconds + "秒")
            return
        }
        val targets = VisionTargets.visible(client)
        if (targets.isEmpty()) {
            player.notice("范围内没有人可以幻视...")
            return
        }
        val names = targets.map { it.gameProfile.name }
        if (SafeClientNetworking.send(PlayerVisionLookC2SPacket(names))) {
            client.setScreen(PlayerVisionSelectScreen(targets.map { it.uuid }.toSet(), client.screen))
        }
    }
}

internal fun LocalPlayer.notice(message: String) {
    displayClientMessage(Component.literal(message).withStyle { it.withColor(0xFF5555) }, true)
}
