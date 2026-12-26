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
 * S2C（单人）："能力四/五力场"中缓降部分的标记。
 * 缓降不走药水效果（避免覆盖/被覆盖玩家自己的药水），服务端在
 * LivingEntity.getEffectiveGravity 里直接把下落重力钳到缓落值；本地玩家的移动是
 * 客户端预测的，所以这个标记要同步过来，由 ClientPlayerQuakeGravityMixin 消费。
 * 重力/跳跃/移速走属性修饰符，原版自带同步，不经过这条包。
 */
public record FloatQuakeForcePayload(boolean slowFall) implements CustomPacketPayload {
    public static final Type<FloatQuakeForcePayload> ID = new Type<>(ResourceLocation.fromNamespaceAndPath(GeneratedMod.MOD_ID, "quake_force"));
    public static final StreamCodec<RegistryFriendlyByteBuf, FloatQuakeForcePayload> CODEC = StreamCodec.ofMember(
        (value, buf) -> buf.writeBoolean(value.slowFall()),
        buf -> new FloatQuakeForcePayload(buf.readBoolean())
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
