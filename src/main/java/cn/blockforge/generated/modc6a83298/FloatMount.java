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

import net.minecraft.world.entity.Entity;

/**
 * 能力一"漂浮"的骑乘版数值：玩家坐在载具上（矿车、骆驼、马这一类）开着漂浮时，
 * 升不升、降多快全在这里算，客户端与服务端共用同一套数，免得两边各飞各的。
 *
 * 效果总览：能力一开着 + 坐在载具驾驶位上——
 *   按空格：载具上升（速度跟能量档位，同垂直飞行倍率）；
 *   松空格：悬在半空的载具约 2.8 格/秒匀速缓降（不占 shift，shift 照常下车）；
 *   没按空格且载具停在地面/水面/轨道上时，魔法完全不碰，正常骑乘零干扰；
 *   载具上坐的其他乘客（包括别的玩家）由原版骑乘系统自动一并带飞。
 *
 * 谁算物理（1.21.8 原版实测行为）：
 *   活体载具（马、骆驼、驴、骡、猪、羊驼）的物理在客户端算——原版
 *   LivingEntity.travelControlled 只在"权威侧"（骑着它的时候就是客户端）调
 *   travel；服务端那一趟只把速度清零、然后收客户端的 VehicleMoveC2SPacket。
 *   所以这类走 FloatMountClient（客户端每 tick 改写载具速度）。
 *   矿车的物理在服务端算——MinecartController.tick 开头就判"不是 ServerWorld
 *   只走插值"，客户端从不积分。所以矿车走服务端（MinecartFloatMixin 接管）。
 *
 * 输入（不新增任何网络协议）：
 *   空格键状态服务端本来就知道——原版客户端每个 tick 把按键状态装进
 *   PlayerInputC2SPacket（ClientPlayerEntity.tick 里 input.playerInput 一变
 *   就发），服务端落在 ServerPlayerEntity.getPlayerInput()。
 *   马的跳跃蓄力是纯客户端量（ClientPlayerEntity 里的 mountJumpStrength +
 *   getJumpingMount），模式开启时直接把 getJumpingMount 拦成 null，
 *   空格就不再触发骑乘跳跃，专心当"上升键"用。
 *
 * 载人：载具升起来，坐在上面的乘客由原版 updatePassengerPosition 自动跟着走，
 *   "载具上有人则一并带飞"不用额外写代码——包括没有 Floating 标签的其他玩家。
 */
public final class FloatMount {
    /** 上升速度（格/tick，100% 档）：和"能力一"垂直飞行的手感对齐，按档位线性缩放。 */
    public static final double ASCEND_PER_TICK = 0.28;
    /** 不按空格时的缓降速度（格/tick）：约 2.8 格/秒，明显慢过自由落体，且不跟档位走——"慢慢落地"的手感要稳。 */
    public static final double SINK_PER_TICK = 0.14;
    /** 上升倍率下限：最低档（10%）也不至于升不动。 */
    private static final double MIN_MULT = 0.3;

    private FloatMount() {
    }

    /**
     * 本 tick 载具垂直方向该走多快（正值上升、负值缓降）。
     *
     * @param speedPercent 漂浮的垂直速度档位（服务端 FloatSystem.speedPercent 同步下来的那份）
     * @param ascend       这一 tick 有没有按着空格
     */
    public static double verticalSpeed(int speedPercent, boolean ascend) {
        if (ascend) {
            return ASCEND_PER_TICK * Math.max(MIN_MULT, speedPercent / 100.0);
        }
        return -SINK_PER_TICK;
    }

    /**
     * 只钉垂直那一份、保留水平惯性：WASD/轨道/划船照常，魔法不抢方向盘。
     */
    public static void applyVertical(Entity vehicle, double vy) {
        var v = vehicle.getDeltaMovement();
        vehicle.setDeltaMovement(v.x, vy, v.z);
    }

    /**
     * 本 tick 该不该接管这个载具的垂直速度。
     *   按着空格 → 接管，上升；
     *   没按空格 → 只有载具"悬在半空"（离地、没泡在水里/岩浆里、没挂在轨上）
     *             才接管缓降；停在地面/水面上的载具不碰——不然开着漂浮正常
     *             走路骑马路会陷地、划船会潜水。落回地面/重新挂上轨的那一
     *             tick 起自动交还原版物理。
     */
    public static boolean controls(Entity vehicle, boolean ascend) {
        if (ascend) return true;
        if (vehicle.onGround() || vehicle.isInWater() || vehicle.isInLava()) return false;
        return !(vehicle instanceof net.minecraft.world.entity.vehicle.AbstractMinecart cart
            && cart.isOnRails());
    }

    /**
     * "能力一骑乘接管"认不认这个载具：原版能当坐骑/座驾驾驶的三类——
     * AbstractHorse（马、骆驼、驴、骡、斑马）、AbstractMinecart（各款矿车）、
     * BoatEntity（各类船）。别的实体（钓鱼钩、恶魂之类）不接管。
     */
    public static boolean isSteerable(Entity vehicle) {
        return vehicle instanceof net.minecraft.world.entity.animal.horse.AbstractHorse
            || vehicle instanceof net.minecraft.world.entity.vehicle.AbstractMinecart
            || vehicle instanceof net.minecraft.world.entity.vehicle.Boat;
    }
}
