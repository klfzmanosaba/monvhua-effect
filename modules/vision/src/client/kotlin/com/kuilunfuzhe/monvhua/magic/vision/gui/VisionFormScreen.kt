package com.kuilunfuzhe.monvhua.magic.vision.gui

import com.kuilunfuzhe.monvhua.magic.vision.client.ClientVisionState
import com.kuilunfuzhe.monvhua.magic.vision.config.ModConfig
import com.kuilunfuzhe.monvhua.magic.vision.config.VisionSchool
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.components.EditBox
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component

internal abstract class VisionFormScreen(
    private val parent: Screen,
    title: String,
    private val school: VisionSchool
) : Screen(Component.literal(title)) {
    private data class Label(val text: String, val x: Int, val y: Int, val color: Int = -1)

    private lateinit var form: VisionForm
    private val labels = mutableListOf<Label>()
    private val boxes = mutableMapOf<String, EditBox>()
    private var message: String? = null
    private lateinit var submit: Button
    private val itemPanel get() = school == VisionSchool.ITEM
    private val center get() = width / 2

    override fun init() {
        labels.clear()
        boxes.clear()
        form = VisionForm(school, ClientVisionState.cachedConfig ?: ModConfig())
        var y = if (itemPanel) 30 else 28
        form.rows.forEachIndexed { index, row ->
            addRow(row, y)
            y += spacing(index, row)
        }
        submit = Button.builder(Component.literal("应用设置")) {
            val updates = revalidate() ?: return@builder
            for ((key, value) in updates) VisionSettingsScreen.sendConfigUpdate(key, value)
            minecraft?.setScreen(parent)
        }.pos(center - 60, y).size(120, 20).build()
        addRenderableWidget(submit)
        addRenderableWidget(Button.builder(Component.literal("返回")) {
            minecraft?.setScreen(parent)
        }.pos(center - 50, y + 25).size(100, 20).build())
        revalidate()
    }

    private fun spacing(index: Int, row: VisionForm.Row): Int = when {
        index == form.rows.lastIndex -> if (itemPanel) 36 else 28
        itemPanel -> if (row.resetKey != null) 32 else 28
        school == VisionSchool.PLAYER && index in 3..4 -> 28
        else -> 26
    }

    private fun addRow(row: VisionForm.Row, y: Int) {
        val keys = row.keys
        val color = if (keys.first() == "item_l1_display") 0xFF55FF55.toInt() else -1
        labels.add(Label(row.label, center - 150, y - 12, color))
        when {
            row.resetKey != null -> addLevel(row, y)
            keys.size == 3 -> {
                keys.forEachIndexed { i, key -> input(key, center - 150 + i * 60, y, 50, "XYZ"[i].toString()) }
                labels.add(Label("---", center - 94, y + 2))
                labels.add(Label("---", center - 34, y + 2))
            }
            keys.size == 2 -> {
                input(keys[0], center - 150, y, 80, "min")
                labels.add(Label("---", center - 64, y + 2))
                input(keys[1], center - 60, y, 80, "max")
            }
            keys.first().endsWith("_scoreboard") ->
                input(keys.first(), center - 150, y, 300, row.label, if (itemPanel) 20 else 18)
            itemPanel -> input(keys.first(), center - 50, y, 100, row.label)
            else -> input(keys.first(), center - 150, y, 200, row.label)
        }
    }

    private fun addLevel(row: VisionForm.Row, y: Int) {
        labels.add(Label("[infinity]", center - 100, y - 12, 0xFFFF5555.toInt()))
        input(row.keys[0], center - 100, y, 80, row.label + " min")
        labels.add(Label("---", center - 14, y + 2))
        input(row.keys[1], center + 20, y, 80, row.label + " max")
        val text = Component.literal("重置").withStyle { it.withColor(0xFF5555) }
        addRenderableWidget(Button.builder(text) {
            if (VisionSettingsScreen.sendConfigUpdate(requireNotNull(row.resetKey), "")) {
                form.reset(row)
                row.keys.forEach { key -> boxes.getValue(key).value = "" }
                revalidate()
            }
        }.pos(center + 110, y).size(if (itemPanel) 45 else 40, 18).build())
    }

    private fun input(key: String, x: Int, y: Int, w: Int, hint: String, h: Int = 18) {
        val box = EditBox(font, x, y, w, h, Component.literal(hint))
        box.value = form[key]
        box.setResponder {
            form[key] = it
            revalidate()
        }
        addRenderableWidget(box)
        boxes[key] = box
    }

    private fun revalidate(): List<Pair<String, String>>? {
        val changes = try {
            form.updates().also { message = null }
        } catch (invalid: IllegalArgumentException) {
            message = invalid.message ?: "设置无效"
            null
        }
        submit.active = changes != null
        val invalid = form.invalidRow?.keys.orEmpty()
        boxes.forEach { (key, box) ->
            box.setTextColor(if (key in invalid) 0xFFFF5555.toInt() else 0xFFE0E0E0.toInt())
        }
        return changes
    }

    override fun render(graphics: GuiGraphics, mouseX: Int, mouseY: Int, delta: Float) {
        super.render(graphics, mouseX, mouseY, delta)
        graphics.drawCenteredString(font, title, center, if (itemPanel) 8 else 4, -1)
        val prefix = when (school) {
            VisionSchool.ITEM -> "注: 计分板 "
            VisionSchool.PLAYER -> "计分板: "
            VisionSchool.BLOCK -> "约束: 附近 < 不久前区间 < 最近区间 < 曾经区间 | 计分板 "
        }
        val note = prefix + "min<max 且范围不可重叠(相邻边界除外)"
        graphics.drawCenteredString(font, note, center, height - 26, 0xFFFFAA00.toInt())
        message?.let { graphics.drawCenteredString(font, "错误: " + it, center, height - 14, 0xFFFF5555.toInt()) }
        for (label in labels) graphics.drawString(font, label.text, label.x, label.y, label.color)
    }
}
