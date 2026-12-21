/*
 * Copyright (c) 2026 Momoi. Proprietary - Internal Use Only.
 * 内部私有，严禁任何形式使用（包括游玩、复制、分发）。
 */
package com.kuilunfuzhe.monvhua.magic.vision.mixin;

import com.kuilunfuzhe.monvhua.magic.vision.tracking.ItemTrackingComponent;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ItemStack.class)
abstract class ItemStackMixin {
    @Inject(method = "isSameItemSameComponents", at = @At("RETURN"), cancellable = true)
    private static void visionOptimize$compare(ItemStack first, ItemStack second, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValue() && ItemTrackingComponent.INSTANCE.matchesIgnoringId(first, second)) {
            cir.setReturnValue(true);
        }
    }
}
