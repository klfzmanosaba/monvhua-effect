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
 * "液体操控"魔法的服务端状态（S2C）：HUD 双充能条、轮盘档位与水面行走开关
 * 都吃这一条同步。
 *
 * water/blood 为两池充能（水蓝/血红），cap 为有效能量上限
 * （分档上限减去活体画灵每只占用的 50，第 21 条）；
 * activeMask 位 1=储液、3=避水术、4=剥离（开关型能力此刻是否开着）；
 * unlockedMask 位 1..5 为各档位解锁（三 monvhua≥10、四 ≥45、五 ≥60，创造全解锁）；
 * walkOnWater 为"避水术此刻真正生效"（客户端水面行走的物理开关）；
 * paintCharge 为落笔成画蓄力进度（0=没在蓄，最大 20 tick=1 秒）；
 * selected 为轮盘当前选中档位，魔法键按它分流。
 */
public record LiquidStatePayload(boolean allowed, int reason, int selected,
                                  int water, int blood, int cap,
                                  int activeMask, int unlockedMask,
                                  boolean walkOnWater, int paintCharge) implements CustomPacketPayload {
    public static final Type<LiquidStatePayload> ID =
        new Type<>(ResourceLocation.fromNamespaceAndPath(GeneratedMod.MOD_ID, "liquid_state"));
    public static final StreamCodec<RegistryFriendlyByteBuf, LiquidStatePayload> CODEC = StreamCodec.ofMember(
        (value, buf) -> {
            buf.writeBoolean(value.allowed());
            buf.writeVarInt(value.reason());
            buf.writeVarInt(value.selected());
            buf.writeVarInt(value.water());
            buf.writeVarInt(value.blood());
            buf.writeVarInt(value.cap());
            buf.writeVarInt(value.activeMask());
            buf.writeVarInt(value.unlockedMask());
            buf.writeBoolean(value.walkOnWater());
            buf.writeVarInt(value.paintCharge());
        },
        buf -> new LiquidStatePayload(buf.readBoolean(), buf.readVarInt(), buf.readVarInt(),
            buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
            buf.readVarInt(), buf.readBoolean(), buf.readVarInt())
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
