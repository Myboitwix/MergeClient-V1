package com.mergeclient.pvp.mixin;

import com.mergeclient.pvp.MergeClientPvP;
import com.mergeclient.pvp.PostFx;
import net.minecraft.client.render.GameRenderer;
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

    /**
     * Smooth zoom. The return type is handled generically (Float or Double) so the hook does not depend on
     * whether the mapped getFov returns float or double.
     */
    @Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
    private void mergeclient$zoomFov(CallbackInfoReturnable<Object> cir) {
        Object value = cir.getReturnValue();
        if (value instanceof Float f) {
            cir.setReturnValue(MergeClientPvP.applyZoom(f));
        } else if (value instanceof Double d) {
            cir.setReturnValue((double) MergeClientPvP.applyZoom(d.floatValue()));
        }
    }

    /** Optional: the held item is not drawn while zoomed, so it is not blown up by the narrow FOV. */
    @Inject(method = "renderHand", at = @At("HEAD"), cancellable = true, require = 0)
    private void mergeclient$hideHandWhileZooming(CallbackInfo ci) {
        if (MergeClientPvP.zoomActive() && MergeClientPvP.enabled("zoom.hide_hand", true)) ci.cancel();
    }

    /** Motion blur and saturation run after the world and hand are drawn, before the HUD. */
    @Inject(method = "renderWorld", require = 0, at = @At("TAIL"))
    private void mergeclient$postEffects(CallbackInfo ci) {
        PostFx.apply();
    }
}
