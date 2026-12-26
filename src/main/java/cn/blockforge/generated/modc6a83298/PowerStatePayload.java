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
 * 怪力魔法的 S2C 状态同步，字段含义与 HealStatePayload 一致，只是作用于怪力轮盘：
 *  - selected：当前选中的能力编号（1~4）
 *  - activeMask：位掩码，bit N 为 1 表示能力 N 处于持续开启状态（能力一"怪力"开关）
 *  - allowed：Power 标签在场且未被 Silenced 沉默
 *  - reason：0 正常 / 1 缺 Power 标签 / 2 被沉默
 *  - unlockedMask：位掩码，怪力现共 4 档能力且默认全解锁
 *  - grabCooldownSeconds：丢人（能力四）冷却剩余秒数，0 = 不在冷却
 */
public record PowerStatePayload(int selected, int activeMask, boolean allowed, int reason, int unlockedMask,
                                int grabCooldownSeconds) implements CustomPacketPayload {
    public static final Type<PowerStatePayload> ID = new Type<>(ResourceLocation.fromNamespaceAndPath(GeneratedMod.MOD_ID, "power_state"));
    public static final StreamCodec<RegistryFriendlyByteBuf, PowerStatePayload> CODEC = StreamCodec.ofMember(
        (value, buf) -> {
            buf.writeVarInt(value.selected());
            buf.writeVarInt(value.activeMask());
            buf.writeBoolean(value.allowed());
            buf.writeVarInt(value.reason());
            buf.writeVarInt(value.unlockedMask());
            buf.writeVarInt(value.grabCooldownSeconds());
        },
        buf -> new PowerStatePayload(buf.readVarInt(), buf.readVarInt(), buf.readBoolean(), buf.readVarInt(),
            buf.readVarInt(), buf.readVarInt())
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
