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

import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/**
 * S2C：幻视能力三"过往之影"的录像回放包，只发给施法者本人。
 *
 * 一个包 = 一段完整轨迹：Frames 是服务端从该玩家的帧队列里截取的一段
 * （锚定在被指中的那条脚印上，最多 {@link #MAX_FRAMES} 帧）。客户端收到后
 * 把每一帧摆成一个同时可见的半透明虚影（不再逐帧回放），持续一分钟后一起消失。
 *
 * 序列化红线（按用户要求）：
 * - 全程 PacketCodec（RegistryByteBuf），不碰 ObjectInputStream 那类重型序列化；
 * - ItemStack 一律走官方 {@link ItemStack#OPTIONAL_STREAM_CODEC}，组件/附魔/耐久原样还原；
 *   （注意：不能用 PACKET_CODEC，它是严格版，遇到空手 ItemStack.EMPTY 会直接抛
 *   EncoderException 把连接打断——"Failed to encode packet vision_ghost"就是这么来的。
 *   OPTIONAL 版把空栈写成数量 0，读回来还是 EMPTY，两手全空也照常回放。）
 * - 帧数在编解码两头都做了硬上限裁剪，恶意/异常大包撑不出内存。
 *
 * 皮肤：authlib 的 textures 属性值是 base64 JSON、签名是字符串，两样都是 String，
 * 随包带给客户端（离线玩家也能还原最近一次上线时的皮肤）；缺失时传空串，
 * 客户端会退回默认皮肤，不影响其余回放。
 *
 * 约定：Frames 为空数组 = 清场指令（施法者被沉默 / 失去标签 / 换维度时下发），
 * 客户端收到后立刻销毁眼前的虚影，不等播放结束。
 */
public record VisionGhostPayload(UUID targetUuid, String targetName,
                                 String skinValue, String skinSignature,
                                 Frame[] frames) implements CustomPacketPayload {
    /** 单次显现最多传输的帧数 = 屏幕上同时出现的虚影个数上限（锚点前后各 20 帧）。 */
    public static final int MAX_FRAMES = 40;

    /** 一帧：位置、视角、状态位掩码、两手装备。 */
    public record Frame(float x, float y, float z, float yaw, float pitch, byte mask,
                        ItemStack mainHand, ItemStack offHand) {
    }

    /** 状态位掩码：前四位保留旧协议，后面记录静态动作姿态。 */
    public static final byte MASK_SNEAK = 1;
    public static final byte MASK_SPRINT = 2;
    public static final byte MASK_AIRBORNE = 4;
    public static final byte MASK_SWING = 8;
    /** 这一帧来自移动采样；客户端用它冻结成腿部迈开的跑动姿态。 */
    public static final byte MASK_MOVING = 16;
    /** 真实处于游泳/趴行姿态；客户端按原版游泳模型横向放倒。 */
    public static final byte MASK_SWIMMING = 32;

    public static final Type<VisionGhostPayload> ID =
        new Type<>(ResourceLocation.fromNamespaceAndPath(GeneratedMod.MOD_ID, "vision_ghost"));

    /** 名字与皮肤字段写包时的长度上限（防超长脏数据打断连接）。 */
    private static final int MAX_NAME_CHARS = 64;
    private static final int MAX_SKIN_CHARS = 24000;

    /**
     * 夹长度 + 去掉孤立代理项。
     * 后者很关键：改名模组若给出半个代理对，UTF-8 编码会直接抛异常，
     * 而自定义包编码失败 = 服务端把玩家踢下线 = 所有魔法键看起来"全哑了"。
     */
    private static String clamp(String value, int max) {
        if (value == null || value.isEmpty()) return "";
        String s = value.length() <= max ? value : value.substring(0, max);
        boolean bad = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (Character.isHighSurrogate(c)) {
                if (i + 1 < s.length() && Character.isLowSurrogate(s.charAt(i + 1))) i++;
                else { bad = true; break; }
            } else if (Character.isLowSurrogate(c)) {
                bad = true;
                break;
            }
        }
        if (!bad) return s;
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (Character.isHighSurrogate(c) && i + 1 < s.length() && Character.isLowSurrogate(s.charAt(i + 1))) {
                sb.append(c).append(s.charAt(++i));
            } else if (!Character.isSurrogate(c)) {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    /** 空帧 = 清场指令的现成实例。 */
    public static VisionGhostPayload clear() {
        return new VisionGhostPayload(new UUID(0L, 0L), "", "", "", new Frame[0]);
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, VisionGhostPayload> CODEC = StreamCodec.ofMember(
        (value, buf) -> {
            buf.writeUUID(value.targetUuid());
            // 字符串一律夹长度上限：改名模组给超长名字、或档案里塞了超大 skinValue 时，
            // 写包不会撑爆协议（一旦编码抛异常会直接断线，表现就是"按什么都没反应"）。
            buf.writeUtf(clamp(value.targetName(), MAX_NAME_CHARS));
            buf.writeUtf(clamp(value.skinValue(), MAX_SKIN_CHARS));
            buf.writeUtf(clamp(value.skinSignature(), MAX_SKIN_CHARS));
            int count = Math.min(value.frames().length, MAX_FRAMES);
            buf.writeVarInt(count);
            for (int i = 0; i < count; i++) {
                Frame f = value.frames()[i];
                buf.writeFloat(f.x());
                buf.writeFloat(f.y());
                buf.writeFloat(f.z());
                buf.writeFloat(f.yaw());
                buf.writeFloat(f.pitch());
                buf.writeByte(f.mask());
                ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, f.mainHand());
                ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, f.offHand());
            }
        },
        buf -> {
            UUID uuid = buf.readUUID();
            String name = buf.readUtf();
            String skin = buf.readUtf();
            String sig = buf.readUtf();
            // 读头也夹一次上限：对端乱发也不会分配出超长数组
            int count = Math.max(0, Math.min(buf.readVarInt(), MAX_FRAMES));
            Frame[] frames = new Frame[count];
            for (int i = 0; i < count; i++) {
                float x = buf.readFloat();
                float y = buf.readFloat();
                float z = buf.readFloat();
                float yaw = buf.readFloat();
                float pitch = buf.readFloat();
                byte mask = buf.readByte();
                ItemStack main = ItemStack.OPTIONAL_STREAM_CODEC.decode(buf);
                ItemStack off = ItemStack.OPTIONAL_STREAM_CODEC.decode(buf);
                frames[i] = new Frame(x, y, z, yaw, pitch, mask, main, off);
            }
            return new VisionGhostPayload(uuid, name, skin, sig, frames);
        }
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
