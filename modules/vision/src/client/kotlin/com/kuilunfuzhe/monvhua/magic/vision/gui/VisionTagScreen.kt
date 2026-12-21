package com.kuilunfuzhe.monvhua.magic.vision.gui

import com.kuilunfuzhe.monvhua.magic.vision.client.ClientVisionState
import com.kuilunfuzhe.monvhua.magic.vision.client.notice
import com.kuilunfuzhe.monvhua.magic.vision.config.VisionSettings
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.components.Tooltip
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component

/** Access tags and character labels share controls, but their assignment policies differ. */
internal abstract class VisionTagScreen(title: String) : Screen(Component.literal(title)) {
    protected val center get() = width / 2
    protected var selectedTag: String? = null
        private set
    private var tagPage = 0

    protected abstract fun onTagSelected()

    protected fun selectTag(value: String?, resetPage: Boolean = true) {
        if (resetPage) tagPage = 0
        selectedTag = value
        onTagSelected()
        rebuildWidgets()
    }

    protected fun players(): List<String> {
        val server = minecraft?.singleplayerServer
        val names = if (server != null) {
            server.playerList.players.map { it.displayName?.string ?: it.gameProfile.name }
        } else {
            minecraft?.connection?.onlinePlayers.orEmpty().map { it.profile.name }
        }
        val local = minecraft?.player?.name?.string
        return if (local != null && local !in names) names + local else names
    }

    protected fun button(
        label: String, color: Int, x: Int, y: Int, w: Int, h: Int = 18, tip: String? = null,
        click: () -> Unit
    ): Button {
        val text = Component.literal(label).withStyle { it.withColor(color) }
        val builder = Button.builder(text) { click() }.pos(x, y).size(w, h)
        if (tip != null) builder.tooltip(Tooltip.create(Component.literal(tip)))
        return builder.build().also { addRenderableWidget(it) }
    }

    protected fun tags(
        names: Set<String>, y: Int, buttonWidth: Int, minX: Int,
        color: (String) -> Int
    ) {
        if (names.isEmpty()) {
            button("(无标签)", 0x555555, center - 40, y, 80) {}
            return
        }
        val last = (names.size - 1) / 5
        tagPage = tagPage.coerceIn(0, last)
        val page = names.sorted().drop(tagPage * 5).take(5)
        val arrows = (if (tagPage > 0) 20 else 0) + (if (tagPage < last) 20 else 0)
        val span = page.size * (buttonWidth + 4) - 4 + arrows
        var x = (center - span / 2).coerceAtLeast(minX)
        if (tagPage > 0) {
            button("←", 0, x, y, 16, tip = "上一页") {
                tagPage--
                rebuildWidgets()
            }
            x += 20
        }
        for (tag in page) {
            val active = selectedTag == tag
            button(tag, if (active) 0x55FF55 else color(tag), x, y, buttonWidth) {
                selectTag(if (active) null else tag, resetPage = false)
            }
            x += buttonWidth + 4
        }
        if (tagPage < last) {
            button("→", 0, x, y, 16, tip = "下一页") {
                tagPage++
                rebuildWidgets()
            }
        }
    }

    protected fun deleteButton(tag: String, key: String, count: Int, y: Int) {
        val suffix = if (count > 0) " (" + count + " 名玩家)" else ""
        button("删除标签 [" + tag + "]" + suffix, 0xFF5555, center - 110, y, 220) {
            if (change(key, tag)) selectTag(null)
        }
    }

    /** Preserve instant feedback without mutating the live cache for rejected input. */
    protected fun change(key: String, value: String): Boolean {
        val current = ClientVisionState.cachedConfig ?: return false
        if (!ClientVisionState.isOp) return false
        val next = current.copy(
            accessTags = current.accessTags.toMutableSet(),
            tagVisionEnabled = current.tagVisionEnabled.toMutableSet(),
            playerTags = current.playerTags.mapValuesTo(mutableMapOf()) { it.value.toMutableSet() },
            playerVisionTags = current.playerVisionTags.toMutableMap(),
            playerVisionPlayerTags = current.playerVisionPlayerTags.toMutableMap()
        )
        try {
            VisionSettings.change(next, key, value)
        } catch (error: IllegalArgumentException) {
            minecraft?.player?.notice(error.message ?: "标签无效")
            return false
        }
        if (!VisionSettingsScreen.sendConfigUpdate(key, value)) return false
        ClientVisionState.cachedConfig = next
        return true
    }
}
