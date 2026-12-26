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
 * S2C：血色天空扩散/消散动画的驱动包。客户端按曲线本地插值：
 * value(t) = start + (target - start) * min(1, 已过时间 / transitionMillis)。
 *
 *  - coverage：血色沿天穹从"信标插入点"向外扩散的角进度（1 = 污染整片天空）；
 *  - intensity：血色整体浓度（关闭时扩散停在原地、intensity 淡出，就是"消散"）；
 *  - origin：信标插入天空的源点（施法者开技瞬间的坐标），客户端据此定位扩散中心。
 *
 * 服务端只在"维度相位变化 / 玩家进维度"时补发，动画完全在客户端本地推进。
 */
public record BloodSkyPayload(
    double originX, double originY, double originZ, boolean hasOrigin,
    float startCoverage, float targetCoverage,
    float startIntensity, float targetIntensity,
    long transitionMillis
) implements CustomPacketPayload {
    public static final Type<BloodSkyPayload> ID = new Type<>(ResourceLocation.fromNamespaceAndPath(GeneratedMod.MOD_ID, "blood_sky"));
    public static final StreamCodec<RegistryFriendlyByteBuf, BloodSkyPayload> CODEC = StreamCodec.ofMember(
        (value, buf) -> {
            buf.writeDouble(value.originX());
            buf.writeDouble(value.originY());
            buf.writeDouble(value.originZ());
            buf.writeBoolean(value.hasOrigin());
            buf.writeFloat(value.startCoverage());
            buf.writeFloat(value.targetCoverage());
            buf.writeFloat(value.startIntensity());
            buf.writeFloat(value.targetIntensity());
            buf.writeVarLong(value.transitionMillis());
        },
        buf -> new BloodSkyPayload(
            buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readBoolean(),
            buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readVarLong())
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
