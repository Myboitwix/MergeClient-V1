package com.mergeclient.pvp.mixin;

import com.mergeclient.pvp.MergeClientPvP;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
public class GameRendererMixin {
    /** Marks the start of a rendered frame so the first FOV query of the frame can be remembered. */
    @Inject(method = "render", at = @At("HEAD"))
    private void mergeclient$beginFrame(CallbackInfo ci) {
        MergeClientPvP.beginFrame();
    }

    /** Optional: the held item is not drawn while zoomed, so it is not blown up by the narrow FOV. */
    @Inject(method = "renderItemInHand", at = @At("HEAD"), cancellable = true)
    private void mergeclient$hideHandWhileZooming(CallbackInfo ci) {
        if (MergeClientPvP.zoomActive() && MergeClientPvP.enabled("zoom.hide_hand", true)) ci.cancel();
    }
}
