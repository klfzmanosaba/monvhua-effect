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
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * S2C：幻视魔法的服务端状态（轮盘/HUD/冷却/寻迹结果）。
 * trackText + trackLeftSeconds：寻迹成功后的"谁、多久之前"，HUD 持续显示一分钟。
 * scanRadius/scanPercent/scanAgeMinutes/trackPercent：当前分数档位的实际数值，轮盘上直接看。
 * cd3Seconds/ghostPercent：能力三"过往之影"的冷却与当前成功率（阈值 60/70/80 分档，
 * MonvhuaFull 恒为 100%；MonvhuaFull 下冷却为 0）。active*Seconds 表示技能正在持续显示的剩余时间，
 * 持续期间尚未开始 CD。
 */
public record VisionStatePayload(boolean allowed, int reason, int selected,
                                 int cd1Seconds, int cd2Seconds, int cd3Seconds,
                                 int active1Seconds, int active2Seconds, int active3Seconds,
                                 Component trackText, int trackLeftSeconds,
                                 int scanRadius, int scanPercent, int scanAgeMinutes,
                                 int trackPercent, int ghostPercent) implements CustomPacketPayload {
    public static final Type<VisionStatePayload> ID =
        new Type<>(ResourceLocation.fromNamespaceAndPath(GeneratedMod.MOD_ID, "vision_state"));
    public static final StreamCodec<RegistryFriendlyByteBuf, VisionStatePayload> CODEC = StreamCodec.ofMember(
        (value, buf) -> {
            buf.writeBoolean(value.allowed());
            buf.writeVarInt(value.reason());
            buf.writeVarInt(value.selected());
            buf.writeVarInt(value.cd1Seconds());
            buf.writeVarInt(value.cd2Seconds());
            buf.writeVarInt(value.cd3Seconds());
            buf.writeVarInt(value.active1Seconds());
            buf.writeVarInt(value.active2Seconds());
            buf.writeVarInt(value.active3Seconds());
            ComponentSerialization.TRUSTED_CONTEXT_FREE_STREAM_CODEC.encode(buf, value.trackText());
            buf.writeVarInt(value.trackLeftSeconds());
            buf.writeVarInt(value.scanRadius());
            buf.writeVarInt(value.scanPercent());
            buf.writeVarInt(value.scanAgeMinutes());
            buf.writeVarInt(value.trackPercent());
            buf.writeVarInt(value.ghostPercent());
        },
        buf -> new VisionStatePayload(buf.readBoolean(), buf.readVarInt(), buf.readVarInt(),
            buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
            buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
            ComponentSerialization.TRUSTED_CONTEXT_FREE_STREAM_CODEC.decode(buf), buf.readVarInt(),
            buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt())
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
