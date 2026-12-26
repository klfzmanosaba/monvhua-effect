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

/** S2C：快速破拆的方块黑名单全量列表（登录后、以及每次编辑后广播）。 */
public record BlacklistListPayload(List<String> blockIds) implements CustomPacketPayload {
    public static final Type<BlacklistListPayload> ID = new Type<>(ResourceLocation.fromNamespaceAndPath(GeneratedMod.MOD_ID, "blacklist_list"));
    public static final StreamCodec<RegistryFriendlyByteBuf, BlacklistListPayload> CODEC = StreamCodec.ofMember(
        (value, buf) -> {
            buf.writeVarInt(value.blockIds().size());
            for (String id : value.blockIds()) buf.writeUtf(id);
        },
        buf -> {
            int size = buf.readVarInt();
            List<String> ids = new ArrayList<>(Math.max(0, Math.min(size, 256)));
            for (int i = 0; i < size; i++) ids.add(buf.readUtf());
            return new BlacklistListPayload(ids);
        }
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
