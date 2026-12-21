package com.kuilunfuzhe.monvhua.magic.vision.gui

import com.kuilunfuzhe.monvhua.magic.vision.client.ClientVisionState
import com.kuilunfuzhe.monvhua.magic.vision.config.ModConfig
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.components.EditBox
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component

internal class PlayerVisionTagSettingsScreen(private val parent: Screen) : VisionTagScreen("幻视文本设置") {
    private var hexColorInput: EditBox? = null
    private var selectedColorIndex = 15
    private var previewColor = -1
    private var playerPage = 0
    private val playerPageSize = 5

    // Color grid position tracking for click detection
    private var colorGridX: Int = 0
    private var colorGridStartY: Int = 0
    private val colorBoxSize: Int = 16
    private val colorGridSpacing: Int = 2

    // Minecraft 16 colors with hex values
    private val mcColors = listOf(
        0xFF000000.toInt(),  // BLACK
        0xFF0000AA.toInt(),  // DARK_BLUE
        0xFF00AA00.toInt(),  // DARK_GREEN
        0xFF00AAAA.toInt(),  // DARK_AQUA
        0xFFAA0000.toInt(),  // DARK_RED
        0xFFAA00AA.toInt(),  // DARK_PURPLE
        0xFFFFAA00.toInt(),  // GOLD
        0xFFAAAAAA.toInt(),  // GRAY
        0xFF555555.toInt(),  // DARK_GRAY
        0xFF5555FF.toInt(),  // BLUE
        0xFF55FF55.toInt(),  // GREEN
        0xFF55FFFF.toInt(),  // AQUA
        0xFFFF5555.toInt(),  // RED
        0xFFFF55FF.toInt(),  // LIGHT_PURPLE
        0xFFFFFF55.toInt(),  // YELLOW
        0xFFFFFFFF.toInt()   // WHITE
    )

    override fun onTagSelected() {
        playerPage = 0
    }

    override fun init() {
        val config = ClientVisionState.cachedConfig ?: return
        tags(config.playerVisionTags.keys, 14, 90, 5) { config.playerVisionTags.getValue(it) }
        val input = EditBox(font, center - 100, 38, 100, 18, Component.literal("新标签名"))
        addRenderableWidget(input)
        val hex = EditBox(font, center + 10, 38, 70, 18, Component.literal("#FFFFFF"))
        hex.value = "#FFFFFF"
        hex.setResponder { parseHexColor(it)?.let { color -> previewColor = color } }
        hexColorInput = hex
        addRenderableWidget(hex)
        button("+", 0x55FF55, center + 102, 38, 20) {
            val tag = input.value.trim()
            val color = parseHexColor(hex.value.trim()) ?: mcColors[selectedColorIndex]
            if (tag.isNotEmpty() && change("pv_tag_add", tag + "|" + color)) {
                previewColor = -1
                selectTag(tag)
            }
        }
        colorGridX = center - 75
        colorGridStartY = 62
        val top = colorGridStartY + 2 * (colorBoxSize + colorGridSpacing) + 8
        val y = (selectedTag?.let { playerList(config, it, top) } ?: top) + 5
        addRenderableWidget(Button.builder(Component.literal("应用设置")) { onClose() }
            .pos(center - 110, y).size(100, 20).build())
        addRenderableWidget(Button.builder(Component.literal("取消")) { onClose() }
            .pos(center + 10, y).size(100, 20).build())
    }

    private fun playerList(config: ModConfig, tag: String, top: Int): Int {
        val online = players()
        val assignments = config.playerVisionPlayerTags
        val owners = assignments.filterValues { it == tag }.keys
        val last = (online.size - 1) / playerPageSize
        playerPage = playerPage.coerceIn(0, last)
        var y = top
        for (name in online.drop(playerPage * playerPageSize).take(playerPageSize)) {
            val assigned = name in owners
            val available = name !in assignments && owners.isEmpty()
            val color = when {
                assigned -> 0x55FF55
                available -> 0xCCCCCC
                else -> 0x555555
            }
            val label = (if (assigned) "✓ " else "+ ") + name
            button(label, color, center - 110, y, 180) {
                if (assigned) clear(name)
                else if (available && change("pv_player_tag_add", name + "|" + tag)) rebuildWidgets()
            }.active = assigned || available
            if (assigned) button("✕", 0xFF5555, center + 80, y, 16) { clear(name) }
            y += 20
        }
        if (last > 0) {
            if (playerPage > 0) button("←", 0, center - 50, y + 2, 16, 16, "上一页") {
                playerPage--
                rebuildWidgets()
            }
            val page = (playerPage + 1).toString() + "/" + (last + 1)
            button(page, 0xAAAAAA, center - 20, y + 2, 40, 16) {}
            if (playerPage < last) button("→", 0, center + 25, y + 2, 16, 16, "下一页") {
                playerPage++
                rebuildWidgets()
            }
            y += 24
        }
        deleteButton(tag, "pv_tag_remove", owners.size, y + 5)
        return y + 29
    }

    private fun clear(name: String) {
        if (change("pv_player_tag_clear", name)) rebuildWidgets()
    }

    override fun mouseClicked(mouseX: Double, mouseY: Double, button: Int): Boolean {
        // Check color grid clicks first
        for (i in mcColors.indices) {
            val col = i % 8
            val row = i / 8
            val bx = colorGridX + col * (colorBoxSize + colorGridSpacing)
            val by = colorGridStartY + row * (colorBoxSize + colorGridSpacing)

            if (mouseX >= bx && mouseX < bx + colorBoxSize &&
                mouseY >= by && mouseY < by + colorBoxSize
            ) {
                selectedColorIndex = i
                val colorInt = mcColors[i]
                val hex = String.format("#%06X", colorInt and 0xFFFFFF)
                hexColorInput?.value = hex
                previewColor = colorInt
                return true
            }
        }
        return super.mouseClicked(mouseX, mouseY, button)
    }

    private fun parseHexColor(hex: String): Int? {
        val digits = hex.removePrefix("#").trim()
        if (digits.length != 6) return null
        return digits.toIntOrNull(16)?.let { 0xFF000000.toInt() or it }
    }

    override fun render(guiGraphics: GuiGraphics, mouseX: Int, mouseY: Int, delta: Float) {
        super.render(guiGraphics, mouseX, mouseY, delta)
        val cx = this.width / 2

        guiGraphics.drawCenteredString(font, title, cx, 2, 0xFFFFFFFF.toInt())

        // Status line
        val config = ClientVisionState.cachedConfig
        val tagCount = config?.playerVisionTags?.size ?: 0
        guiGraphics.drawCenteredString(
            font, "人物幻视标签: $tagCount 个",
            cx, 12, 0xFFAAAAAA.toInt()
        )

        // Draw color grid (2 rows × 8 columns = 16 Minecraft colors)
        for (i in mcColors.indices) {
            val col = i % 8
            val row = i / 8
            val bx = colorGridX + col * (colorBoxSize + colorGridSpacing)
            val by = colorGridStartY + row * (colorBoxSize + colorGridSpacing)
            val colorInt = mcColors[i]
            val isSelected = selectedColorIndex == i

            // Fill the color square
            guiGraphics.fill(bx, by, bx + colorBoxSize, by + colorBoxSize, colorInt)

            // Draw selection border (white outline) or subtle border
            if (isSelected) {
                guiGraphics.renderOutline(bx - 1, by - 1, colorBoxSize + 2, colorBoxSize + 2, 0xFFFFFFFF.toInt())
            } else {
                guiGraphics.renderOutline(bx, by, colorBoxSize, colorBoxSize, 0xFF888888.toInt())
            }
        }

        // Color swatch preview next to hex input
        val hexInput = hexColorInput
        if (hexInput != null) {
            val swatchX = hexInput.x + hexInput.width + 4
            val swatchY = hexInput.y
            val swatchSize = hexInput.height
            guiGraphics.fill(swatchX, swatchY, swatchX + swatchSize, swatchY + swatchSize, previewColor)
            guiGraphics.renderOutline(swatchX, swatchY, swatchSize, swatchSize, 0xFF888888.toInt())
        }

        // Divider / hint for selected tag
        if (selectedTag != null) {
            guiGraphics.drawCenteredString(
                font, "── 管理标签: [$selectedTag] | 点击玩家分配/取消 ──",
                cx, 72, 0xFFFF55.toInt()
            )
        } else {
            guiGraphics.drawCenteredString(
                font, "点击上方标签管理 | 选择颜色后输入文本点击 + 创建",
                cx, 72, 0xFFAAAAAA.toInt()
            )
        }

        // Bottom summary
        val playerAssignments = config?.playerVisionPlayerTags
            ?.filter { it.value.isNotEmpty() }
            ?.map { "${it.key}[${it.value}]" }
            ?.joinToString(", ") ?: ""
        if (playerAssignments.isNotEmpty()) {
            guiGraphics.drawCenteredString(
                font, "已分配: $playerAssignments",
                cx, this.height - 14, 0xFF55FF55.toInt()
            )
        } else {
            guiGraphics.drawCenteredString(
                font, "暂无玩家分配",
                cx, this.height - 14, 0x555555.toInt()
            )
        }
    }

    override fun onClose() {
        minecraft?.setScreen(parent)
    }
}
