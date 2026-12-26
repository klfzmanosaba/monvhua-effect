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
 * S2C（同维度广播）："寻空蜡翼 / 回归大地"的表演指令。一条包驱动客户端三件事：
 * 镜头震动的强度曲线、云层目标高度、入场/落场音效——方块碎屑粒子完全由客户端
 * 按震动强度在本地采样生成，不占网络。
 *
 * shakeMode：
 *  0 = 停止（强度就地衰减归零）；
 *  1 = 平稳轻震（持续，直到下一条包改变）；
 *  2 = 强烈起震，strongSeconds 秒内收敛到轻震（能力四：上升开始）；
 *  3 = 强烈落震，strongSeconds 秒内衰减归零（能力五：落场冲击）。
 * cloudTargetY：云层动画的目标绝对高度；NaN = 本维度没有云层（末地等），客户端不动云。
 */
public record FloatQuakePayload(int shakeMode, float strongSeconds, double cloudTargetY) implements CustomPacketPayload {
    public static final Type<FloatQuakePayload> ID = new Type<>(ResourceLocation.fromNamespaceAndPath(GeneratedMod.MOD_ID, "float_quake"));
    public static final StreamCodec<RegistryFriendlyByteBuf, FloatQuakePayload> CODEC = StreamCodec.ofMember(
        (value, buf) -> {
            buf.writeVarInt(value.shakeMode());
            buf.writeFloat(value.strongSeconds());
            buf.writeDouble(value.cloudTargetY());
        },
        buf -> new FloatQuakePayload(buf.readVarInt(), buf.readFloat(), buf.readDouble())
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
