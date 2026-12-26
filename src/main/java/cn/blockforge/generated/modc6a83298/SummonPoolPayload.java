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

import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** S2C：当前玩家「落笔成画」召唤池的权威副本（登录后、以及每次编辑后下发）。 */
public record SummonPoolPayload(List<String> entityIds, List<Integer> weights) implements CustomPacketPayload {
    public static final Type<SummonPoolPayload> ID =
        new Type<>(ResourceLocation.fromNamespaceAndPath(GeneratedMod.MOD_ID, "summon_pool"));
    private static final int READ_CAP = 128;

    public static final StreamCodec<RegistryFriendlyByteBuf, SummonPoolPayload> CODEC = StreamCodec.ofMember(
        (value, buf) -> {
            int size = Math.min(value.entityIds.size(), value.weights.size());
            buf.writeVarInt(size);
            for (int i = 0; i < size; i++) {
                buf.writeUtf(value.entityIds.get(i));
                buf.writeVarInt(value.weights.get(i) == null ? 0 : value.weights.get(i));
            }
        },
        buf -> {
            int size = Math.max(0, Math.min(buf.readVarInt(), READ_CAP));
            List<String> ids = new ArrayList<>(size);
            List<Integer> weights = new ArrayList<>(size);
            for (int i = 0; i < size; i++) {
                ids.add(buf.readUtf(256));
                weights.add(buf.readVarInt());
            }
            return new SummonPoolPayload(ids, weights);
        }
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
