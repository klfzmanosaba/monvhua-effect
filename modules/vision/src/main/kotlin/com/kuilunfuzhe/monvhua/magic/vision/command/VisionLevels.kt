package com.kuilunfuzhe.monvhua.magic.vision.command

import com.kuilunfuzhe.monvhua.magic.vision.config.AccessMode
import com.kuilunfuzhe.monvhua.magic.vision.config.ModConfigManager
import com.kuilunfuzhe.monvhua.magic.vision.config.VisionSchool
import com.kuilunfuzhe.monvhua.magic.vision.config.VisionSchool.BLOCK
import com.kuilunfuzhe.monvhua.magic.vision.config.VisionSchool.ITEM
import com.kuilunfuzhe.monvhua.magic.vision.config.VisionSchool.PLAYER
import com.kuilunfuzhe.monvhua.magic.vision.config.VisionSettings
import net.minecraft.commands.Commands

/** Build each shared root once. Brigadier merges duplicate roots without merging permission predicates. */
internal object VisionLevels {
    private val ordinals = listOf("one", "two", "three")
    private val stages = listOf("一", "二", "三")

    fun attach(root: VisionNode) {
        val groups = mapOf(BLOCK to "block", ITEM to "nbt", PLAYER to "player_vision")
        for ((school, prefix) in groups) {
            school.bands.forEachIndexed { index, band ->
                val name = "${prefix}_level_${ordinals[index]}"
                val node = Commands.literal(name)
                // The legacy item-one and player roots required operator permission.
                if (school == PLAYER || school == ITEM && index == 0) node.requires { it.hasPermission(2) }
                node.executes { changeLevel(it, school, index) }
                    .then(admin("reset").executes { ctx ->
                        ctx.edit("$name 计分板已重置") { band.set(this, "", null, null) }
                    })
                if (school == BLOCK) attachBlock(node, index)
                if (school == ITEM && index == 0) {
                    node.then(numericArgument("item_l1_display", "count") { "一阶段可显示玩家数量已设置为 $it" })
                }
                if (school == ITEM && index == 1) {
                    node.then(numeric("VisionTime", "item_l2_time") { "二阶段物品幻视判定时间已设置为 $it 秒" })
                }
                root.then(node.then(scoreboard(name, school, index)))
            }
        }
    }

    private fun changeLevel(ctx: VisionContext, school: VisionSchool, index: Int): Int {
        val player = ctx.source.playerOrException
        val config = ModConfigManager.get()
        val name = player.displayName?.string ?: player.gameProfile.name
        if (!config.enabled || name in config.excludedPlayers ||
            config.mode != AccessMode.ALL_MEMBERS && !config.hasVisionAccess(name)
        ) return ctx.failure("你没有幻视权限")
        val band = school.bands[index]
        if (band.objective(config).isNotEmpty()) return ctx.failure("已设定计分板区间，无法手动设置等级")
        val title = when (school) {
            BLOCK -> "方块"
            ITEM -> "物品"
            PLAYER -> "人物"
        }
        return ctx.edit("你的${title}幻视等级已调为${stages[index]}阶段") {
            school.overrides(this)[name] = band.level
        }
    }

    fun scoreboard(name: String, school: VisionSchool, index: Int) =
        word("objective").requires { it.hasPermission(2) }.then(word("min").then(word("max").executes { ctx ->
            val objective = ctx.text("objective")
            val min = ctx.text("min")
            val max = ctx.text("max")
            ctx.edit("$name 计分板已设置为 $objective ($min ~ $max)") {
                val lower = VisionSettings.decimal(min)
                val upper = VisionSettings.decimal(max)
                require(lower == null || upper == null || lower < upper) { "最小值必须小于最大值" }
                school.bands[index].set(this, objective, lower, upper)
                school.overlap(this)?.let { throw IllegalArgumentException("计分板范围重叠: $it") }
            }
        }))

    private fun attachBlock(node: VisionNode, index: Int) {
        node.then(volume("scope", "l${index + 1}_scope", "方块幻视${stages[index]}阶段"))
        when (index) {
            0 -> node
                .then(numeric("after_time", "l1_after_time") { "方块幻视一阶段判定时间已设置为 $it 秒" })
                .then(numeric("player_interval", "l1_player_interval") { "方块幻视一阶段在一起判定时间已设置为 $it 秒" })
            1 -> node
                .then(numeric("SideEffect_one", "l2_se1") { "方块幻视二阶段「在我附近」判定时间已设置为 $it 秒" })
                .then(sideEffect("two", 2, "不久前"))
                .then(sideEffect("three", 3, "最近"))
                .then(sideEffect("four", 4, "曾近"))
            2 -> node.then(numeric("after_time", "l3_after_time") { "方块幻视三阶段判定时间范围已设置为 $it 秒" })
        }
    }

    private fun sideEffect(name: String, index: Int, label: String) =
        admin("SideEffect_$name").then(word("min").then(word("max").executes { ctx ->
            val min = ctx.text("min")
            val max = ctx.text("max")
            ctx.edit("方块幻视二阶段「${label}经过这里」判定区间已设置为 $min ~ $max") {
                VisionSettings.change(this, "l2_se${index}_min", min)
                VisionSettings.change(this, "l2_se${index}_max", max)
                validateSideEffects()?.let { throw IllegalArgumentException("配置验证失败: $it") }
            }
        }))
}
