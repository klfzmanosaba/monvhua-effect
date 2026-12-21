package com.kuilunfuzhe.monvhua.magic.vision.client

import com.kuilunfuzhe.monvhua.magic.vision.VisionOptimizeIds
import com.mojang.blaze3d.platform.InputConstants
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper
import net.minecraft.client.KeyMapping
import org.lwjgl.glfw.GLFW

object VisionKeyBindings {
    lateinit var itemVisionKey: KeyMapping
        private set
    lateinit var settingsKey: KeyMapping
        private set
    lateinit var selectKey: KeyMapping
        private set
    lateinit var playerSelectKey: KeyMapping
        private set

    fun register() {
        itemVisionKey = bind(VisionOptimizeIds.KEY_ITEM_VISION_NAME, GLFW.GLFW_KEY_V)
        settingsKey = bind(VisionOptimizeIds.KEY_SETTINGS_NAME, GLFW.GLFW_KEY_KP_3)
        selectKey = bind(VisionOptimizeIds.KEY_SELECT_NAME, GLFW.GLFW_KEY_R)
        playerSelectKey = bind(VisionOptimizeIds.KEY_PLAYER_SELECT_NAME, GLFW.GLFW_KEY_P)
    }

    private fun bind(name: String, code: Int) = KeyBindingHelper.registerKeyBinding(
        KeyMapping(name, InputConstants.Type.KEYSYM, code, VisionOptimizeIds.KEY_CATEGORY)
    )
}
