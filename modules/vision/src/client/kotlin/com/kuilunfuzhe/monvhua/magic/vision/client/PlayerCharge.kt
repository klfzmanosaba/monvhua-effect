package com.kuilunfuzhe.monvhua.magic.vision.client

import com.kuilunfuzhe.monvhua.magic.vision.ability.player.VisionGeometry
import com.kuilunfuzhe.monvhua.magic.vision.client.ClientVisionState as State
import com.kuilunfuzhe.monvhua.magic.vision.config.ModConfig
import com.kuilunfuzhe.monvhua.magic.vision.config.VisionLevel
import com.kuilunfuzhe.monvhua.magic.vision.network.PlayerVisionChargeCancelC2SPacket
import com.kuilunfuzhe.monvhua.magic.vision.network.PlayerVisionChargeStartC2SPacket
import com.kuilunfuzhe.monvhua.magic.vision.network.PlayerVisionRequestC2SPacket
import com.kuilunfuzhe.monvhua.network.SafeClientNetworking
import net.minecraft.client.Minecraft
import net.minecraft.client.player.LocalPlayer
import net.minecraft.world.entity.player.Player
import net.minecraft.world.phys.EntityHitResult

internal object PlayerCharge {
    private val charge get() = State.playerCharge

    fun tick(client: Minecraft, player: LocalPlayer) {
        val cooldown = State.playerCooldown
        cooldown.tick()
        val config = State.cachedConfig ?: return
        val level = State.playerLevel(player)
        if (level == VisionLevel.NONE) return
        val held = VisionKeyBindings.itemVisionKey.isDown
        val target = (client.hitResult as? EntityHitResult)?.entity as? Player
        if (!held || charge.locked || !player.isCrouching || !player.mainHandItem.isEmpty || target == null) {
            cooldown.resetNotice()
            if (!held) cancel()
            return
        }
        if (!cooldown.ready) {
            if (State.isTellrawSuppressed()) cooldown.resetNotice()
            else if (cooldown.notice() != null) {
                val seconds = cooldown.wholeSeconds
                player.notice("人物幻视冷却还剩 " + (seconds / 60) + "分" + (seconds % 60) + "秒")
            }
            return
        }
        cooldown.resetNotice()
        if (!VisionGeometry.withinReach(player, target, level, config)) {
            val exposed = charge.target?.inView == true
            cancel()
            if (exposed) fail(player, config)
            return
        }
        val seen = VisionGeometry.isSeenBy(player, target)
        val ticks = when {
            VisionGeometry.canSelect(level) -> 10
            seen -> config.playerVisionRaidTime
            else -> config.playerVisionSneakTime
        }.coerceIn(10, 1200)
        if (charge.target == null) {
            val profile = target.gameProfile.name
            if (!SafeClientNetworking.send(PlayerVisionChargeStartC2SPacket(profile, seen))) return
            charge.start(PlayerTarget(profile, target.displayName?.string ?: profile, seen), ticks)
        }

        val start = charge.target ?: return
        if (player.hurtTime > 0) {
            cancel()
            fail(player, config)
            return
        }
        // A discovery still needs its initial charge record on the server.
        if (!start.inView && seen) {
            charge.release()
        } else if (!charge.advance(ticks)) {
            return
        }
        SafeClientNetworking.send(PlayerVisionRequestC2SPacket(start.profile, start.inView))
    }

    private fun cancel() {
        charge.target?.let { SafeClientNetworking.send(PlayerVisionChargeCancelC2SPacket(it.profile)) }
        charge.release()
    }

    private fun fail(player: LocalPlayer, config: ModConfig) {
        player.notice("幻视被阻挠了...")
        State.suppressTellraw(3)
        State.playerCooldown.beginMinutes(config.playerVisionFailCooldown)
    }
}
