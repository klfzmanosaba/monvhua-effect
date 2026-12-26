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

import cn.blockforge.generated.modc6a83298.FloatSystem;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 被沉默的漂浮玩家的摔落伤害封顶（4 颗心）。
 *
 * 沉默会让"缓降"被动整体失效（见 EntityFloatFallMixin / FloatSystem），摔落结算完全
 * 回归原版——问题是：有人从高空误飞进禁行方块的沉默范围，飞行当场被收回，按原版
 * 结算能从几百格直接摔死。这里在 1.21.8 的摔落伤害计算点
 * （LivingEntity.computeFallDamage：floor((摔落距离 + ε − 安全距离) × 倍率)，
 * 跳跃/缓落等减伤在返回前都已算完，PlayerEntity 没有重写它）的返回值上补一刀：
 * 带 Float + Silenced 的玩家，摔落伤害最多 SILENCED_FALL_DAMAGE（8 点 = 4 颗心）。
 * 只压上限、不改别的伤害来源；沉默一解除，被动恢复后这里自然不再触发。
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityFloatFallCapMixin {

    @Inject(method = "calculateFallDamage(DF)I", at = @At("RETURN"), cancellable = true)
    private void hiromagic$capSilencedFall(double fallDistance, float damageMultiplier,
                                           CallbackInfoReturnable<Integer> cir) {
        if (cir.getReturnValueI() <= FloatSystem.SILENCED_FALL_DAMAGE) return;
        if ((Object) this instanceof ServerPlayer player
            && player.getTags().contains(FloatSystem.FLOAT_TAG)
            && player.getTags().contains(FloatSystem.SILENCED_TAG)) {
            cir.setReturnValue(FloatSystem.SILENCED_FALL_DAMAGE);
        }
    }
}
