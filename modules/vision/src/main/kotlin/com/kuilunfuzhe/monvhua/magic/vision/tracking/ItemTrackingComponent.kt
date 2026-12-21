package com.kuilunfuzhe.monvhua.magic.vision.tracking

import com.kuilunfuzhe.monvhua.magic.vision.event.VisionScene
import net.minecraft.world.item.ItemStack
import java.util.UUID
import java.util.WeakHashMap

/** ItemStack uses identity equality. Copies and splits inherit the same in-memory handle.
 * Nothing is attached to an item, sent to clients, or exported by give commands.
 */
object ItemTrackingComponent {
    private val ids = WeakHashMap<ItemStack, UUID>()

    fun record(stack: ItemStack, holder: String, time: Long = System.currentTimeMillis()): UUID? {
        if (!VisionScene.recording() || stack.isEmpty) return null
        val id = ids.getOrPut(stack) { UUID.randomUUID() }
        ItemTracker.recordHold(id, holder, time)
        return id
    }

    fun copy(source: ItemStack, result: ItemStack) {
        if (!VisionScene.recording() || result.isEmpty) return
        ids[source]?.let { ids[result] = it }
    }

    fun merge(source: ItemStack, destination: ItemStack) {
        if (!VisionScene.recording() || destination.isEmpty) return
        val sourceId = ids[source] ?: return
        if (sourceId == ids[destination] || !ItemTracker.hasHistory(sourceId)) return
        ItemTracker.merge(sourceId, ids.getOrPut(destination) { UUID.randomUUID() })
    }

    internal fun clear() = ids.clear()
}
