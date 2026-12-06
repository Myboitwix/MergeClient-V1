package com.mergeclient.pvp.mixin;

import com.mergeclient.pvp.MergeClientPvP;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Freelook: mouse movement turns the camera instead of the player. */
@Mixin(Entity.class)
public class EntityLookMixin {
    @Inject(method = "turn", at = @At("HEAD"), cancellable = true)
    private void mergeclient$freelook(double dx, double dy, CallbackInfo ci) {
        if (MergeClientPvP.freelookTurn(this, dx, dy)) ci.cancel();
    }
}
