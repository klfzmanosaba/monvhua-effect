package com.kuilunfuzhe.monvhua.magic.vision.gui

import com.kuilunfuzhe.monvhua.magic.vision.config.ModConfig
import com.kuilunfuzhe.monvhua.magic.vision.config.VisionSchool
import com.kuilunfuzhe.monvhua.magic.vision.config.VisionSettings

/** Shared legacy field names, display order and validation for the three configuration panels. */
class VisionForm(private val school: VisionSchool, config: ModConfig) {
    data class Row(val label: String, val keys: List<String>, val resetKey: String? = null)

    private val base = config.copy()
    private val original = linkedMapOf<String, String>()
    private val edits = mutableMapOf<String, String>()
    private val layout = mutableListOf<Row>()
    val rows: List<Row> get() = layout
    var invalidRow: Row? = null
        private set

    init {
        val prefix = when (school) {
            VisionSchool.BLOCK -> "block"
            VisionSchool.ITEM -> "nbt"
            VisionSchool.PLAYER -> "pv"
        }
        val objective = if (school == VisionSchool.ITEM) "item_scoreboard" else prefix + "_scoreboard"
        addRow("计分板", mapOf(objective to school.bands.first().objective(base)))
        school.bands.forEachIndexed { index, band ->
            val level = index + 1
            val key = prefix + "_l" + level
            val reset = when (key) {
                "nbt_l1" -> "nbt_level_one_reset"
                "nbt_l2" -> "nbt_level_two_reset"
                else -> key + "_reset"
            }
            addRow("Level" + level, mapOf(
                key + "_min" to decimal(band.minimum(base)),
                key + "_max" to decimal(band.maximum(base))
            ), reset)
        }
        when (school) {
            VisionSchool.ITEM -> itemRows()
            VisionSchool.PLAYER -> playerRows()
            VisionSchool.BLOCK -> blockRows()
        }
    }

    private fun itemRows() {
        numbers("Level1可显示玩家数量", "item_l1_display")
        numbers("Level2判定时间{秒}", "item_l2_time")
        numbers("Level2干扰时间{分}", "item_death_false")
        numbers("物品冷却时间[单位秒]", "item_cooldown")
        numbers("物品幻视初始成功率[0~100%]", "nbt_vision_percent")
        numbers("物品幻视失败后提升概率[0~100%]", "nbt_vision_fail_add")
    }

    private fun playerRows() {
        numbers("人物幻视范围 X / Y / Z (单位格)", "pv_range_x", "pv_range_y", "pv_range_z")
        numbers("人物可幻视距离(单位格)", "pv_distance")
        numbers("被发现反应时间(单位秒)", "pv_reaction_time")
        numbers("人物幻视失败冷却(时间单位分)", "pv_fail_cooldown")
        numbers("人物幻视成功冷却(时间单位分)", "pv_success_cooldown")
        numbers("视野内人物幻视时间(单位刻 1秒=20刻)", "pv_raid_time")
        numbers("视野外人物幻视时间(单位刻 1秒=20刻)", "pv_sneak_time")
        numbers("第三者发现所需时间(单位刻 1秒=20刻)", "pv_discover_time")
        numbers("第三者视野内最远距离(单位格)", "pv_third_perspective")
    }

    private fun blockRows() {
        numbers("搜索时间(秒)", "search_time")
        numbers("方块冷却时间[单位秒]", "block_cooldown")
        numbers("方块幻视初始成功率[0~100%]", "block_vision_percent")
        numbers("方块幻视失败后提升概率[0~100%]", "block_vision_fail_add")
        for (level in 1..3) {
            val prefix = "l" + level + "_scope_"
            numbers("Level" + level + "方块幻视范围 X / Y / Z", prefix + "x", prefix + "y", prefix + "z")
        }
        numbers("Level1玩家经过判定时间(秒)", "l1_after_time")
        numbers("Level1玩家在一起判定时间(秒)", "l1_player_interval")
        numbers("Level2附近判定时间(秒) [0 ~ SE1]", "l2_se1")
        sideEffect("不久前", "l2_se2", base.blockL2SideEffect2Min, base.blockL2SideEffect2Max)
        sideEffect("最近", "l2_se3", base.blockL2SideEffect3Min, base.blockL2SideEffect3Max)
        sideEffect("曾经", "l2_se4", base.blockL2SideEffect4Min, base.blockL2SideEffect4Max)
        numbers("Level3玩家判定时间范围(秒)", "l3_after_time")
    }

    private fun numbers(label: String, vararg keys: String) {
        val values = keys.associateWith { key ->
            val setting = VisionSettings.numbers.getValue(key)
            (setting.field(base) / setting.factor).toString()
        }
        addRow(label, values)
    }

    private fun sideEffect(label: String, key: String, min: Double?, max: Double?) {
        val id = key.substringAfter("_").uppercase()
        addRow("Level2" + label + "判定时间(秒) [" + id + "_min ~ " + id + "_max]", mapOf(
            key + "_min" to decimal(min), key + "_max" to decimal(max)
        ))
    }

    private fun decimal(value: Double?) = value?.toString()?.removeSuffix(".0").orEmpty()

    private fun addRow(label: String, fields: Map<String, String>, reset: String? = null) {
        original.putAll(fields)
        layout.add(Row(label, fields.keys.toList(), reset))
    }

    operator fun get(key: String) = edits[key] ?: original.getValue(key)

    operator fun set(key: String, value: String) {
        require(key in original)
        edits[key] = value
    }

    fun reset(row: Row) {
        VisionSettings.change(base, requireNotNull(row.resetKey), "")
        row.keys.forEach {
            original[it] = ""
            edits.remove(it)
        }
    }

    /** Empty inputs were skipped by the original GUI. Only a reset button clears persisted limits. */
    fun updates(): List<Pair<String, String>> {
        var preview = base
        val updates = mutableListOf<Pair<String, String>>()
        for (row in layout) {
            invalidRow = row
            // The protocol applies one bound at a time. Raise the upper bound first if necessary.
            val keys = if (row.resetKey != null && increasesPastUpper(row)) row.keys.reversed() else row.keys
            for (key in keys) {
                val value = this[key].trim()
                if (value.isEmpty()) continue
                // One packet triggers a server save and a broadcast. Avoid both for a no-op.
                val candidate = preview.copy()
                VisionSettings.change(candidate, key, value)
                if (candidate != preview) {
                    updates.add(key to value)
                    preview = candidate
                }
            }
        }
        invalidRow = null
        val error = if (school == VisionSchool.BLOCK) preview.validateSideEffects() else null
        val failure = error ?: school.invalidRange(preview) ?: school.overlap(preview)
        require(failure == null) { failure.orEmpty() }
        return updates
    }

    private fun increasesPastUpper(row: Row): Boolean {
        val lower = this[row.keys.first()].trim().toDoubleOrNull() ?: return false
        val upper = original.getValue(row.keys.last()).toDoubleOrNull() ?: return false
        return lower >= upper
    }
}
