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

import cn.blockforge.generated.modc6a83298.LiquidControlSystem;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 液体操控·避水术的"免疫施加"：开着避水术的玩家，潮湿（paoku 联动）与
 * 染血（本模组）任何途径都挂不上身（服务端判定；只拦这两类，别的效果原样）。
 *
 * 旧版还在这里用 ambient + 图标指纹给亡灵强开原版再生，声称只放行治愈魔法的
 * 效果；但信标再生同样 ambient=true、showIcon=true，等于篡改了全服亡灵免疫
 * 再生的原版规则。现已移除该特例：亡灵仍由治愈魔法的直接抬血兜底，原版再生
 * 药水/信标等途径恢复遵守 ignores_poison_and_regen。
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityStatusEffectMixin {
    @Inject(method = "canBeAffected", at = @At("HEAD"), cancellable = true)
    private void hiromagic$blockAvoidWaterEffects(MobEffectInstance effect, CallbackInfoReturnable<Boolean> cir) {
        //noinspection ConstantConditions - mixin 目标实例恒为 LivingEntity
        LivingEntity self = (LivingEntity) (Object) this;
        if (LiquidControlSystem.blocksEffect(self, effect.getEffect())) {
            cir.setReturnValue(false);
        }
    }
}
