package com.kuilunfuzhe.monvhua.magic.vision.command

import com.kuilunfuzhe.monvhua.magic.vision.config.ModConfig
import com.kuilunfuzhe.monvhua.magic.vision.config.ModConfigManager
import com.kuilunfuzhe.monvhua.magic.vision.config.VisionSettings
import com.kuilunfuzhe.monvhua.magic.vision.network.ModPackets
import com.mojang.brigadier.arguments.IntegerArgumentType
import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import com.mojang.brigadier.context.CommandContext
import net.minecraft.ChatFormatting
import net.minecraft.commands.CommandSourceStack
import net.minecraft.commands.Commands
import net.minecraft.network.chat.Component

internal typealias VisionContext = CommandContext<CommandSourceStack>
internal typealias VisionNode = LiteralArgumentBuilder<CommandSourceStack>

internal fun admin(name: String) = Commands.literal(name).requires { it.hasPermission(2) }

internal fun word(key: String) = Commands.argument(key, StringArgumentType.word())

internal fun VisionContext.text(key: String): String = StringArgumentType.getString(this, key)

internal fun VisionContext.success(message: String, color: ChatFormatting = ChatFormatting.GREEN): Int {
    source.sendSuccess({ Component.literal(message).withStyle(color) }, false)
    return 1
}

internal fun VisionContext.failure(message: String): Int {
    source.sendFailure(Component.literal(message).withStyle(ChatFormatting.RED))
    return 0
}

internal fun VisionContext.edit(message: String, update: ModConfig.() -> Unit): Int {
    val error = ModConfigManager.update(update)
    if (error != null) return failure(error)
    ModPackets.syncConfigToAll(source.server)
    return success(message)
}

internal fun VisionContext.setting(
    key: String, value: String, message: String, color: ChatFormatting = ChatFormatting.GREEN
): Int {
    if (!source.hasPermission(2)) return failure("你没有权限更改设置")
    val error = ModPackets.applySetting(source.server, key, value)
    return if (error == null) success(message, color) else failure(error)
}

internal fun numericArgument(key: String, arg: String, describe: (Int) -> String) =
    VisionSettings.numbers.getValue(key).bounds.let { bounds ->
        Commands.argument(arg, IntegerArgumentType.integer(bounds.first, bounds.last))
            .requires { it.hasPermission(2) }
            .executes { ctx ->
                val value = IntegerArgumentType.getInteger(ctx, arg)
                ctx.setting(key, value.toString(), describe(value))
            }
    }

internal fun numeric(name: String, key: String, arg: String = "seconds", describe: (Int) -> String) =
    admin(name).then(numericArgument(key, arg, describe))

internal fun volume(name: String, key: String, title: String): VisionNode {
    fun axis(id: String) = Commands.argument(id, IntegerArgumentType.integer(1, 100))
    val z = axis("z").executes { ctx ->
        val sizes = listOf("x", "y", "z").associateWith { IntegerArgumentType.getInteger(ctx, it) }
        val message = title + "范围已设置为 " + sizes.values.joinToString(" x ")
        ctx.edit(message) {
            sizes.forEach { (id, size) -> VisionSettings.change(this, "${key}_$id", size.toString()) }
        }
    }
    return admin(name).then(axis("x").then(axis("y").then(z)))
}
