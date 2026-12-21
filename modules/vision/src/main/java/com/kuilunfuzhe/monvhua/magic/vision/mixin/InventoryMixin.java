/*
 * Copyright (c) 2026 Momoi. Proprietary - Internal Use Only.
 * 内部私有，严禁任何形式使用（包括游玩、复制、分发）。
 */
package com.kuilunfuzhe.monvhua.magic.vision.mixin;

import com.kuilunfuzhe.monvhua.magic.vision.tracking.ItemTrackingComponent;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SimpleContainer.class)
abstract class InventoryMixin {
    // Reached only for a positive transfer. The source has not been shrunk yet.
    @Inject(method = "moveItemsBetweenStacks", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;grow(I)V"))
    private void visionOptimize$onMerge(ItemStack source, ItemStack target, CallbackInfo ci) {
        ItemTrackingComponent.INSTANCE.merge(source, target);
    }
}
