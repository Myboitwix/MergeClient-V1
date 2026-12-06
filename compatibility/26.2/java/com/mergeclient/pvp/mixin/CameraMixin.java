package com.mergeclient.pvp.mixin;

import com.mergeclient.pvp.MergeClientPvP;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow protected abstract void setRotation(float yaw, float pitch);

    @Inject(method = "update", at = @At("TAIL"))
    private void mergeclient$freelook(DeltaTracker tracker, CallbackInfo ci) {
        if (MergeClientPvP.freelookActive()) setRotation(MergeClientPvP.freelookYaw(), MergeClientPvP.freelookPitch());
    }

    @Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
    private void mergeclient$zoomFov(CallbackInfoReturnable<Float> cir) {
        cir.setReturnValue(MergeClientPvP.applyZoom(cir.getReturnValue()));
    }
}
