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
 * 投掷蓄力姿态的 S2C 权威信号（只发给蓄力者本人）：
 * start=true → 客户端给主手物品挂上蓄力标记并进入"使用物品"状态（原版三叉戟拉长蓄力外观）；
 * start=false → 撤标记、收起姿态。
 * 组件本身也随装备/槽位包同步（别的玩家看得到架势），这条包是给"自己看自己"
 * 的第一人称视图兜底的：不依赖背包同步时序，按下侧键的下一个 tick 就能起势。
 */
public record ThrowPosePayload(boolean start) implements CustomPacketPayload {
    public static final Type<ThrowPosePayload> ID = new Type<>(ResourceLocation.fromNamespaceAndPath(GeneratedMod.MOD_ID, "throw_pose"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ThrowPosePayload> CODEC = StreamCodec.ofMember(
        (value, buf) -> buf.writeBoolean(value.start),
        buf -> new ThrowPosePayload(buf.readBoolean())
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
