package com.kuilunfuzhe.monvhua.mixin.compat;

import com.kuilunfuzhe.monvhua.features.vowfx.VowFxClient;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "net.mcreator.manosaba.ManosabaModClient", remap = false)
public abstract class ManosabaVowFxMixin {
    @Inject(method = "lambda$onInitializeClient$17", at = @At(value = "FIELD",
            target = "Lnet/mcreator/manosaba/ManosabaModClient;VOW_VIGNETTE:Lnet/minecraft/class_2960;",
            opcode = Opcodes.GETSTATIC), cancellable = true, require = 0, remap = false)
    private static void monvhua$hideVowVignette(CallbackInfo ci) {
        if (!VowFxClient.isEnabled()) ci.cancel();
    }
}
