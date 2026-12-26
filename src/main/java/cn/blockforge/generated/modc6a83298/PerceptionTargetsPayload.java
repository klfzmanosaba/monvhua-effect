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
 * S2C：感知到的目标清单（只发给这位魔法持有者，所以只有他自己看得见）。
 * 五个数组一一对应：实体 id、坐标兜底（客户端本地没有这个实体时用它）、标记位。
 * 标记位：1 = 紫色方块标记（能力一）、2 = "魔女之息"轮廓目标（能力二，轮廓走原版发光管线，
 * 客户端按这份名单放行 hasOutline，不再依赖状态效果同步）。
 */
public record PerceptionTargetsPayload(int[] entityIds, double[] xs, double[] ys, double[] zs,
                                       int[] flags) implements CustomPacketPayload {
    public static final int FLAG_MARKER = 1;
    public static final int FLAG_OUTLINE = 2;
    /** 单包上限，和 PerceptionSystem 的扫描上限一致。 */
    private static final int MAX_TARGETS = 96;

    public static final Type<PerceptionTargetsPayload> ID =
        new Type<>(ResourceLocation.fromNamespaceAndPath(GeneratedMod.MOD_ID, "perception_targets"));
    public static final StreamCodec<RegistryFriendlyByteBuf, PerceptionTargetsPayload> CODEC = StreamCodec.ofMember(
        (value, buf) -> {
            int size = Math.min(value.entityIds().length, MAX_TARGETS);
            buf.writeVarInt(size);
            for (int i = 0; i < size; i++) {
                buf.writeVarInt(value.entityIds()[i]);
                buf.writeDouble(value.xs()[i]);
                buf.writeDouble(value.ys()[i]);
                buf.writeDouble(value.zs()[i]);
                buf.writeVarInt(i < value.flags().length ? value.flags()[i] : 0);
            }
        },
        buf -> {
            int size = Math.max(0, Math.min(buf.readVarInt(), MAX_TARGETS));
            int[] ids = new int[size];
            double[] xs = new double[size];
            double[] ys = new double[size];
            double[] zs = new double[size];
            int[] flags = new int[size];
            for (int i = 0; i < size; i++) {
                ids[i] = buf.readVarInt();
                xs[i] = buf.readDouble();
                ys[i] = buf.readDouble();
                zs[i] = buf.readDouble();
                flags[i] = buf.readVarInt();
            }
            return new PerceptionTargetsPayload(ids, xs, ys, zs, flags);
        }
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
