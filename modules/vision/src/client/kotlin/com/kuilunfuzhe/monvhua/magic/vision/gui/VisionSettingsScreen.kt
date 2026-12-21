package com.kuilunfuzhe.monvhua.magic.vision.gui

import com.kuilunfuzhe.monvhua.magic.vision.client.ClientVisionState
import com.kuilunfuzhe.monvhua.magic.vision.config.AccessMode
import com.kuilunfuzhe.monvhua.magic.vision.config.VisionSettings
import com.kuilunfuzhe.monvhua.magic.vision.network.ConfigUpdateC2SPacket
import com.kuilunfuzhe.monvhua.network.SafeClientNetworking
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component

class VisionSettingsScreen : Screen(Component.literal("Vision Optimize 设置")) {
    override fun init() {
        val config = ClientVisionState.cachedConfig ?: return
        val all = config.mode == AccessMode.ALL_MEMBERS

        option("禁用", 40, config.enabled, 0xFF5555) { toggle("disable") }
        option("启用", 65, !config.enabled, 0x55FF55) { toggle("enable") }
        option("全员使用", 90, !all) { toggle("AllMember") }
        option("特定标签使用", 115, all, 0xAAAAAA) { toggle("TagMember") }
        option("特定标签设置", 145, !all, 0xAAAAAA) { minecraft?.setScreen(TagSettingsScreen(this)) }
        option("物品幻视设置", 175) { minecraft?.setScreen(ItemVisionSettingsScreen(this)) }
        option("方块幻视设置", 200) { minecraft?.setScreen(BlockVisionSettingsScreen(this)) }
        option("人物幻视设置", 230) { minecraft?.setScreen(PlayerVisionSettingsScreen(this)) }
        option("特殊文本输出", 260) { minecraft?.setScreen(ManosabaSettingsScreen(this)) }
        addRenderableWidget(Button.builder(Component.literal("关闭")) { onClose() }
            .pos(width / 2 - 50, 295).size(100, 20).build())
    }

    private fun option(text: String, y: Int, enabled: Boolean = true, color: Int = 0xFFFF55, click: () -> Unit) {
        val label = Component.literal(text).withStyle { it.withColor(if (enabled) color else 0x555555) }
        val button = Button.builder(label) { click() }.pos(width / 2 - 100, y).size(200, 20).build()
        button.active = enabled
        addRenderableWidget(button)
    }

    private fun toggle(key: String) {
        val config = ClientVisionState.cachedConfig ?: return
        if (sendConfigUpdate(key, "")) {
            VisionSettings.change(config, key, "")
            rebuildWidgets()
        }
    }

    override fun render(graphics: GuiGraphics, mouseX: Int, mouseY: Int, delta: Float) {
        super.render(graphics, mouseX, mouseY, delta)
        graphics.drawCenteredString(font, title, width / 2, 8, -1)
        val config = ClientVisionState.cachedConfig ?: return

        val tags = config.accessTags.joinToString(", ")
        val mode = if (config.mode == AccessMode.ALL_MEMBERS) "全员模式" else "标签模式"
        graphics.drawCenteredString(font, "当前权限标签: " + tags, width / 2, 22, 0xFFFF55)
        val assignments = config.playerTags.flatMap { (name, tags) -> tags.map { name + "[" + it + "]" } }
        if (assignments.isNotEmpty()) {
            graphics.drawCenteredString(font, "玩家标签分配: " + assignments.joinToString(", "),
                width / 2, height - 28, 0xFFAAAAAA.toInt())
        }
        graphics.drawCenteredString(font, "当前模式: " + mode, width / 2, height - 14, 0xFFAAAAAA.toInt())
    }

    companion object {
        fun open() {
            if (ClientVisionState.isOp && ClientVisionState.cachedConfig != null) {
                Minecraft.getInstance().setScreen(VisionSettingsScreen())
            }
        }

        fun sendConfigUpdate(key: String, value: String): Boolean =
            ClientVisionState.isOp && SafeClientNetworking.send(ConfigUpdateC2SPacket(key, value))
    }
}
