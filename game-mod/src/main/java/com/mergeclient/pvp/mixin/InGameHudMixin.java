package com.mergeclient.pvp.mixin;

import com.mergeclient.pvp.MergeClientPvP;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hides the vanilla effect icons while the MergeClient potion grid is shown. */
@Mixin(InGameHud.class)
public class InGameHudMixin {
    @Inject(method = "renderStatusEffectOverlay", require = 0, at = @At("HEAD"), cancellable = true)
    private void mergeclient$hideVanillaEffects(CallbackInfo ci) {
        if (MergeClientPvP.enabled("hud.potions", true)) ci.cancel();
    }

    /**
     * Shows stored food saturation directly on the vanilla hunger bar.
     * Each yellow outline represents one hunger icon (two saturation points).
     */
    @Inject(method = "renderFood", at = @At("TAIL"), require = 0)
    private void mergeclient$drawSaturationOutline(DrawContext context, PlayerEntity player, int top, int right, CallbackInfo ci) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!MergeClientPvP.enabled("hud.saturation", true) || client.player == null) return;
        float saturation = Math.max(0.0f, Math.min(20.0f,
                client.player.getHungerManager().getSaturationLevel()));
        int icons = (int) Math.ceil(saturation / 2.0f);
        int yellow = 0xFFFFD84A;
        for (int i = 0; i < icons; i++) {
            int left = right - i * 8 - 9;
            // Thin outline around the vanilla hunger icon, leaving its center visible.
            context.fill(left, top, left + 9, top + 1, yellow);
            context.fill(left, top + 8, left + 9, top + 9, yellow);
            context.fill(left, top, left + 1, top + 9, yellow);
            context.fill(left + 8, top, left + 9, top + 9, yellow);
        }
    }
}
