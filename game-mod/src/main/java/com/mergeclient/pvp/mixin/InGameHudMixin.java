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

    /** Adds a small saturation meter inside each vanilla hunger icon, after the vanilla bar is drawn. */
    @Inject(method = "renderFood", at = @At("TAIL"), require = 0)
    private void mergeclient$drawSaturationOverlay(DrawContext context, PlayerEntity player, int top, int right, CallbackInfo ci) {
        if (!MergeClientPvP.enabled("hud.saturation", true)) return;
        float saturation = Math.max(0.0f, Math.min(20.0f, player.getHungerManager().getSaturationLevel()));
        for (int i = 0; i < 10; i++) {
            float iconSaturation = Math.max(0.0f, Math.min(2.0f, saturation - i * 2.0f));
            int meterWidth = (int) Math.ceil(iconSaturation * 2.0f);
            if (meterWidth == 0) continue;
            int left = right - i * 8 - 9;
            context.fill(left + 2, top + 6, left + 2 + meterWidth, top + 8, 0xFFFFD84A);
        }
    }
}
