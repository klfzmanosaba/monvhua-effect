/*
 * hiromagic - a Minecraft Fabric witch-magic mod.
 * Copyright (C) 2026 HanMoShuangSheng (寒墨霜笙)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package cn.blockforge.generated.modc6a83298;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * "漂浮"魔法的服务端状态（S2C）：HUD、轮盘中心数值与能量条都用这一条同步。
 * costPerSecond 为本档每秒能量消耗，只在真正飞行时按飞行时长折算扣除
 *   （MonvhuaFull 为 0）；speedPercent 为垂直飞行速度对创造速度的百分比
 *   （10%~100% 按档位，MonvhuaFull 为 120%），水平飞行不受其影响；
 * regenPerSecond 固定 100，只在能力关闭时生效。
 * fullAccess 表示拥有 MonvhuaFull（创造视为拥有）——决定轮盘里能力四"寻空蜡翼"
 *   与能力五"回归大地"是否解锁（能力二、三尚未构思，永远锁定）；
 * selected 为轮盘当前选中档位，供魔法键路由到对应能力；
 * ascendActive / descendActive 为能力四、五的运行状态（descendActive 在
 *   关闭后的"落场冲击"期间仍为 true）。
 */
public record FloatStatePayload(boolean allowed, int reason, boolean active, int energy, int energyMax,
                                 boolean depleted, int costPerSecond, int speedPercent,
                                 int regenPerSecond, boolean fullAccess, int selected,
                                 boolean ascendActive, boolean descendActive) implements CustomPacketPayload {
    public static final Type<FloatStatePayload> ID = new Type<>(ResourceLocation.fromNamespaceAndPath(GeneratedMod.MOD_ID, "float_state"));
    public static final StreamCodec<RegistryFriendlyByteBuf, FloatStatePayload> CODEC = StreamCodec.ofMember(
        (value, buf) -> {
            buf.writeBoolean(value.allowed());
            buf.writeVarInt(value.reason());
            buf.writeBoolean(value.active());
            buf.writeVarInt(value.energy());
            buf.writeVarInt(value.energyMax());
            buf.writeBoolean(value.depleted());
            buf.writeVarInt(value.costPerSecond());
            buf.writeVarInt(value.speedPercent());
            buf.writeVarInt(value.regenPerSecond());
            buf.writeBoolean(value.fullAccess());
            buf.writeVarInt(value.selected());
            buf.writeBoolean(value.ascendActive());
            buf.writeBoolean(value.descendActive());
        },
        buf -> new FloatStatePayload(buf.readBoolean(), buf.readVarInt(), buf.readBoolean(), buf.readVarInt(),
            buf.readVarInt(), buf.readBoolean(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
            buf.readBoolean(), buf.readVarInt(), buf.readBoolean(), buf.readBoolean())
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
