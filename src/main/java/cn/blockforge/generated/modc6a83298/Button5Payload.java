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
 * 客户端上报"释放魔法键"的按下/松开边沿（通道名沿用历史叫法"侧键5"，
 * 出厂默认绑定就是鼠标侧键5，玩家可在 设置→按键绑定 里改）。
 * 怪力魔法的投掷（蓄力释放）、丟人（点按切换抱起/丢出）走这一路输入；
 * 在管理员轮盘里选过"茈"之后，这一路改由 AdminMagicSystem 接手（蓄力释放黑洞球）。
 * 服务端按玩家当前选中的技能自行分流；客户端只在我们自己的物品/空手上下文里发包。
 */
public record Button5Payload(boolean pressed) implements CustomPacketPayload {
    public static final Type<Button5Payload> ID = new Type<>(ResourceLocation.fromNamespaceAndPath(GeneratedMod.MOD_ID, "button5"));
    public static final StreamCodec<RegistryFriendlyByteBuf, Button5Payload> CODEC = StreamCodec.ofMember(
        (value, buf) -> buf.writeBoolean(value.pressed),
        buf -> new Button5Payload(buf.readBoolean())
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
