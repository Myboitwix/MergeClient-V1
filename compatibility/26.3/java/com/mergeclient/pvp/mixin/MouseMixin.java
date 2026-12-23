package com.mergeclient.pvp.mixin;

import com.mergeclient.pvp.MergeClientPvP;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
public class MouseMixin {
    private static final int BUTTON_PRESS = 1;
    private static final int LEFT_BUTTON = 0;
    private static final int RIGHT_BUTTON = 1;

    @Inject(method = "onButton", at = @At("HEAD"), require = 1)
    private void mergeclient$trackMouseClicks(long window, MouseButtonInfo input, int action, CallbackInfo ci) {
        if (action != BUTTON_PRESS) return;
        if (input.button() == LEFT_BUTTON) MergeClientPvP.recordClick(0);
        else if (input.button() == RIGHT_BUTTON) MergeClientPvP.recordClick(1);
    }

    /** While the zoom key is held, the scroll wheel changes the zoom level instead of the hotbar slot. */
    @Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
    private void mergeclient$zoomScroll(long window, double horizontal, double vertical, CallbackInfo ci) {
        if (MergeClientPvP.onZoomScroll(vertical)) ci.cancel();
    }
}
