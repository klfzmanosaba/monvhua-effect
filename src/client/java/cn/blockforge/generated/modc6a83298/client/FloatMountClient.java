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

package cn.blockforge.generated.modc6a83298.client;

import cn.blockforge.generated.modc6a83298.FloatMount;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.AbstractMinecart;

/**
 * 能力一"漂浮"的骑乘接管（客户端侧）：马、骆驼、船这类载具的位移物理在客户端
 * 权威（见 FloatMount 的注释），所以这里每 tick 直接把本地玩家正掌控的载具
 * 垂直速度钉到目标值——按着空格上升，松开就匀速缓降。
 *
 * 矿车不在这里管：它的物理是服务端算的（客户端只做插值跟跑），服务端那份见
 * MinecartFloatMixin。
 *
 * 同时这里给 mixin 提供一个开关查询：骑乘接管生效时把 ClientPlayerEntity
 * 的 getJumpingMount 拦成 null——骑乘跳跃（蓄力、起跳、发包）整个不再发生，
 * 空格专心当上升键，也不会和"shift 下车"抢任何键。
 */
public final class FloatMountClient {

    private FloatMountClient() {
    }

    /** 本地此刻是否处于"骑乘漂浮"：漂浮开着、没耗尽、正掌控着一个（非矿车）载具。 */
    public static boolean isActive() {
        return modeVehicle(Minecraft.getInstance()) != null;
    }

    /** 生效时返回被接管的载具，否则 null。 */
    private static Entity modeVehicle(Minecraft client) {
        if (client == null || client.player == null || client.level == null) return null;
        if (!FloatClientState.isActive() || FloatClientState.isDepleted()) return null;
        Entity vehicle = client.player.getControlledVehicle();
        if (vehicle == null || vehicle instanceof AbstractMinecart) return null;
        return FloatMount.isSteerable(vehicle) ? vehicle : null;
    }

    /** 每客户端 tick（世界 tick 之后）推进一次：读空格、钉载具垂直速度。 */
    public static void tick(Minecraft client) {
        Entity vehicle = modeVehicle(client);
        if (vehicle == null) return;
        boolean ascend = client.player.input.keyPresses.jump();
        // 没按空格且载具老实停着（地面/水面/轨上）→ 完全不碰，正常骑乘不受干扰
        if (!FloatMount.controls(vehicle, ascend)) return;
        FloatMount.applyVertical(vehicle,
            FloatMount.verticalSpeed(FloatClientState.speedPercent(), ascend));
        // 表演期间别给载具记坠落距离（摔落判定、马猝死都免了）
        vehicle.fallDistance = 0.0F;
    }
}
