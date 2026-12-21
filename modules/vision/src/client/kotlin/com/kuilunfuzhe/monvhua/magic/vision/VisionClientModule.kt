package com.kuilunfuzhe.monvhua.magic.vision

import com.kuilunfuzhe.monvhua.magic.vision.client.ClientVisionState
import com.kuilunfuzhe.monvhua.magic.vision.client.ItemTooltipHandler
import com.kuilunfuzhe.monvhua.magic.vision.client.VisionInput
import com.kuilunfuzhe.monvhua.magic.vision.client.VisionKeyBindings
import com.kuilunfuzhe.monvhua.magic.vision.client.VisionProgressOverlay
import com.kuilunfuzhe.monvhua.magic.vision.event.ClientEventHandlers
import net.fabricmc.api.ClientModInitializer
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents

object VisionClientModule : ClientModInitializer {
    override fun onInitializeClient() {
        VisionKeyBindings.register()
        ClientEventHandlers.register()
        ItemTooltipHandler.register()
        VisionProgressOverlay.register()

        ClientTickEvents.END_CLIENT_TICK.register { VisionInput.tick(it) }
        ClientPlayConnectionEvents.DISCONNECT.register { _, _ ->
            ClientVisionState.disconnect()
        }
    }
}
