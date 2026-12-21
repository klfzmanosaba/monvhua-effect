package com.kuilunfuzhe.monvhua.magic.vision.gui

import com.kuilunfuzhe.monvhua.magic.vision.ability.player.VisionGeometry
import com.kuilunfuzhe.monvhua.magic.vision.client.ClientVisionState
import com.kuilunfuzhe.monvhua.magic.vision.client.VisionTargets
import com.kuilunfuzhe.monvhua.magic.vision.client.notice
import com.kuilunfuzhe.monvhua.magic.vision.config.VisionLevel
import com.kuilunfuzhe.monvhua.magic.vision.network.PlayerVisionRequestC2SPacket
import com.kuilunfuzhe.monvhua.network.SafeClientNetworking
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import net.minecraft.world.entity.player.Player
import java.util.UUID

/** Only players shown in the original warning packet can be selected. */
internal class PlayerVisionSelectScreen(private val initial: Set<UUID>, private val parent: Screen?) : Screen(Component.literal("视野内玩家")) {
    private var tickCount = 0
    private var shown = emptyList<UUID>()

    override fun init() {
        rebuild(available())
    }

    private fun available(): List<Player> {
        val client = minecraft ?: return emptyList()
        return VisionTargets.visible(client).filter { it.uuid in initial }
    }

    private fun rebuild(targets: List<Player>) {
        clearWidgets()
        shown = targets.map { it.uuid }
        val cx = width / 2
        if (targets.isEmpty()) {
            val label = Component.literal("视野内无其他玩家").withStyle { it.withColor(0xAAAAAA) }
            addRenderableWidget(Button.builder(label) {}.pos(cx - 100, 30).size(200, 20).build())
        }
        targets.forEachIndexed { index, player ->
            val label = player.displayName?.string ?: player.gameProfile.name
            val id = player.uuid
            val text = Component.literal(label).withStyle { it.withColor(0x55FFFF) }
            addRenderableWidget(Button.builder(text) { select(id) }
                .pos(cx - 100, 30 + index * 25).size(200, 20).build())
        }
        addRenderableWidget(Button.builder(Component.literal("关闭")) { onClose() }
            .pos(cx - 50, 40 + targets.size * 25).size(100, 20).build())
    }

    private fun select(id: UUID) {
        val caster = minecraft?.player ?: return
        val target = available().firstOrNull { it.uuid == id }
        if (target != null && ClientVisionState.playerCooldown.ready) {
            val visible = VisionGeometry.isSeenBy(caster, target)
            SafeClientNetworking.send(PlayerVisionRequestC2SPacket(target.gameProfile.name, visible, fromPKey = true))
        }
        onClose()
    }

    override fun onClose() {
        minecraft?.setScreen(parent)
    }

    override fun tick() {
        if (++tickCount % 10 != 0) return
        val visible = available()
        if (visible.isEmpty()) {
            minecraft?.player?.notice("目标已离开视野范围")
            onClose()
        } else if (visible.map { it.uuid } != shown) {
            rebuild(visible)
        }
    }

    override fun render(graphics: GuiGraphics, mouseX: Int, mouseY: Int, delta: Float) {
        super.render(graphics, mouseX, mouseY, delta)
        graphics.drawCenteredString(font, title, width / 2, 8, -1)
        val caster = minecraft?.player ?: return
        val stage = when (ClientVisionState.playerLevel(caster)) {
            VisionLevel.PLAYER_VISION_LEVEL_3 -> "三阶段"
            VisionLevel.PLAYER_VISION_LEVEL_2 -> "二阶段"
            else -> return
        }
        graphics.drawCenteredString(font, "人物幻视" + stage, width / 2, 18, 0xFFAA00)
    }
}
