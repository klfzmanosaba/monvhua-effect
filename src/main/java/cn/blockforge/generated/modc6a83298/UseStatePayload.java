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
 * 客户端把"按住类输入"的按下/松开边沿上报给服务端。
 * key 区分输入源，两条互不相干的输入各走各的通道：
 *  - KEY_CAST：释放魔法键（默认鼠标侧键5，控制界面可改）的"按住施法"通道，
 *    用于治愈侧的按住持续技能（2/3/5，含空手施法）。
 * 怪力侧的"破门而入/投掷"、管理员侧的"茈"用同一个键但走另一条通道
 * （KickDoorPayload / Button5Payload）；开关型能力（一/四等）也不走这里，
 * 客户端在按下沿直接发 ToggleAbilityPayload。所有通道在客户端都"先检测手中物品
 * 再决定是否发包"：拿着别的模组的物品时，绝大多数情况下这个键完全放行。
 */
public record UseStatePayload(int key, boolean pressed) implements CustomPacketPayload {
    public static final int KEY_CAST = 0;
    /** 投掷的"拉弓"输入：按下开始蓄力，松手投出（与原版弓箭同款手感）。 */
    public static final int KEY_THROW = 1;

    public static final Type<UseStatePayload> ID = new Type<>(ResourceLocation.fromNamespaceAndPath(GeneratedMod.MOD_ID, "use_state"));
    public static final StreamCodec<RegistryFriendlyByteBuf, UseStatePayload> CODEC = StreamCodec.ofMember(
        (value, buf) -> {
            buf.writeVarInt(value.key);
            buf.writeBoolean(value.pressed);
        },
        buf -> new UseStatePayload(buf.readVarInt(), buf.readBoolean())
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
