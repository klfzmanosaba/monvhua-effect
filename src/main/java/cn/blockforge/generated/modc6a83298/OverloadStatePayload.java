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

/** 过载魔法的服务端状态：用于轮盘、HUD、冷却和客户端禁止疾跑。 */
public record OverloadStatePayload(boolean allowed, int reason, boolean active, boolean backlash,
                                   int cooldownSeconds) implements CustomPacketPayload {
    public static final Type<OverloadStatePayload> ID = new Type<>(ResourceLocation.fromNamespaceAndPath(GeneratedMod.MOD_ID, "overload_state"));
    public static final StreamCodec<RegistryFriendlyByteBuf, OverloadStatePayload> CODEC = StreamCodec.ofMember(
        (value, buf) -> {
            buf.writeBoolean(value.allowed());
            buf.writeVarInt(value.reason());
            buf.writeBoolean(value.active());
            buf.writeBoolean(value.backlash());
            buf.writeVarInt(value.cooldownSeconds());
        },
        buf -> new OverloadStatePayload(buf.readBoolean(), buf.readVarInt(), buf.readBoolean(), buf.readBoolean(),
            buf.readVarInt())
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
