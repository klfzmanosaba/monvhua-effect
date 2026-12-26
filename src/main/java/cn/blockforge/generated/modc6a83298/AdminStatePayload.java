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
 * "管理员魔法一"的服务端状态：用于轮盘、HUD。
 *  - allowed：是不是管理员（OP 等级 ≥2，创造模式视为管理员）
 *  - reason：0 正常 / 1 不是管理员（对应客户端 REASON_* 常量）
 *  - charging：此刻是否正在蓄力"茈"（HUD 用来显示"蓄力中"）
 *  - selected：轮盘当前选中的能力（1 茈 / 2 物资透）
 *  - espActive：物资透是否开启中
 */
public record AdminStatePayload(boolean allowed, int reason, boolean charging,
                                int selected, boolean espActive) implements CustomPacketPayload {
    public static final Type<AdminStatePayload> ID = new Type<>(ResourceLocation.fromNamespaceAndPath(GeneratedMod.MOD_ID, "admin_state"));
    public static final StreamCodec<RegistryFriendlyByteBuf, AdminStatePayload> CODEC = StreamCodec.ofMember(
        (value, buf) -> {
            buf.writeBoolean(value.allowed());
            buf.writeVarInt(value.reason());
            buf.writeBoolean(value.charging());
            buf.writeVarInt(value.selected());
            buf.writeBoolean(value.espActive());
        },
        buf -> new AdminStatePayload(buf.readBoolean(), buf.readVarInt(), buf.readBoolean(),
            buf.readVarInt(), buf.readBoolean())
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
