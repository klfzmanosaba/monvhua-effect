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

/**
 * C2S：可召唤生物配置面板的编辑请求。
 * action 0=请求当前召唤池；1=整表保存（ids/weights 一一对应，服务端校验后回发权威副本）。
 * ids 为 "命名空间:路径" 形式的实体注册 ID——直接遍历实体注册表就能拿到，天然兼容其他模组的生物。
 */
public record SummonEditPayload(int action, List<String> ids, List<Integer> weights) implements CustomPacketPayload {
    public static final Type<SummonEditPayload> ID =
        new Type<>(ResourceLocation.fromNamespaceAndPath(GeneratedMod.MOD_ID, "summon_edit"));
    public static final int ACTION_REQUEST = 0;
    public static final int ACTION_SAVE = 1;
    /** 恶意/异常包防御：读取时截断到该条数。 */
    private static final int READ_CAP = 128;

    public static final StreamCodec<RegistryFriendlyByteBuf, SummonEditPayload> CODEC = StreamCodec.ofMember(
        (value, buf) -> {
            buf.writeVarInt(value.action);
            int size = Math.min(value.ids.size(), value.weights.size());
            buf.writeVarInt(size);
            for (int i = 0; i < size; i++) {
                buf.writeUtf(value.ids.get(i));
                buf.writeVarInt(value.weights.get(i) == null ? 0 : value.weights.get(i));
            }
        },
        buf -> {
            int action = buf.readVarInt();
            int size = Math.max(0, Math.min(buf.readVarInt(), READ_CAP));
            List<String> ids = new ArrayList<>(size);
            List<Integer> weights = new ArrayList<>(size);
            for (int i = 0; i < size; i++) {
                ids.add(buf.readUtf(256));
                weights.add(buf.readVarInt());
            }
            return new SummonEditPayload(action, ids, weights);
        }
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
