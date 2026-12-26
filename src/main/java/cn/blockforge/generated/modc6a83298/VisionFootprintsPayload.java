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
 * S2C：遗痕扫描成功时显现的脚印坐标，一次扫描一个包、只发给施法者本人
 * （所以只有魔法拥有者看得见，别人包括脚印主人都一无所知）。
 * xyz 为三元组扁平数组：[x0,y0,z0, x1,y1,z1, ...]，float 精度对"脚印"完全够用。
 * ageSeconds 与点一一对应：这条脚印"留下多久了"（秒），客户端据此染色——
 * 越新的脚印颜色越浅（近白），越老的脚印颜色越深（近黑），整体黑灰调。
 * 约定：xyz 为空数组 = 清场指令（被沉默、失去标签或换维度时下发），
 * 客户端收到后立刻抹掉眼前所有显形的脚印粒子。
 */
public record VisionFootprintsPayload(float[] xyz, float[] ageSeconds) implements CustomPacketPayload {
    /** 单包上限，和 VisionSystem 的每次显现上限一致。 */
    private static final int MAX_POINTS = 512;

    public static final Type<VisionFootprintsPayload> ID =
        new Type<>(ResourceLocation.fromNamespaceAndPath(GeneratedMod.MOD_ID, "vision_footprints"));
    public static final StreamCodec<RegistryFriendlyByteBuf, VisionFootprintsPayload> CODEC = StreamCodec.ofMember(
        (value, buf) -> {
            int count = Math.min(value.xyz().length, MAX_POINTS * 3) / 3;
            buf.writeVarInt(count);
            for (int i = 0; i < count * 3; i++) buf.writeFloat(value.xyz()[i]);
            for (int i = 0; i < count; i++) {
                buf.writeFloat(i < value.ageSeconds().length ? value.ageSeconds()[i] : 0f);
            }
        },
        buf -> {
            int points = Math.max(0, Math.min(buf.readVarInt(), MAX_POINTS));
            float[] xyz = new float[points * 3];
            for (int i = 0; i < xyz.length; i++) xyz[i] = buf.readFloat();
            float[] ages = new float[points];
            for (int i = 0; i < points; i++) ages[i] = buf.readFloat();
            return new VisionFootprintsPayload(xyz, ages);
        }
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
