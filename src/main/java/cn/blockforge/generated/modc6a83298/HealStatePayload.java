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
 * S2C 状态同步。
 * activeMask 是位掩码：bit N 为 1 表示能力 N 正在持续运行。
 * 能力一和能力四都是"切换走也不会关"的持续能力，可能同时开启，
 * 所以不能用单个数字表示。
 */
public record HealStatePayload(int selected, int activeMask, boolean allowed, int reason, int unlockedMask) implements CustomPacketPayload {
    public static final Type<HealStatePayload> ID = new Type<>(ResourceLocation.fromNamespaceAndPath(GeneratedMod.MOD_ID, "heal_state"));
    public static final StreamCodec<RegistryFriendlyByteBuf, HealStatePayload> CODEC = StreamCodec.ofMember(
        (value, buf) -> {
            buf.writeVarInt(value.selected());
            buf.writeVarInt(value.activeMask());
            buf.writeBoolean(value.allowed());
            buf.writeVarInt(value.reason());
            buf.writeVarInt(value.unlockedMask());
        },
        buf -> new HealStatePayload(buf.readVarInt(), buf.readVarInt(), buf.readBoolean(), buf.readVarInt(), buf.readVarInt())
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
