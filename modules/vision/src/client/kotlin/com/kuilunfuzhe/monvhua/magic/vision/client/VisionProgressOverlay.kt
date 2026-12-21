package com.kuilunfuzhe.monvhua.magic.vision.client

import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics

internal object VisionProgressOverlay {
    private const val WIDTH = 120
    private const val HEIGHT = 14

    fun register() {
        HudRenderCallback.EVENT.register { graphics, _ ->
            val player = ClientVisionState.playerCharge
            val block = ClientVisionState.blockCharge
            val target = player.target
            if (block.target != null) draw(graphics, block.progress, "")
            if (target != null) draw(graphics, player.progress, "人物幻视 " + target.label + " ")
        }
    }

    private fun draw(graphics: GuiGraphics, progress: Float, label: String) {
        val client = Minecraft.getInstance()
        val x = (client.window.guiScaledWidth - WIDTH) / 2
        val y = client.window.guiScaledHeight / 2 + 24
        val fill = (WIDTH * (1f - progress)).toInt()
        val color = when {
            progress < 0.33f -> 0xFF00CC00.toInt()
            progress < 0.66f -> 0xFFCCCC00.toInt()
            else -> 0xFFCC4400.toInt()
        }
        graphics.fill(x, y, x + WIDTH, y + HEIGHT, 0xCC333333.toInt())
        graphics.fill(x, y, x + fill, y + HEIGHT, color)
        graphics.renderOutline(x, y, WIDTH, HEIGHT, -1)
        graphics.drawCenteredString(client.font, label + (progress * 100).toInt() + "%", x + WIDTH / 2, y + HEIGHT + 3, -1)
    }
}
