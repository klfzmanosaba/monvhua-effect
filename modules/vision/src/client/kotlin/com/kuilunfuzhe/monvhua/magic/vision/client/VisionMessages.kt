package com.kuilunfuzhe.monvhua.magic.vision.client

import com.kuilunfuzhe.monvhua.magic.vision.network.BlockVisionResultS2CPacket
import com.kuilunfuzhe.monvhua.magic.vision.network.ItemVisionResultS2CPacket
import com.kuilunfuzhe.monvhua.magic.vision.network.PlayerVisionResultS2CPacket
import com.kuilunfuzhe.monvhua.magic.vision.network.PlayerVisionWarningS2CPacket
import com.kuilunfuzhe.monvhua.magic.vision.util.TextBuilder
import net.minecraft.client.player.LocalPlayer
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.item.ItemStack

internal object VisionMessages {
    fun block(player: LocalPlayer, result: BlockVisionResultS2CPacket) {
        val config = ClientVisionState.cachedConfig
        if (result.entries.isEmpty()) {
            player.displayClientMessage(TextBuilder.blockNoResults(), false)
            return
        }
        when (result.level) {
            1 -> for ((id, group) in result.entries.groupBy { it.groupId }) {
                val message = if (id < 0 || group.size == 1) {
                    TextBuilder.blockL1Single(group.first().playerName, config)
                } else {
                    TextBuilder.blockL1Group(group.map { it.playerName }, config)
                }
                player.displayClientMessage(message, false)
            }
            2 -> for ((category, members) in result.entries.groupBy { it.groupId }.toSortedMap()) {
                val names = members.map { it.playerName }
                val message = when (category) {
                    0 -> TextBuilder.blockL2NearMe(names, config)
                    1 -> TextBuilder.blockL2Recently(names, config)
                    2 -> TextBuilder.blockL2Lately(names, config)
                    3 -> TextBuilder.blockL2Once(names, config)
                    else -> continue
                }
                player.displayClientMessage(message, false)
            }
            3 -> for (entry in result.entries) {
                player.displayClientMessage(TextBuilder.blockL3Entry(entry.playerName, entry.timeSeconds, config), false)
            }
        }
    }

    fun item(player: LocalPlayer, result: ItemVisionResultS2CPacket) {
        when {
            result.deathInterfered -> player.displayClientMessage(TextBuilder.itemDeathInterference(), false)
            result.holders.isEmpty() -> player.displayClientMessage(TextBuilder.itemNoPrevious(), false)
            else -> {
                player.displayClientMessage(TextBuilder.itemVisionHeader(), false)
                for (holder in result.holders) {
                    val name = TextBuilder.manosabaColoredName(holder.playerName, ClientVisionState.cachedConfig)
                    player.displayClientMessage(name, false)
                }
            }
        }
    }

    fun warning(player: LocalPlayer, packet: PlayerVisionWarningS2CPacket) {
        val profile = player.gameProfile.name
        val label = player.displayName?.string
        val isCaster = packet.casterName == profile || packet.casterName == label
        val isTarget = packet.targetName == profile || packet.targetName == label
        val config = ClientVisionState.cachedConfig
        val caster = TextBuilder.manosabaColoredName(packet.casterName, config)
        val target = TextBuilder.manosabaColoredName(packet.targetName, config)
        val message = when {
            packet.warningType == 0 && isTarget -> TextBuilder.playerVisionInViewWarning(caster)
            packet.warningType == 1 && !isCaster && !isTarget -> TextBuilder.playerVisionThirdPartyRaid(caster, target)
            packet.warningType == 2 && !isCaster && !isTarget -> TextBuilder.playerVisionThirdPartySneak(caster, target)
            packet.warningType == 3 && isTarget -> TextBuilder.playerVisionDiscovered(caster)
            packet.warningType == 3 && isCaster -> TextBuilder.playerVisionDiscoveredCaster(target)
            else -> return
        }
        player.displayClientMessage(message, packet.warningType == 0 || packet.warningType == 3)
    }

    fun hotbar(player: LocalPlayer, packet: PlayerVisionResultS2CPacket) {
        if (packet.hotbarItemNames.isEmpty() || packet.visionLevel !in 2..3) return
        val slots = if (packet.visionLevel == 3) 3 else 1
        val range = if (slots == 3) "1~3" else "1"
        val header = TextBuilder.yellow("§e" + packet.targetName + " §7的物品栏 (" + range + "):")
        player.displayClientMessage(header, false)
        packet.hotbarItemNames.take(slots).forEachIndexed { index, value ->
            val line = Component.literal("  §7[" + (index + 1) + "] ").append(itemLabel(value))
            player.displayClientMessage(line, false)
        }
    }

    private fun itemLabel(value: String): Component {
        if (value == "empty") return Component.literal("§8空").withStyle { it.withColor(0x888888) }
        val id = ResourceLocation.tryParse(value.substringBefore('|')) ?: return TextBuilder.gray("未知物品")
        val item = BuiltInRegistries.ITEM.getValue(id)
        val count = value.substringAfter('|', "1").toIntOrNull()?.takeIf { it > 0 } ?: 1
        val stack = ItemStack(item, count)
        if (stack.isEmpty) return TextBuilder.gray("未知物品")
        return stack.hoverName.copy().withStyle { it.withColor(0xFFFFFF) }.append(Component.literal(" §7x" + count))
    }
}
