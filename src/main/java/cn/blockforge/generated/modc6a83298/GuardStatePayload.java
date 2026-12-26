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
 * "看守"魔法的服务端状态（S2C）：轮盘、HUD、冷却与进行倒计时都用这一条同步。
 * 沉默只影响被动里的"生命恢复 3"（silenced 标志），四个主动技能照常用，
 * 所以这里的 allowed 只看 guard 标签，不掺 Silenced。
 */
public record GuardStatePayload(boolean allowed, int reason, boolean silenced, int selected, int activeMask,
                                 int cooldown3Seconds, int cooldown4Seconds,
                                 int active3Seconds, int active4Seconds) implements CustomPacketPayload {
    public static final Type<GuardStatePayload> ID = new Type<>(ResourceLocation.fromNamespaceAndPath(GeneratedMod.MOD_ID, "guard_state"));
    public static final StreamCodec<RegistryFriendlyByteBuf, GuardStatePayload> CODEC = StreamCodec.ofMember(
        (value, buf) -> {
            buf.writeBoolean(value.allowed());
            buf.writeVarInt(value.reason());
            buf.writeBoolean(value.silenced());
            buf.writeVarInt(value.selected());
            buf.writeVarInt(value.activeMask());
            buf.writeVarInt(value.cooldown3Seconds());
            buf.writeVarInt(value.cooldown4Seconds());
            buf.writeVarInt(value.active3Seconds());
            buf.writeVarInt(value.active4Seconds());
        },
        buf -> new GuardStatePayload(buf.readBoolean(), buf.readVarInt(), buf.readBoolean(), buf.readVarInt(),
            buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt())
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
