package com.mergeclient.pvp.mixin;

import com.mergeclient.pvp.MergeClientPvP;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Overrides the vanilla glowing-outline state and color only for the last entity actually hit. */
@Mixin(Entity.class)
public abstract class HitColorMixin {
    @Inject(method = "isGlowing", at = @At("HEAD"), cancellable = true, require = 0)
    private void mergeclient$hitColorGlowing(CallbackInfoReturnable<Boolean> cir) {
        if (MergeClientPvP.isHitColorTarget((Entity) (Object) this)) cir.setReturnValue(true);
    }

    @Inject(method = "getTeamColorValue", at = @At("HEAD"), cancellable = true, require = 0)
    private void mergeclient$hitColorValue(CallbackInfoReturnable<Integer> cir) {
        if (MergeClientPvP.isHitColorTarget((Entity) (Object) this)) cir.setReturnValue(MergeClientPvP.hitColor());
    }
}
