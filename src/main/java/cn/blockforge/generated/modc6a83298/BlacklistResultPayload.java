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
 * S2C：快速破拆黑名单一次操作的回执，界面底部状态条据此显示"加没加进去、为什么失败"。
 * kind：1=已添加 2=已移除 3=已在名单中 4=名单已满 5=方块 ID 不存在 6=没有管理员权限。
 */
public record BlacklistResultPayload(int kind, String blockId) implements CustomPacketPayload {
    public static final Type<BlacklistResultPayload> ID = new Type<>(ResourceLocation.fromNamespaceAndPath(GeneratedMod.MOD_ID, "blacklist_result"));
    public static final int KIND_ADDED = 1;
    public static final int KIND_REMOVED = 2;
    public static final int KIND_ALREADY = 3;
    public static final int KIND_FULL = 4;
    public static final int KIND_INVALID = 5;
    public static final int KIND_NO_PERMISSION = 6;

    public static final StreamCodec<RegistryFriendlyByteBuf, BlacklistResultPayload> CODEC = StreamCodec.ofMember(
        (value, buf) -> {
            buf.writeVarInt(value.kind);
            buf.writeUtf(value.blockId);
        },
        buf -> new BlacklistResultPayload(buf.readVarInt(), buf.readUtf())
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
