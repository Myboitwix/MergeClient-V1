package com.mergeclient.pvp.mixin;

import com.mergeclient.pvp.MergeClientPvP;
import net.minecraft.client.option.SimpleOption;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Full bright: reports a very high gamma while the light map is built. The saved setting is never changed. */
@Mixin(SimpleOption.class)
public class SimpleOptionMixin {
    @Inject(method = "getValue", require = 0, at = @At("HEAD"), cancellable = true)
    private void mergeclient$fullbright(CallbackInfoReturnable<Object> cir) {
        if (MergeClientPvP.overridesGamma(this)) cir.setReturnValue(Double.valueOf(16.0));
    }
}
