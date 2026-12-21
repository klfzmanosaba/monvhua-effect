package com.kuilunfuzhe.monvhua.magic.vision.command

import com.kuilunfuzhe.monvhua.magic.vision.config.ModConfigManager
import net.minecraft.ChatFormatting
import net.minecraft.commands.Commands

internal object VisionTags {
    private fun suggested(key: String, names: () -> Collection<String>) = word(key).suggests { _, builder ->
        names().forEach { builder.suggest(it) }
        builder.buildFuture()
    }

    fun permissions() = Commands.literal("open").then(
        admin("tag")
            .then(Commands.literal("add").then(word("tag").executes { ctx ->
                val tag = ctx.text("tag")
                ctx.setting("open_tag_add", tag, "已添加权限标签: $tag (幻视已启用)")
            }))
            .then(Commands.literal("remove").then(suggested("tag") { ModConfigManager.get().accessTags }.executes { ctx ->
                val tag = ctx.text("tag")
                // Unlike the settings UI, this command keeps player assignments.
                ctx.edit("已移除权限标签: $tag") {
                    accessTags.remove(tag)
                    tagVisionEnabled.remove(tag)
                }
            }))
            .then(Commands.literal("list").executes { ctx ->
                val config = ModConfigManager.get()
                val tags = config.accessTags.joinToString(", ") {
                    val icon = if (it in config.tagVisionEnabled) "✓" else "✕"
                    "$it(幻视$icon)"
                }
                ctx.success(if (tags.isEmpty()) "当前没有已添加的权限标签" else "已添加的权限标签: $tags")
            })
            .then(Commands.literal("vision").then(permission(true)).then(permission(false)))
    )

    private fun permission(enable: Boolean): VisionNode {
        val action = if (enable) "enable" else "disable"
        val tag = suggested("tag") {
            val config = ModConfigManager.get()
            if (enable) config.accessTags else config.tagVisionEnabled
        }
        return Commands.literal(action).then(tag.executes { ctx ->
            val name = ctx.text("tag")
            val verb = if (enable) "启用" else "禁用"
            ctx.setting("tag_vision_$action", name, "已为标签 '$name'${verb}幻视功能")
        })
    }

    fun assignments() = admin("tag").then(
        word("player")
            .then(assignment(true))
            .then(assignment(false))
            .then(Commands.literal("list").executes { ctx ->
                val name = ctx.text("player")
                val tags = ModConfigManager.get().playerTags[name].orEmpty()
                if (tags.isEmpty()) ctx.success("$name 没有标签", ChatFormatting.YELLOW)
                else ctx.success("$name 的标签: " + tags.joinToString(", "))
            })
    )

    private fun assignment(add: Boolean): VisionNode {
        val action = if (add) "add" else "remove"
        return Commands.literal(action).then(word("tag").executes { ctx ->
            val name = ctx.text("player")
            val tag = ctx.text("tag")
            val message = if (add) "已为 $name 添加标签 $tag (仅在标签模式下生效)" else "已为 $name 移除标签 $tag"
            ctx.setting("player_tag_$action", "$name|$tag", message)
        })
    }

    fun descriptions() = admin("tag")
        .then(Commands.literal("add").then(word("text")
            .executes { describe(it, null) }
            .then(word("color").executes { describe(it, it.text("color")) })))
        .then(Commands.literal("remove").then(description("text").executes { ctx ->
            val tag = ctx.text("text")
            ctx.setting("pv_tag_remove", tag, "已删除人物幻视文本标签: $tag")
        }))
        .then(Commands.literal("list").executes { ctx ->
            val tags = ModConfigManager.get().playerVisionTags.keys
            ctx.success(if (tags.isEmpty()) "当前没有人物幻视文本标签" else "人物幻视文本标签: " + tags.joinToString(", "))
        })
        .then(word("player")
            .then(Commands.literal("add").then(description("tag").executes(::assignDescription)))
            .then(Commands.literal("clear").executes { ctx ->
                val player = ctx.text("player")
                ctx.setting("pv_player_tag_clear", player, "已清除 $player 的人物幻视标签")
            }))
        .then(Commands.literal("tag_clear").executes { it.setting("pv_tag_clear_all", "", "已清除所有人物幻视文本标签及分配") })
        .then(Commands.literal("player_clear").executes { it.setting("pv_player_clear_all", "", "已清除所有人物幻视标签分配") })

    private fun description(key: String) = suggested(key) { ModConfigManager.get().playerVisionTags.keys }

    private fun describe(ctx: VisionContext, color: String?): Int {
        val text = ctx.text("text")
        val rgb = color?.removePrefix("#")?.takeIf { it.length == 6 }?.toIntOrNull(16)
        val argb = (rgb ?: 0xFFFFFF) or 0xFF000000.toInt()
        val label = if (color == null) "默认白色" else "颜色: $color"
        return ctx.setting("pv_tag_add", "$text|$argb", "已添加人物幻视文本标签: $text ($label)")
    }

    private fun assignDescription(ctx: VisionContext): Int {
        val name = ctx.text("player")
        val tag = ctx.text("tag")
        val config = ModConfigManager.get()
        if (tag !in config.playerVisionTags) return ctx.failure("标签 '$tag' 不存在")
        if (name in config.playerVisionPlayerTags) return ctx.failure("$name 已设有标签，请先清除")
        if (tag in config.playerVisionPlayerTags.values) return ctx.failure("标签 '$tag' 已被分配给其他玩家")
        return ctx.setting("pv_player_tag_add", "$name|$tag", "已为 $name 分配人物幻视标签: $tag")
    }
}
