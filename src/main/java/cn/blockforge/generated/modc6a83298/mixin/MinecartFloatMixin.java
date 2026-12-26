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

package cn.blockforge.generated.modc6a83298.mixin;

import cn.blockforge.generated.modc6a83298.FloatMount;
import cn.blockforge.generated.modc6a83298.FloatSystem;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.entity.vehicle.MinecartBehavior;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 骑乘矿车的"漂浮接管"（服务端侧，见 FloatMount）：
 * 1.21.8 的矿车物理整个住在 MinecartController.tick 里，而且只有服务端会走到
 * 物理段——客户端那一趟只做位置插值。所以"魔法矿车"要在服务端做：
 * 驾驶位上是开着能力一的玩家时，跳过原版控制器（不吃重力、不贴铁轨、
 * 不触发动力轨/探测轨），直接按档位钉死垂直速度自己积分一步位移。
 *
 * 效果：轨道上停着的矿车也能原地拔起（脱轨起飞）；松空格就约 2.8 格/秒
 * 匀速往下飘，落到轨道/地面照常停住；魔法一收，原版控制器接管回去。
 *
 * 水平方向保留原有惯性、每 tick 轻微收速（0.98，接近原版矿车摩擦）——
 * 接管期间不再响应油门/刹车，"气球矿车"只受魔法的垂直力。
 */
@Mixin(AbstractMinecart.class)
public abstract class MinecartFloatMixin {

    @Redirect(method = "tick",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/vehicle/MinecartBehavior;tick()V"))
    private void hiromagic$mountFloat(MinecartBehavior controller) {
        AbstractMinecart cart = (AbstractMinecart)(Object)this;
        if (cart.level().isClientSide()) {
            controller.tick(); // 客户端照常插值，物理交给服务端
            return;
        }
        LivingEntity driver = cart.getControllingPassenger();
        if (!(driver instanceof ServerPlayer player) || !FloatSystem.isMountFloatActive(player)) {
            controller.tick(); // 没开魔法/没坐驾驶位：原版矿车
            return;
        }
        boolean ascend = player.getLastClientInput().jump();
        if (!FloatMount.controls(cart, ascend)) {
            controller.tick(); // 没按空格且车还老实地停在轨上/地面/水面：原版矿车照常
            return;
        }
        Vec3 v = cart.getDeltaMovement();
        cart.setDeltaMovement(v.x * 0.98,
            FloatMount.verticalSpeed(FloatSystem.mountSpeedPercent(player), ascend),
            v.z * 0.98);
        cart.move(MoverType.SELF, cart.getDeltaMovement());
        cart.fallDistance = 0.0F;
    }
}
