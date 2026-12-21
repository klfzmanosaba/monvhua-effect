/*
 * Copyright (c) 2026 Momoi. Proprietary - Internal Use Only.
 * 内部私有，严禁任何形式使用（包括游玩、复制、分发）。
 */
package com.kuilunfuzhe.monvhua.magic.vision.mixin;

import com.kuilunfuzhe.monvhua.magic.vision.tracking.ItemTrackingComponent;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Inventory.class)
abstract class PlayerInventoryMixin {
    @Inject(method = "addResource(ILnet/minecraft/world/item/ItemStack;)I",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;grow(I)V"))
    private void visionOptimize$onPickup(int slot, ItemStack source, CallbackInfoReturnable<Integer> cir) {
        var inventory = (Inventory) (Object) this;
        ItemTrackingComponent.INSTANCE.merge(source, inventory.getItem(slot));
    }
}
