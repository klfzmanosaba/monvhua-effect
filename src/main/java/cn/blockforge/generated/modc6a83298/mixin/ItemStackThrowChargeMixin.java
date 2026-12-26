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

import cn.blockforge.generated.modc6a83298.GeneratedMod;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 投掷蓄力的"原版外观"：
 * 蓄力开始时服务端给主手物品挂上 hiromagic:throw_charge 组件并 setCurrentHand，
 * 这个组件会随装备同步到所有客户端；渲染器读取 getUseAction()/getMaxUseTime() 时，
 * 带标记的物品就表现得像一把正在蓄力的三叉戟（抬手持握、随蓄力逐渐后拉、拉满停住），
 * 松手投出或取消时标记即刻移除，外观恢复原样。
 */
@Mixin(ItemStack.class)
public abstract class ItemStackThrowChargeMixin {

    @Inject(method = "getUseAnimation", at = @At("HEAD"), cancellable = true)
    private void hiromagic$chargedShowsTridentAction(CallbackInfoReturnable<ItemUseAnimation> cir) {
        if (isCharged()) cir.setReturnValue(ItemUseAnimation.SPEAR);
    }

    @Inject(method = "getUseDuration", at = @At("HEAD"), cancellable = true)
    private void hiromagic$chargedUseDuration(LivingEntity user, CallbackInfoReturnable<Integer> cir) {
        if (isCharged()) cir.setReturnValue(72000); // 与三叉戟一致：只有松手才结束蓄力
    }

    private boolean isCharged() {
        return Boolean.TRUE.equals(((ItemStack) (Object) this).get(GeneratedMod.THROW_CHARGE));
    }
}
