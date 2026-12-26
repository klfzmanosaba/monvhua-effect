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
 * "灭世魔女"魔法的 S2C 状态同步（血色天迁走后只剩两档设计中的占位能力）：
 *  - allowed：GrandWitch 标签在场、未被 Silenced 沉默、且不是旁观者
 *  - reason：0 正常 / 1 缺 GrandWitch 标签 / 2 被沉默 / 3 旁观者
 *  - selected：轮盘当前选中的档位（1 魔女因子 / 2 魔女杀手）
 */
public record ApocalypseStatePayload(boolean allowed, int reason, int selected) implements CustomPacketPayload {
    public static final Type<ApocalypseStatePayload> ID = new Type<>(ResourceLocation.fromNamespaceAndPath(GeneratedMod.MOD_ID, "apo_state"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ApocalypseStatePayload> CODEC = StreamCodec.ofMember(
        (value, buf) -> {
            buf.writeBoolean(value.allowed());
            buf.writeVarInt(value.reason());
            buf.writeVarInt(value.selected());
        },
        buf -> new ApocalypseStatePayload(buf.readBoolean(), buf.readVarInt(), buf.readVarInt())
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
