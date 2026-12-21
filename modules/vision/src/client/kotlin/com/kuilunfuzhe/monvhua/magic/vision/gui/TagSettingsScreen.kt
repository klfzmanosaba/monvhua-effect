package com.kuilunfuzhe.monvhua.magic.vision.gui

import com.kuilunfuzhe.monvhua.magic.vision.client.ClientVisionState
import com.kuilunfuzhe.monvhua.magic.vision.client.VisionKeyBindings
import com.kuilunfuzhe.monvhua.magic.vision.config.AccessMode
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.components.EditBox
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component

internal class TagSettingsScreen(private val parent: Screen) : VisionTagScreen("特定标签设置") {
    private var selectedPlayer: String? = null

    override fun onTagSelected() {
        selectedPlayer = null
    }

    override fun init() {
        val config = ClientVisionState.cachedConfig ?: return
        tags(config.accessTags, 12, 80, Int.MIN_VALUE) { 0xCCCCCC }
        val input = EditBox(font, center - 80, 36, 120, 18, Component.literal("新标签名"))
        addRenderableWidget(input)
        button("+", 0x55FF55, center + 46, 36, 20) {
            val tag = input.value.trim()
            if (tag.isNotEmpty() && change("open_tag_add", tag)) selectTag(tag)
        }

        var y = 64
        val tag = selectedTag
        if (tag != null) {
            val assigned = config.playerTags.filterValues { tag in it }.keys
            for (name in players()) {
                playerRow(name, tag, name in assigned, y)
                y += 20
            }
            val enabled = tag in config.tagVisionEnabled
            val text = if (enabled) "幻视: ✓ 开启" else "幻视: ✕ 关闭"
            button(text, if (enabled) 0x55FF55 else 0xFF5555, center - 110, y + 5, 220) {
                val key = if (enabled) "tag_vision_disable" else "tag_vision_enable"
                if (change(key, tag)) rebuildWidgets()
            }
            deleteButton(tag, "open_tag_remove", assigned.size, y + 29)
            y += 53
        }
        addRenderableWidget(Button.builder(Component.literal("返回")) { minecraft?.setScreen(parent) }
            .pos(center - 50, y + 5).size(100, 20).build())
    }

    private fun playerRow(name: String, tag: String, assigned: Boolean, y: Int) {
        val selected = name == selectedPlayer
        val color = when {
            selected -> 0xFFFF55
            assigned -> 0x55FF55
            else -> 0xCCCCCC
        }
        val label = (if (assigned) "✓ " else "+ ") + name + if (selected) " ◀" else ""
        button(label, color, center - 105, y, 180) {
            when {
                !assigned -> assign("player_tag_add", name, tag)
                selected -> assign("player_tag_remove", name, tag)
                else -> {
                    selectedPlayer = name
                    rebuildWidgets()
                }
            }
        }
        if (assigned) {
            button("✕", 0xFF5555, center + 80, y, 16) { assign("player_tag_remove", name, tag) }
        }
    }

    private fun assign(key: String, name: String, tag: String) {
        if (change(key, name + "|" + tag)) {
            selectedPlayer = null
            rebuildWidgets()
        }
    }

    override fun keyPressed(keyCode: Int, scanCode: Int, modifiers: Int): Boolean {
        val name = selectedPlayer
        val tag = selectedTag
        if (name != null && tag != null && VisionKeyBindings.selectKey.matches(keyCode, scanCode)) {
            assign("player_tag_remove", name, tag)
            return true
        }
        return super.keyPressed(keyCode, scanCode, modifiers)
    }

    override fun render(guiGraphics: GuiGraphics, mouseX: Int, mouseY: Int, delta: Float) {
        super.render(guiGraphics, mouseX, mouseY, delta)
        val cx = this.width / 2

        guiGraphics.drawCenteredString(font, title, cx, 2, 0xFFFFFFFF.toInt())

        val config = ClientVisionState.cachedConfig

        // Status line
        val tagCount = config?.accessTags?.size ?: 0
        val visionTagCount = config?.tagVisionEnabled?.size ?: 0
        val modeStr = when (config?.mode) {
            AccessMode.ALL_MEMBERS -> "全员模式"
            AccessMode.TAG_MEMBER -> "标签模式"
            else -> "未知"
        }
        guiGraphics.drawCenteredString(
            font, "模式: $modeStr | 权限标签: $tagCount | 幻视标签: $visionTagCount",
            cx, 11, 0xFFAAAAAA.toInt()
        )

        // Divider / hint
        if (selectedTag != null) {
            val tagVisionOn = config?.tagVisionEnabled?.contains(selectedTag) == true
            val visionStatus = if (tagVisionOn) "幻视✓" else "幻视✕"
            guiGraphics.drawCenteredString(
                font, "── 管理标签: [$selectedTag] $visionStatus | 点击+添加 点击✓选中 选择键删除 ──",
                cx, 62, 0xFFFF55.toInt()
            )
        } else {
            guiGraphics.drawCenteredString(
                font, "点击上方标签进行管理 | 输入新标签名点击 + 创建",
                cx, 62, 0xFFAAAAAA.toInt()
            )
        }

        // Bottom summary
        val playerTagsMap = config?.playerTags ?: emptyMap()
        val summary = playerTagsMap
            .filter { it.value.isNotEmpty() }
            .flatMap { (player, playerTags) -> playerTags.map { "$player[$it]" } }
            .joinToString(", ")
        if (summary.isNotEmpty()) {
            guiGraphics.drawCenteredString(
                font, "已分配: $summary",
                cx, this.height - 14, 0xFF55FF55.toInt()
            )
        } else {
            guiGraphics.drawCenteredString(
                font, "暂无玩家标签分配",
                cx, this.height - 14, 0x555555.toInt()
            )
        }

        // Select key hint
        if (selectedPlayer != null) {
            guiGraphics.drawCenteredString(
                font, "按选择键(R)删除 [$selectedPlayer] 的标签 [$selectedTag]",
                cx, this.height - 28, 0xFFFF55.toInt()
            )
        }
    }
}
