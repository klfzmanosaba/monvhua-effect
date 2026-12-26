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
 * 快速破拆黑名单编辑：action 0=请求当前列表；1=添加方块；2=移除方块。
 * blockId 为 "命名空间:路径"；0 时留空。仅管理员的添加/移除会被服务端接受。
 */
public record BlacklistEditPayload(int action, String blockId) implements CustomPacketPayload {
    public static final Type<BlacklistEditPayload> ID = new Type<>(ResourceLocation.fromNamespaceAndPath(GeneratedMod.MOD_ID, "blacklist_edit"));
    public static final int ACTION_REQUEST = 0;
    public static final int ACTION_ADD = 1;
    public static final int ACTION_REMOVE = 2;

    public static final StreamCodec<RegistryFriendlyByteBuf, BlacklistEditPayload> CODEC = StreamCodec.ofMember(
        (value, buf) -> {
            buf.writeVarInt(value.action);
            buf.writeUtf(value.blockId);
        },
        buf -> new BlacklistEditPayload(buf.readVarInt(), buf.readUtf())
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
