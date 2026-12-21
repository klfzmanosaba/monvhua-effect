package com.kuilunfuzhe.monvhua.magic.vision.client

import com.kuilunfuzhe.monvhua.magic.vision.util.TextBuilder
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback
import net.minecraft.client.Minecraft

object ItemTooltipHandler {
    fun register() {
        ItemTooltipCallback.EVENT.register { stack, _, _, lines ->
            val player = Minecraft.getInstance().player
            if (player != null && !stack.isEmpty && ClientVisionState.canInspectBlock(player)) {
                lines.add(TextBuilder.itemTooltipHint())
            }
        }
    }
}
