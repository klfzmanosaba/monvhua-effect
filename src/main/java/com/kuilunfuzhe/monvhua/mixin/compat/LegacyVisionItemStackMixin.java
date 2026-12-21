package com.kuilunfuzhe.monvhua.mixin.compat;

import com.kuilunfuzhe.monvhua.compat.LegacyVisionTracking;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Cover stack decoding (including nested contents) and commands applying a separate patch. */
@Mixin(ItemStack.class)
abstract class LegacyVisionItemStackMixin {
    @ModifyArg(method = "<init>(Lnet/minecraft/core/Holder;ILnet/minecraft/core/component/DataComponentPatch;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/core/component/PatchedDataComponentMap;fromPatch("
                    + "Lnet/minecraft/core/component/DataComponentMap;Lnet/minecraft/core/component/DataComponentPatch;)"
                    + "Lnet/minecraft/core/component/PatchedDataComponentMap;"), index = 1)
    private static DataComponentPatch monvhua$cleanStoredStack(DataComponentPatch patch) {
        return LegacyVisionTracking.withoutRetiredId(patch);
    }

    @ModifyArg(method = {
            "applyComponents(Lnet/minecraft/core/component/DataComponentPatch;)V",
            "applyComponentsAndValidate(Lnet/minecraft/core/component/DataComponentPatch;)V"
    }, at = @At(value = "INVOKE", target = "Lnet/minecraft/core/component/PatchedDataComponentMap;"
            + "applyPatch(Lnet/minecraft/core/component/DataComponentPatch;)V"), index = 0, require = 2)
    private DataComponentPatch monvhua$cleanAppliedComponents(DataComponentPatch patch) {
        return LegacyVisionTracking.withoutRetiredId(patch);
    }
}
