package com.mergeclient.pvp.mixin;

import com.mergeclient.pvp.MergeClientPvP;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.Mouse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Mouse.class)
public class MouseMixin {
    /** While the zoom key is held, the scroll wheel changes the zoom level instead of the hotbar slot. */
    @Inject(method = "onMouseScroll", at = @At("HEAD"), cancellable = true, require = 0)
    private void mergeclient$zoomScroll(long window, double horizontal, double vertical, CallbackInfo ci) {
        if (MergeClientPvP.onZoomScroll(vertical)) ci.cancel();
    }
}
