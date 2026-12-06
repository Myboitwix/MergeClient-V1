package com.mergeclient.pvp.mixin;

import com.mergeclient.pvp.MergeClientPvP;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
public class MouseMixin {
    /** While the zoom key is held, the scroll wheel changes the zoom level instead of the hotbar slot. */
    @Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
    private void mergeclient$zoomScroll(long window, double horizontal, double vertical, CallbackInfo ci) {
        if (MergeClientPvP.onZoomScroll(vertical)) ci.cancel();
    }
}
