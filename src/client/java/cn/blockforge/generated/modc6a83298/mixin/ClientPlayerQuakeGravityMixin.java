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

import cn.blockforge.generated.modc6a83298.client.FloatQuakeState;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 能力五缓降力场的客户端预测侧（与服务端 LivingEntityQuakeGravityMixin 同一钳制）。
 *
 * 生存模式的本地玩家移动由客户端先算、服务端再校正，两边手感必须一致才不橡皮筋。
 * 标记来自 FloatQuakeForcePayload（进入/离开缓降力场时各一条）。只作用于本地玩家：
 * 别的玩家的位置本来就是服务端插值过来的，服务端那侧已经把他们钳过了。
 */
@Mixin(LivingEntity.class)
public abstract class ClientPlayerQuakeGravityMixin {

    @Inject(method = "getEffectiveGravity()D", at = @At("RETURN"), cancellable = true)
    private void hiromagic$predictSlowFallGravity(CallbackInfoReturnable<Double> cir) {
        if (!FloatQuakeState.isSlowFall()) return;
        if (!((Object) this instanceof LocalPlayer)) return;
        if (((LivingEntity) (Object) this).getDeltaMovement().y > 0.0) return;
        cir.setReturnValue(Math.min(cir.getReturnValueD(), 0.01));
    }
}
