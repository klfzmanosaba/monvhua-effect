package com.kuilunfuzhe.monvhua.magic.vision

import com.kuilunfuzhe.monvhua.magic.vision.config.ModConfig
import com.kuilunfuzhe.monvhua.magic.vision.config.VisionConfigStore
import com.kuilunfuzhe.monvhua.magic.vision.tracking.HolderRecord
import com.kuilunfuzhe.monvhua.magic.vision.tracking.ItemHistory
import com.kuilunfuzhe.monvhua.magic.vision.event.VisionScene
import com.kuilunfuzhe.monvhua.magic.vision.tracking.ItemTracker
import com.kuilunfuzhe.monvhua.magic.vision.tracking.ItemTrackingComponent
import com.kuilunfuzhe.monvhua.magic.vision.config.ModConfigManager
import com.kuilunfuzhe.monvhua.magic.vision.command.VisionCommand
import net.minecraft.SharedConstants
import net.minecraft.server.Bootstrap
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.commands.CommandSource
import net.minecraft.commands.CommandSourceStack
import net.minecraft.network.chat.Component
import net.minecraft.world.phys.Vec2
import net.minecraft.world.phys.Vec3
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID

class VisionStorageTest {
    @Test
    fun damagedConfigurationIsPreserved(@TempDir root: Path) {
        val file = root.resolve("config.json")
        Files.writeString(file, "{bad")
        val store = VisionConfigStore(file)
        assertThrows(Exception::class.java) { store.load() }
        assertFalse(store.snapshot.enabled)
        assertThrows(IllegalStateException::class.java) { store.edit { enabled = true } }
        assertEquals("{bad", Files.readString(file))
    }

    @Test
    fun legacyTagsMigrateAndInvalidChangesRollBack(@TempDir root: Path) {
        val file = root.resolve("config.json")
        Files.writeString(file, """{"accessTags":["pass"]}""")
        val store = VisionConfigStore(file)
        store.load()
        assertEquals(setOf("pass"), store.snapshot.tagVisionEnabled)
        store.edit { playerVisionDistance = 50 }
        val old = Files.readString(file)
        assertEquals(50, ModConfig.fromJson(old).playerVisionDistance)
        assertThrows(IllegalArgumentException::class.java) { store.edit { playerVisionDistance = 0 } }
        assertEquals(old, Files.readString(file))
        assertEquals(50, store.snapshot.playerVisionDistance)
    }

    @Test
    fun partialMergesPreserveDistinctObservations() {
        val source = UUID.randomUUID()
        val target = UUID.randomUUID()
        val history = ItemHistory()
        history.record(source, "a", 17)
        history.record(target, "b", 30)
        repeat(2) { history.merge(source, target) }
        assertEquals(listOf(HolderRecord("a", 17)), history.records(source))
        assertEquals(listOf(HolderRecord("b", 30), HolderRecord("a", 17)), history.records(target))
        history.prune(18)
        assertTrue(history.records(source).isEmpty())
        assertEquals(listOf(HolderRecord("b", 30)), history.records(target))
    }

    @Test
    fun cleanupOnlyRemovesTheExactLegacyFile(@TempDir world: Path) {
        assertFalse(VisionScene.removeLegacyHistory(world))
        val data = Files.createDirectory(world.resolve("data"))
        val old = Files.writeString(data.resolve("vision_optimize_items.json"), "{bad")
        val other = Files.writeString(data.resolve("vision_optimize_items.json.bak"), "keep")
        val config = Files.writeString(world.resolve("config.json"), "keep")
        assertTrue(VisionScene.removeLegacyHistory(world))
        assertFalse(Files.exists(old))
        assertFalse(VisionScene.removeLegacyHistory(world))
        assertEquals("keep", Files.readString(config))
        assertEquals("keep", Files.readString(other))
        Files.createDirectory(old)
        assertThrows(IllegalStateException::class.java) { VisionScene.removeLegacyHistory(world) }
        assertTrue(Files.isDirectory(old))
    }

    @Test
    fun onlyOperatorsCanControlScenes() {
        SharedConstants.tryDetectVersion()
        Bootstrap.bootStrap()
        val node = VisionCommand.tree().build().getChild("scene")
        assertEquals(setOf("start", "end", "status"), node.children.map { it.name }.toSet())
        for (level in 0..2) {
            val source = CommandSourceStack(CommandSource.NULL, Vec3.ZERO, Vec2.ZERO, null, level,
                "test", Component.literal("test"), null, null)
            assertEquals(level == 2, node.canUse(source))
        }
    }

    @Test
    fun trackingIsServerOnlyAndScopedToOneScene() {
        SharedConstants.tryDetectVersion()
        Bootstrap.bootStrap()
        ModConfigManager.load()
        val stack = ItemStack(Items.STONE, 7)
        val tracking = ItemTrackingComponent
        var pathClears = 0
        fun change(enabled: Boolean) = VisionScene.transition(enabled) { pathClears++ }
        // Resolve the GeckoLib platform for stack comparison through the same Fabric loader.
        val thread = Thread.currentThread()
        val original = thread.contextClassLoader
        thread.contextClassLoader = javaClass.classLoader
        try {
            assertFalse(VisionScene.recording())
            assertTrue(tracking.record(stack, "idle", 10) == null)
            assertTrue(change(true))
            val first = requireNotNull(tracking.record(stack, "a", 20))
            assertFalse(change(true))
            assertEquals(1, pathClears)
            assertEquals(first, tracking.record(stack.copy(), "b", 30))
            val split = stack.split(2)
            assertEquals(first, tracking.record(split, "c", 40))
            assertTrue(stack.componentsPatch.isEmpty)
            val other = ItemStack(Items.STONE)
            val id = requireNotNull(tracking.record(other, "d", 50))
            tracking.merge(split, other)
            val merged = ItemTracker.getHistory(id)
            assertEquals(4, merged.size)
            assertEquals(mapOf("a" to 20L, "b" to 30L, "c" to 40L, "d" to 50L),
                merged.associate { it.playerName to it.timestamp })
            assertTrue(ItemStack.isSameItemSameComponents(stack, other))
            assertTrue(other.componentsPatch.isEmpty)
            val worker = java.util.concurrent.FutureTask { tracking.record(stack, "client", 60) }
            Thread(worker).start()
            assertTrue(worker.get() == null)
            ItemTracker.recordPlayerDeath("a", 70)
            assertTrue(change(false))
            assertFalse(change(false))
            assertEquals(2, pathClears)
            assertTrue(ItemTracker.getHistory(first).isEmpty())
            assertTrue(ItemTracker.getHistory(id).isEmpty())
            assertTrue(ItemTracker.getPlayerDeathTime("a") == null)
            assertTrue(tracking.record(stack, "idle", 80) == null)
            assertTrue(change(true))
            val next = requireNotNull(tracking.record(stack, "next", 90))
            assertFalse(first == next)
            assertEquals(listOf(HolderRecord("next", 90)), ItemTracker.getHistory(next))
        } finally {
            thread.contextClassLoader = original
            change(false)
        }
    }
}
