package com.kuilunfuzhe.monvhua.magic.vision

import com.kuilunfuzhe.monvhua.magic.vision.config.ModConfig
import com.kuilunfuzhe.monvhua.magic.vision.config.VisionConfigStore
import com.kuilunfuzhe.monvhua.magic.vision.tracking.HolderRecord
import com.kuilunfuzhe.monvhua.magic.vision.tracking.ItemHistory
import com.kuilunfuzhe.monvhua.magic.vision.tracking.ItemTracker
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
    fun legacyHistorySurvivesRepeatedPartialMerges() {
        val source = UUID.randomUUID()
        val target = UUID.randomUUID()
        val history = ItemHistory.decode(
            """{"items":{"$source":[{"playerName":"a","timestamp":17}]},"deathTimestamps":{"a":33}}"""
        )
        history.record(target, "b", 30)
        repeat(2) { history.merge(source, target) }
        val saved = ItemHistory.decode(history.encode())
        assertEquals(listOf(HolderRecord("a", 17)), saved.records(source))
        assertEquals(listOf(HolderRecord("b", 30), HolderRecord("a", 17)), saved.records(target))
        assertEquals(33L, saved.deathTimes.getValue("a"))
        saved.prune(18)
        assertTrue(saved.records(source).isEmpty())
        assertEquals(listOf(HolderRecord("b", 30)), saved.records(target))
    }

    @Test
    fun oldWorldCannotLeakIntoNewWorld(@TempDir root: Path) {
        val first = root.resolve("first").toFile()
        val next = root.resolve("next").toFile()
        val id = UUID.randomUUID()
        ItemTracker.load(first)
        ItemTracker.recordHold(id, "holder", 10L)
        ItemTracker.save(first)
        ItemTracker.load(next)
        assertTrue(ItemTracker.getHistory(id).isEmpty())
        ItemTracker.save(next)
        ItemTracker.load(first)
        assertEquals(listOf(HolderRecord("holder", 10L)), ItemTracker.getHistory(id))
        ItemTracker.save(first)
    }
}
