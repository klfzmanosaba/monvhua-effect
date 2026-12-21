package com.kuilunfuzhe.monvhua.magic.vision.tracking

import com.kuilunfuzhe.monvhua.magic.vision.VisionOptimizeIds
import net.minecraft.core.Registry
import net.minecraft.core.UUIDUtil
import net.minecraft.core.component.DataComponentType
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.world.item.ItemStack
import java.util.*

/** Read legacy IDs everywhere, but create one only to store a server-side holder record. */
object ItemTrackingComponent {
    private var type: DataComponentType<UUID>? = null

    fun register() {
        type = Registry.register(
            BuiltInRegistries.DATA_COMPONENT_TYPE,
            VisionOptimizeIds.TRACKING_ID,
            DataComponentType.builder<UUID>().persistent(UUIDUtil.CODEC).build()
        )
    }

    private fun idForRecording(stack: ItemStack): UUID {
        require(!stack.isEmpty)
        val component = checkNotNull(type)
        return stack.get(component) ?: UUID.randomUUID().also { stack.set(component, it) }
    }

    fun record(stack: ItemStack, holder: String, time: Long = System.currentTimeMillis()): UUID {
        val id = idForRecording(stack)
        ItemTracker.recordHold(id, holder, time)
        return id
    }

    fun merge(source: ItemStack, destination: ItemStack) {
        if (!ItemTracker.onServerThread() || destination.isEmpty) return
        val component = type ?: return
        val sourceId = source.get(component) ?: return
        if (sourceId == destination.get(component) || !ItemTracker.hasHistory(sourceId)) return
        ItemTracker.merge(sourceId, idForRecording(destination))
    }

    fun matchesIgnoringId(first: ItemStack, second: ItemStack): Boolean {
        val component = type ?: return false
        if (first.isEmpty || second.isEmpty || first.item !== second.item ||
            first.get(component) == second.get(component)
        ) return false
        val left = first.copy()
        val right = second.copy()
        left.remove(component)
        right.remove(component)
        return left.components == right.components
    }

    fun clearTrackingIdsFromPlayerInventories(server: net.minecraft.server.MinecraftServer) {
        val component = type ?: return
        for (player in server.playerList.players) {
            val inventory = player.inventory
            for (index in 0 until inventory.containerSize) {
                val stack = inventory.getItem(index)
                if (!stack.isEmpty) stack.remove(component)
            }
        }
    }
}
