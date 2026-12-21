package com.kuilunfuzhe.monvhua.magic.vision.command

import com.kuilunfuzhe.monvhua.magic.vision.util.TextBuilder
import net.minecraft.ChatFormatting
import net.minecraft.commands.Commands
import net.minecraft.network.chat.Component

internal fun visionHelp() = Commands.literal("help")
    .executes { ctx ->
        val source = ctx.source
        source.sendSystemMessage(TextBuilder.creditLine())
        source.sendSystemMessage(Component.literal("").withStyle(ChatFormatting.WHITE))

        val helpLines = listOf(
            "/vision_optimize scene start|end|status" to "开幕、收幕并清空记录、查看状态",
            "/vision_optimize block_level_one scope <x> <y> <z>" to "修改方块幻视第一阶段幻视区域",
            "/vision_optimize block search <秒>" to "修改方块幻视搜索时间",
            "/vision_optimize block_level_one after_time <秒>" to "修改第一阶段玩家经过判定时间",
            "/vision_optimize block_level_one player_interval <秒>" to "修改第一阶段玩家在一起判定间隔",
            "/vision_optimize block_level_two scope <x> <y> <z>" to "修改第二阶段幻视区域",
            "/vision_optimize block_level_two SideEffect_one <秒>" to "修改第二阶段「在我附近」判定区间",
            "/vision_optimize block_level_two SideEffect_two <min|infinity> <max|infinity>" to "修改第二阶段「不久前」判定区间",
            "/vision_optimize block_level_two SideEffect_three <min|infinity> <max|infinity>" to "修改第二阶段「最近」判定区间",
            "/vision_optimize block_level_two SideEffect_four <min|infinity> <max|infinity>" to "修改第二阶段「曾近」判定区间",
            "/vision_optimize block_level_three scope <x> <y> <z>" to "修改第三阶段幻视区域",
            "/vision_optimize block_level_three after_time <秒>" to "修改第三阶段玩家判定时间范围",
            "/vision_optimize block_level_one/block_level_two/block_level_three <计分板> <min|infinity> <max|infinity>" to "设置方块幻视计分板",
            "/vision_optimize block_level_one/block_level_two/block_level_three reset" to "重置方块幻视计分板",
            "/vision_optimize_gamerule Path PlayerDeath <true/false>" to "死亡是否清除路径",
            "/vision_optimize_gamerule vision PlayerDeath <true/false>" to "死亡是否干扰幻视",
            "/vision_optimize PathClear" to "清除所有玩家经过路径",
            "/vision_optimize VisionClear" to "重置所有物品记录",
            "/vision_optimize ExcludePlayer add/remove <玩家名称>" to "排除/取消排除玩家",
            "/vision_optimize nbt_level_one <数值>" to "设置一阶段物品幻视显示数量",
            "/vision_optimize nbt_level_two VisionTime <秒>" to "设置二阶段物品幻视时间",
            "/vision_optimize nbt_level PlayerDeathFalse <分钟>" to "设置死亡干扰时间",
            "/vision_optimize nbt_level_one/nbt_level_two <计分板> <min|infinity> <max|infinity>" to "设置物品幻视计分板",
            "/vision_optimize nbt_level_one/nbt_level_two reset" to "重置物品幻视计分板",
            "/vision_optimize tag <玩家名称> add/remove <标签>" to "管理玩家标签",
            "/vision_optimize tag <玩家名称> list" to "查看玩家标签",
            "/vision_optimize open tag add/remove/list <标签>" to "管理权限标签",
            "/vision_optimize block_level_one/two/three" to "手动设置方块幻视等级",
            "/vision_optimize nbt_level_one/two" to "手动设置物品幻视等级",
            "/vision_optimize disable" to "禁用mod",
            "/vision_optimize enable" to "启用mod",
            "/vision_optimize AllMember" to "全员可用模式",
            "/vision_optimize TagMember" to "特定标签模式",
            "/vision_optimize nbt_cooldown <时间(秒)>" to "修改物品幻视冷却时间",
            "/vision_optimize block_cooldown <时间(秒)>" to "修改方块幻视冷却时间",
            "/vision_optimize nbt_CoolDownReset" to "重置物品幻视冷却时间",
            "/vision_optimize block_CoolDownReset" to "重置方块幻视冷却时间",
            "/vision_optimize block_vision percent_set <0~100>" to "设置方块幻视初始成功率",
            "/vision_optimize block_vision fail_add <0~100>" to "设置方块幻视失败后提升概率",
            "/vision_optimize nbt_vision percent_set <0~100>" to "设置物品幻视初始成功率",
            "/vision_optimize nbt_vision fail_add <0~100>" to "设置物品幻视失败后提升概率",
            "/vision_optimize player_vision range <x> <y> <z>" to "设置人物幻视范围(单位格,以施术者为中心)",
            "/vision_optimize player_vision reaction <时间(单位秒)>" to "设置人物幻视被发现后反应时间",
            "/vision_optimize player_vision distance <数值>" to "设置人物幻视距离(单位格)",
            "/vision_optimize player_vision fail_cooldown <时间(单位分)>" to "设置人物幻视失败冷却",
            "/vision_optimize player_vision success_cooldown <时间(单位分)>" to "设置人物幻视成功冷却",
            "/vision_optimize player_vision raid <时间(单位刻)>" to "设置视野内幻视所需时间",
            "/vision_optimize player_vision sneak <时间(单位刻)>" to "设置视野外幻视所需时间",
            "/vision_optimize player_vision discover <时间(单位刻)>" to "设置第三者发现所需时间",
            "/vision_optimize player_vision third_perspective <数值(单位格)>" to "设置第三者视野内最远距离",
            "/vision_optimize player_vision tag add <文本> [<颜色(#000000)>]" to "添加人物幻视文本标签(可指定颜色)",
            "/vision_optimize player_vision tag remove <文本>" to "删除人物幻视文本标签",
            "/vision_optimize player_vision tag list" to "查看人物幻视文本标签",
            "/vision_optimize player_vision tag <玩家名称> add <标签文本>" to "为玩家分配人物幻视标签",
            "/vision_optimize player_vision tag <玩家名称> clear" to "清除玩家的人物幻视标签",
            "/vision_optimize player_vision tag tag_clear" to "清除所有人物幻视文本标签",
            "/vision_optimize player_vision tag player_clear" to "清除所有人物幻视标签分配",
            "/vision_optimize player_vision cooldown_reset" to "重置所有玩家的人物幻视冷却",
            "/vision_optimize player_vision level2 <计分板> <min|infinity> <max|infinity>" to "设置人物幻视二阶段计分板",
            "/vision_optimize player_vision level3 <计分板> <min|infinity> <max|infinity>" to "设置人物幻视三阶段计分板",
            "/vision_optimize player_vision_level_one/player_vision_level_two/player_vision_level_three <计分板> <min|infinity> <max|infinity>" to "设置人物幻视计分板",
            "/vision_optimize player_vision_level_one/player_vision_level_two/player_vision_level_three reset" to "重置人物幻视计分板",
            "/vision_optimize player_vision_level_one/two/three" to "手动设置人物幻视等级",
            "/vision_optimize manosaba on/off" to "开关魔法少女的魔女审判(角色名彩色显示)",
        )

        for ((cmd, desc) in helpLines) {
            source.sendSystemMessage(
                Component.literal(cmd).withStyle(ChatFormatting.YELLOW)
                    .append(Component.literal(" ").withStyle(ChatFormatting.WHITE))
                    .append(Component.literal(desc).withStyle(ChatFormatting.GREEN))
            )
        }
        source.sendSystemMessage(Component.literal(""))
        source.sendSystemMessage(Component.literal("感谢游玩魔溃喵").withStyle(ChatFormatting.GREEN))
        1
    }
