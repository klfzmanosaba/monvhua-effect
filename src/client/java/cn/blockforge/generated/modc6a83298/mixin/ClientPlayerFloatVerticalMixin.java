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

import cn.blockforge.generated.modc6a83298.client.FloatClientState;
import cn.blockforge.generated.modc6a83298.client.FloatMountClient;
import net.minecraft.world.entity.PlayerRideableJumping;
import net.minecraft.world.entity.player.Abilities;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 漂浮的"仅限垂直"飞行倍率（客户端，本地玩家的移动由客户端预测）。
 *
 * 原版飞行时，垂直升降就出在 ClientPlayerEntity.tickMovement 这一处：按着上升/下降键
 * 每 tick 往速度上加 flySpeed × 3。这里把这一处对 getFlySpeed() 的读取乘上当前档位
 * 倍率（服务端同步下来的 speedPercent，创造基准的百分比）——档位越高，升得越快、
 * 落得越急，横向飞行一点不变。
 *
 * 水平飞行速度走的是 getOffGroundSpeed() → flySpeed 那条线，服务端把 flySpeed 恒为
 * 原版创造值 0.05 交还，所以水平天然不受影响，这里也就不用再动别处。
 * 只有"漂浮开着"时才生效：没开技能（含纯创造飞行、旁观、其他模组给的飞行）一律原样。
 *
 * 顺带管"骑乘漂浮"（能力一开着坐在载具上，空格=载具上升）：1.21.8 的骑乘跳跃是
 * 纯客户端流程——tickMovement 拿 getJumpingMount()，非 null 才攒跳跃强度、松键才
 * 起跳发包。这里把该查询在接管期间整个拦成 null，蓄力/起跳/发包一并消失，
 * 空格专心当上升键（shift 还是原样的下车键，互不干扰）。
 */
@Mixin(net.minecraft.client.player.LocalPlayer.class)
public abstract class ClientPlayerFloatVerticalMixin {

    @Redirect(method = "aiStep",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Abilities;getFlyingSpeed()F"))
    private float hiromagic$scaleVerticalFlySpeed(Abilities abilities) {
        float base = abilities.getFlyingSpeed();
        if (!FloatClientState.isActive() || FloatClientState.speedPercent() <= 0) return base;
        return base * (FloatClientState.speedPercent() / 100.0F);
    }

    @Inject(method = "jumpableVehicle", at = @At("RETURN"), cancellable = true)
    private void hiromagic$noJumpChargeWhileFloating(CallbackInfoReturnable<PlayerRideableJumping> cir) {
        if (FloatMountClient.isActive()) cir.setReturnValue(null);
    }
}
