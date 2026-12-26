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
 * S2C：感知魔法的服务端状态。
 * 除了轮盘/HUD 需要的开关与能量，还把当前分数档位的"范围/每秒消耗/每秒回复"一起发给客户端，
 * 这样轮盘上能直接看到自己这一档的实际数值（MonvhuaFull 时范围为 -1，界面显示"无限"）。
 */
public record PerceptionStatePayload(boolean allowed, boolean perceptionTagged, int reason, int selected,
                                     int activeMask,
                                     int unlockedMask,
                                     int energy, int energyMax, boolean depleted,
                                     int range1, int range2,
                                     int cost1, int cost2, int regen) implements CustomPacketPayload {
    public static final Type<PerceptionStatePayload> ID =
        new Type<>(ResourceLocation.fromNamespaceAndPath(GeneratedMod.MOD_ID, "perception_state"));
    public static final StreamCodec<RegistryFriendlyByteBuf, PerceptionStatePayload> CODEC = StreamCodec.ofMember(
        (value, buf) -> {
            buf.writeBoolean(value.allowed());
            buf.writeBoolean(value.perceptionTagged());
            buf.writeVarInt(value.reason());
            buf.writeVarInt(value.selected());
            buf.writeVarInt(value.activeMask());
            buf.writeVarInt(value.unlockedMask());
            buf.writeVarInt(value.energy());
            buf.writeVarInt(value.energyMax());
            buf.writeBoolean(value.depleted());
            buf.writeVarInt(value.range1());
            buf.writeVarInt(value.range2());
            buf.writeVarInt(value.cost1());
            buf.writeVarInt(value.cost2());
            buf.writeVarInt(value.regen());
        },
        buf -> new PerceptionStatePayload(buf.readBoolean(), buf.readBoolean(), buf.readVarInt(), buf.readVarInt(),
            buf.readVarInt(), buf.readVarInt(),
            buf.readVarInt(), buf.readVarInt(), buf.readBoolean(),
            buf.readVarInt(), buf.readVarInt(),
            buf.readVarInt(), buf.readVarInt(), buf.readVarInt())
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
