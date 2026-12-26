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
 * S2C：管理员魔法一·物资透的容器清单（只发给这位魔法持有者，别人看不见）。
 * 每个 long 是 BlockPos.asLong() 打包的坐标；判定在服务端完成，
 * 因此任何模组实现 Inventory / InventoryProvider 接口的容器都会被描边。
 */
public record ContainerEspPayload(long[] positions) implements CustomPacketPayload {
    /** 与服务端扫描上限一致。 */
    private static final int MAX_POSITIONS = 512;

    public static final Type<ContainerEspPayload> ID =
        new Type<>(ResourceLocation.fromNamespaceAndPath(GeneratedMod.MOD_ID, "container_esp"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ContainerEspPayload> CODEC = StreamCodec.ofMember(
        (value, buf) -> {
            int size = Math.min(value.positions().length, MAX_POSITIONS);
            buf.writeVarInt(size);
            for (int i = 0; i < size; i++) buf.writeLong(value.positions()[i]);
        },
        buf -> {
            int size = Math.max(0, Math.min(buf.readVarInt(), MAX_POSITIONS));
            long[] positions = new long[size];
            for (int i = 0; i < size; i++) positions[i] = buf.readLong();
            return new ContainerEspPayload(positions);
        }
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
