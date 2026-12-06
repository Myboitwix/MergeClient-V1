package com.mergeclient.pvp.mixin;

import com.mergeclient.pvp.MergeClientPvP;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.Mouse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Mouse.class)
public class MouseMixin {
    @Unique private static boolean mergeclient$leftWasDown;
    @Unique private static boolean mergeclient$rightWasDown;

    /**
     * Count rising edges from the key bindings rather than mirroring Mouse.onMouseButton's
     * parameters. Minecraft changed that method's parameter list in later 1.21 releases;
     * a CallbackInfo-only injector stays binary-signature agnostic across the 1.21 line.
     */
    @Inject(method = "onMouseButton", at = @At("TAIL"), require = 0)
    private void mergeclient$countClicks(CallbackInfo ci) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.options == null) {
            mergeclient$leftWasDown = false;
            mergeclient$rightWasDown = false;
            return;
        }
        boolean leftDown = client.options.attackKey.isPressed();
        boolean rightDown = client.options.useKey.isPressed();
        if (leftDown && !mergeclient$leftWasDown) MergeClientPvP.recordClick(0);
        if (rightDown && !mergeclient$rightWasDown) MergeClientPvP.recordClick(1);
        mergeclient$leftWasDown = leftDown;
        mergeclient$rightWasDown = rightDown;
    }

    /** While the zoom key is held, the scroll wheel changes the zoom level instead of the hotbar slot. */
    @Inject(method = "onMouseScroll", at = @At("HEAD"), cancellable = true, require = 0)
    private void mergeclient$zoomScroll(long window, double horizontal, double vertical, CallbackInfo ci) {
        if (MergeClientPvP.onZoomScroll(vertical)) ci.cancel();
    }
}
