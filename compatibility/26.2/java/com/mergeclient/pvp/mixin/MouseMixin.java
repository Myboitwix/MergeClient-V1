package com.mergeclient.pvp.mixin;

import com.mergeclient.pvp.MergeClientPvP;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
public class MouseMixin {
    @Inject(method = "onButton", at = @At("HEAD"), require = 1)
    private void mergeclient$trackMouseClicks(long window, MouseButtonInfo input, int action, CallbackInfo ci) {
        if (action != GLFW.GLFW_PRESS) return;
        if (input.button() == GLFW.GLFW_MOUSE_BUTTON_1) MergeClientPvP.recordClick(0);
        else if (input.button() == GLFW.GLFW_MOUSE_BUTTON_2) MergeClientPvP.recordClick(1);
    }

    /** While the zoom key is held, the scroll wheel changes the zoom level instead of the hotbar slot. */
    @Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
    private void mergeclient$zoomScroll(long window, double horizontal, double vertical, CallbackInfo ci) {
        if (MergeClientPvP.onZoomScroll(vertical)) ci.cancel();
    }
}
