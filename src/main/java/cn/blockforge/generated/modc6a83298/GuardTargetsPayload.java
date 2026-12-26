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
 * S2C："监管"（看守能力四）扫到的玩家清单，只发给这位魔法持有者，所以只有他自己看得见。
 * 视觉表现直接套用感知能力一的紫色方块标记，但没有能量消耗那一套——清单到、标记就画，
 * 清单空、标记立刻消失。四个数组一一对应：实体 id、坐标兜底（本机没有这个实体时用它）。
 */
public record GuardTargetsPayload(int[] entityIds, double[] xs, double[] ys, double[] zs) implements CustomPacketPayload {
    /** 单包上限：监管只盯玩家，64 个绰绰有余。 */
    private static final int MAX_TARGETS = 64;

    public static final Type<GuardTargetsPayload> ID =
        new Type<>(ResourceLocation.fromNamespaceAndPath(GeneratedMod.MOD_ID, "guard_targets"));
    public static final StreamCodec<RegistryFriendlyByteBuf, GuardTargetsPayload> CODEC = StreamCodec.ofMember(
        (value, buf) -> {
            int size = Math.min(value.entityIds().length, MAX_TARGETS);
            buf.writeVarInt(size);
            for (int i = 0; i < size; i++) {
                buf.writeVarInt(value.entityIds()[i]);
                buf.writeDouble(value.xs()[i]);
                buf.writeDouble(value.ys()[i]);
                buf.writeDouble(value.zs()[i]);
            }
        },
        buf -> {
            int size = Math.max(0, Math.min(buf.readVarInt(), MAX_TARGETS));
            int[] ids = new int[size];
            double[] xs = new double[size];
            double[] ys = new double[size];
            double[] zs = new double[size];
            for (int i = 0; i < size; i++) {
                ids[i] = buf.readVarInt();
                xs[i] = buf.readDouble();
                ys[i] = buf.readDouble();
                zs[i] = buf.readDouble();
            }
            return new GuardTargetsPayload(ids, xs, ys, zs);
        }
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
