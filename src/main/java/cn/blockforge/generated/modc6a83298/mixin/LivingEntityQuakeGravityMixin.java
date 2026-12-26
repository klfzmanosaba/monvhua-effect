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

import cn.blockforge.generated.modc6a83298.FloatQuakeSystem;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 能力五"回归大地"缓降力场的服务端权威侧。
 *
 * 1.21.8 里原版"缓落"药水效果就是这条通道：LivingEntity.getEffectiveGravity 在
 * 下落段（速度 y ≤ 0）把重力 min 到 0.01——我们借用同一个钳制值，但判据换成
 * FloatQuakeSystem 的力场标记，不再占用/覆盖药水栏（摔落免伤由服务端每 tick
 * 清零 fallDistance 完成，与原版缓落在 tickMovement 里每 tick 调 onLanding 同理）。
 * 起跳段（y > 0）重力照常——和原版缓落一致：只拖下落，不拖上升。
 * 本地玩家的客户端预测由 ClientPlayerQuakeGravityMixin 按同步标记做同样的钳制，
 * 两边数值一致，不会橡皮筋。
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityQuakeGravityMixin {

    @Inject(method = "getEffectiveGravity()D", at = @At("RETURN"), cancellable = true)
    private void hiromagic$quakeSlowFallGravity(CallbackInfoReturnable<Double> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (!(self instanceof Player) || self.level().isClientSide()) return;
        if (self.getDeltaMovement().y > 0.0) return;
        if (FloatQuakeSystem.isSlowFallAffected(self)) {
            cir.setReturnValue(Math.min(cir.getReturnValueD(), 0.01));
        }
    }
}
