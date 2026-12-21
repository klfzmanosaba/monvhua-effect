package com.kuilunfuzhe.monvhua.magic.vision.command

import com.kuilunfuzhe.monvhua.magic.vision.ability.player.PlayerVisionHandler
import com.kuilunfuzhe.monvhua.magic.vision.config.ModConfigManager
import com.kuilunfuzhe.monvhua.magic.vision.config.VisionSchool
import com.kuilunfuzhe.monvhua.magic.vision.network.PlayerVisionCooldownResetS2CPacket
import com.kuilunfuzhe.monvhua.magic.vision.tracking.ItemTracker
import com.kuilunfuzhe.monvhua.magic.vision.event.VisionScene
import com.kuilunfuzhe.monvhua.magic.vision.tracking.PlayerPathTracker
import com.mojang.brigadier.arguments.BoolArgumentType
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking
import net.minecraft.ChatFormatting
import net.minecraft.commands.Commands

object VisionCommand {
    fun register() {
        CommandRegistrationCallback.EVENT.register { dispatcher, _, _ -> dispatcher.register(tree()) }
    }

    internal fun tree(): VisionNode {
        val root = Commands.literal("vision_optimize")
        VisionLevels.attach(root)
        return root
            .then(visionHelp())
            .then(admin("scene")
                .then(Commands.literal("start").executes { ctx ->
                    if (!ModConfigManager.isEnabled()) ctx.failure("幻视已禁用，请先启用幻视")
                    else if (VisionScene.change(ctx.source.server, true)) ctx.success("幻视已开幕，开始记录")
                    else ctx.success("幻视已在记录，保留当前幕数据")
                })
                .then(Commands.literal("end").executes { ctx ->
                    if (VisionScene.change(ctx.source.server, false)) ctx.success("幻视已收幕，本幕记录已清空")
                    else ctx.success("幻视已处于待机状态")
                })
                .then(Commands.literal("status").executes { ctx ->
                    ctx.success(if (VisionScene.recording()) "幻视正在记录本幕" else "幻视待机中")
                }))
            .then(Commands.literal("block").then(numeric("search", "search_time") { "方块幻视搜索时间已设置为 $it 秒" }))
            .then(Commands.literal("nbt_level").then(numeric("PlayerDeathFalse", "item_death_false", "minutes") {
                "玩家死亡后干扰幻视时间已设置为 $it 分钟"
            }))
            .then(numeric("nbt_cooldown", "item_cooldown", "time") { "物品幻视冷却时间已设置为 $it 秒" })
            .then(numeric("block_cooldown", "block_cooldown", "time") { "方块幻视冷却时间已设置为 $it 秒" })
            .then(admin("nbt_CoolDownReset").executes { it.setting("item_cooldown_reset", "", "物品幻视冷却时间已重置为 5 秒") })
            .then(admin("block_CoolDownReset").executes { it.setting("block_cooldown_reset", "", "方块幻视冷却时间已重置为 3 秒") })
            .then(chance("block_vision", "方块"))
            .then(chance("nbt_vision", "物品"))
            .then(playerVision())
            .then(VisionTags.permissions())
            .then(VisionTags.assignments())
            .then(Commands.literal("vision_optimize_gamerule").then(death(true)).then(death(false)))
            .then(admin("PathClear").executes {
                PlayerPathTracker.clearAllPaths(it.source.server)
                it.success("已清除所有玩家经过路径")
            })
            .then(admin("VisionClear").executes {
                ItemTracker.clearAll()
                it.success("已重置所有玩家拿过物品记录")
            })
            .then(exclusions())
            .then(admin("enable").executes { it.setting("enable", "", "vision_optimize 已启用") })
            .then(admin("disable").executes { it.setting("disable", "", "vision_optimize 已禁用", ChatFormatting.RED) })
            .then(admin("manosaba")
                .then(Commands.literal("on").executes { it.setting("manosaba_enable", "", "魔法少女的魔女审判 已开启") })
                .then(Commands.literal("off").executes { it.setting("manosaba_disable", "", "魔法少女的魔女审判 已关闭", ChatFormatting.RED) }))
            .then(admin("AllMember").executes { it.setting("AllMember", "", "已设置为全员可使用模式", ChatFormatting.YELLOW) })
            .then(admin("TagMember").executes { it.setting("TagMember", "", "已设置为特定标签使用模式", ChatFormatting.GRAY) })
    }

    private fun chance(prefix: String, title: String) = admin(prefix)
        .then(numeric("percent_set", "${prefix}_percent", "value") { "${title}幻视初始成功率已设置为 $it%" })
        .then(numeric("fail_add", "${prefix}_fail_add", "value") { "${title}幻视失败后提升概率已设置为 $it%" })

    private fun duration(name: String, key: String, title: String) = numeric(name, key, "ticks") {
        val seconds = "%.1f".format(it / 20f)
        "${title}已设置为 $it 刻(约${seconds}秒)"
    }

    private fun playerVision() = Commands.literal("player_vision")
        .then(volume("range", "pv_range", "人物幻视"))
        .then(numeric("reaction", "pv_reaction_time") { "人物幻视被发现反应时间已设置为 $it 秒" })
        .then(numeric("distance", "pv_distance", "value") { "人物幻视距离已设置为 $it 格" })
        .then(numeric("fail_cooldown", "pv_fail_cooldown", "minutes") { "人物幻视失败冷却已设置为 $it 分钟" })
        .then(numeric("success_cooldown", "pv_success_cooldown", "minutes") { "人物幻视成功冷却已设置为 $it 分钟" })
        .then(duration("raid", "pv_raid_time", "被幻视玩家视野内进行人物幻视时间"))
        .then(duration("sneak", "pv_sneak_time", "被幻视玩家视野外进行人物幻视时间"))
        .then(duration("discover", "pv_discover_time", "第三者发现所需时间"))
        .then(numeric("third_perspective", "pv_third_perspective", "value") { "第三者视野内距离已设置为 $it 格" })
        .then(admin("level2").then(VisionLevels.scoreboard("人物幻视 level2", VisionSchool.PLAYER, 1)))
        .then(admin("level3").then(VisionLevels.scoreboard("人物幻视 level3", VisionSchool.PLAYER, 2)))
        .then(admin("cooldown_reset").executes { ctx ->
            ctx.source.server.playerList.players.forEach { player ->
                PlayerVisionHandler.clearCooldown(player.gameProfile.name)
                ServerPlayNetworking.send(player, PlayerVisionCooldownResetS2CPacket())
            }
            ctx.success("已重置所有玩家的人物幻视冷却")
        })
        .then(VisionTags.descriptions())

    private fun exclusions() = Commands.literal("ExcludePlayer")
        .then(admin("add").then(word("player").executes { ctx ->
            val name = ctx.text("player")
            ctx.edit("已将 $name 列入排除名单") { excludedPlayers.add(name) }
        }))
        .then(admin("remove").then(word("player")
            .suggests { _, builder ->
                ModConfigManager.get().excludedPlayers.forEach { builder.suggest(it) }
                builder.buildFuture()
            }
            .executes { ctx ->
                val name = ctx.text("player")
                ctx.edit("已将 $name 移出排除名单") { excludedPlayers.remove(name) }
            }))

    private fun death(path: Boolean) = Commands.literal(if (path) "Path" else "vision").then(
        admin("PlayerDeath").then(Commands.argument("value", BoolArgumentType.bool()).executes { ctx ->
            val value = BoolArgumentType.getBool(ctx, "value")
            val verb = if (value) "将" else "将不"
            val action = if (path) "清除经过路径" else "干扰物品幻视"
            ctx.edit("玩家死亡时$verb$action") {
                if (path) pathClearOnDeath = value else visionInterferenceOnDeath = value
            }
        })
    )
}
