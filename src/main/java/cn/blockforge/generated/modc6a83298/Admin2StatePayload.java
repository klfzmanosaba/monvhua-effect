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
 * "管理员魔法二"的 S2C 状态同步（能力一"血色天"，由灭世魔女迁入）：
 *  - allowed：是不是管理员（OP 等级 ≥2，创造模式视为管理员，与管理员魔法一同一把尺子）
 *  - reason：0 正常 / 1 不是管理员 / 3 旁观者（与客户端 REASON_* 常量对应）
 *  - active：血色天此刻是否处于开启（含 10 秒扩散期）
 *  - cooldownSeconds：开/关共用 30 秒冷却的剩余秒数，0 = 不在冷却
 */
public record Admin2StatePayload(boolean allowed, int reason, boolean active, int cooldownSeconds) implements CustomPacketPayload {
    public static final Type<Admin2StatePayload> ID = new Type<>(ResourceLocation.fromNamespaceAndPath(GeneratedMod.MOD_ID, "admin2_state"));
    public static final StreamCodec<RegistryFriendlyByteBuf, Admin2StatePayload> CODEC = StreamCodec.ofMember(
        (value, buf) -> {
            buf.writeBoolean(value.allowed());
            buf.writeVarInt(value.reason());
            buf.writeBoolean(value.active());
            buf.writeVarInt(value.cooldownSeconds());
        },
        buf -> new Admin2StatePayload(buf.readBoolean(), buf.readVarInt(), buf.readBoolean(), buf.readVarInt())
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
