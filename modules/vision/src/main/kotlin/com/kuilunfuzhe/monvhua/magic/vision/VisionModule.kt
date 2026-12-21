package com.kuilunfuzhe.monvhua.magic.vision

import com.kuilunfuzhe.monvhua.magic.vision.attachment.ModAttachments
import com.kuilunfuzhe.monvhua.magic.vision.command.VisionCommand
import com.kuilunfuzhe.monvhua.magic.vision.config.ModConfigManager
import com.kuilunfuzhe.monvhua.magic.vision.event.ServerEventHandlers
import com.kuilunfuzhe.monvhua.magic.vision.network.ModPackets
import com.kuilunfuzhe.monvhua.compat.LegacyVisionTracking
import net.fabricmc.api.ModInitializer


object VisionModule : ModInitializer {
    override fun onInitialize() {
        ModConfigManager.load()
        ModAttachments.register()
        LegacyVisionTracking.register()
        ModPackets.registerServer()
        ServerEventHandlers.register()
        VisionCommand.register()
    }
}
