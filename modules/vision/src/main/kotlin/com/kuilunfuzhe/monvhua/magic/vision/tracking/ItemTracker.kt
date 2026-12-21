package com.kuilunfuzhe.monvhua.magic.vision.tracking

import com.kuilunfuzhe.monvhua.magic.vision.config.replaceUtf8
import com.google.gson.GsonBuilder
import org.slf4j.LoggerFactory
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID

data class ItemHistoryData(
    val items: MutableMap<String, MutableList<HolderRecord>> = mutableMapOf(),
    val deathTimestamps: MutableMap<String, Long> = mutableMapOf()
)

/** World-scoped data. Keep original records on partial merges and preserve distinct observations. */
internal class ItemHistory {
    private val history = mutableMapOf<UUID, MutableList<HolderRecord>>()
    val deathTimes = mutableMapOf<String, Long>()

    fun hasRecords(id: UUID) = !history[id].isNullOrEmpty()
    fun records(id: UUID): List<HolderRecord> = history[id]?.toList().orEmpty()

    fun record(id: UUID, name: String, time: Long) {
        val records = history.getOrPut(id) { mutableListOf() }
        records.removeIf { it.playerName == name }
        records.add(HolderRecord(name, time))
    }

    fun merge(source: UUID, target: UUID) {
        if (source == target) return
        val observations = history[source] ?: return
        val records = history.getOrPut(target) { mutableListOf() }
        val existing = records.toHashSet()
        observations.filterTo(records) { existing.add(it) }
    }

    fun prune(cutoff: Long) {
        history.values.removeIf { records ->
            records.removeIf { it.timestamp < cutoff }
            records.isEmpty()
        }
    }

    fun clear() = history.clear()

    fun encode(): String = gson.toJson(ItemHistoryData(
        history.mapKeysTo(mutableMapOf()) { it.key.toString() },
        deathTimes
    ))

    companion object {
        private val gson = GsonBuilder().setPrettyPrinting().create()

        fun decode(json: String): ItemHistory {
            val data = requireNotNull(gson.fromJson(json, ItemHistoryData::class.java))
            val result = ItemHistory()
            for ((key, entries) in data.items) {
                val id = UUID.fromString(key)
                require(id.toString().equals(key, ignoreCase = true))
                require(entries.all { it.playerName.isNotBlank() })
                result.history.getOrPut(id) { mutableListOf() }.addAll(entries)
            }
            result.deathTimes.putAll(data.deathTimestamps)
            return result
        }
    }
}

object ItemTracker {
    private val logger = LoggerFactory.getLogger("vision_optimize:items")
    private var history = ItemHistory()
    private var currentPath: Path? = null
    @Volatile private var serverThread: Thread? = null

    fun onServerThread() = Thread.currentThread() === serverThread
    fun hasHistory(id: UUID) = history.hasRecords(id)
    fun getHistory(id: UUID) = history.records(id)
    fun merge(source: UUID, target: UUID) = history.merge(source, target)
    fun recordHold(id: UUID, name: String, time: Long) = history.record(id, name, time)
    fun recordPlayerDeath(name: String, time: Long) { history.deathTimes[name] = time }
    fun getPlayerDeathTime(name: String) = history.deathTimes[name]
    fun clearAll() = history.clear()
    fun clearDeathTimestamps() = history.deathTimes.clear()
    fun pruneOldRecords(seconds: Int) = history.prune(System.currentTimeMillis() - seconds * 1000L)

    private fun path(world: File): Path = world.toPath().resolve("data/vision_optimize_items.json")

    fun load(world: File) {
        val file = path(world)
        currentPath = null
        history = ItemHistory()
        serverThread = Thread.currentThread()
        try {
            if (!Files.notExists(file)) history = ItemHistory.decode(Files.readString(file))
            currentPath = file
        } catch (failure: Exception) {
            logger.error("Cannot load item history. Original file protected from overwrite: {}", file, failure)
        }
    }

    fun save(world: File) {
        val file = path(world)
        try {
            if (file == currentPath) replaceUtf8(file, history.encode())
        } catch (failure: Exception) {
            logger.error("Cannot save item history to {}", file, failure)
        } finally {
            serverThread = null
            currentPath = null
            history = ItemHistory()
        }
    }
}
