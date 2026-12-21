package com.kuilunfuzhe.monvhua.magic.vision.tracking

import java.util.UUID

/** Keep distinct observations when only part of a stack is transferred. */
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

}

/** This store belongs to the current scene and is never serialized. */
object ItemTracker {
    private var history = ItemHistory()

    fun hasHistory(id: UUID) = history.hasRecords(id)
    fun getHistory(id: UUID) = history.records(id)
    fun merge(source: UUID, target: UUID) = history.merge(source, target)
    fun recordHold(id: UUID, name: String, time: Long) = history.record(id, name, time)
    fun recordPlayerDeath(name: String, time: Long) { history.deathTimes[name] = time }
    fun getPlayerDeathTime(name: String) = history.deathTimes[name]
    fun pruneOldRecords(seconds: Int) = history.prune(System.currentTimeMillis() - seconds * 1000L)

    fun clearAll() {
        history = ItemHistory()
        ItemTrackingComponent.clear()
    }
}
