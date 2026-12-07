package com.mergeclient.pvp.mixin;

import com.mergeclient.pvp.MergeClientPvP;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.DeltaTracker;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hides the vanilla effect icons while the MergeClient potion grid is shown. */
@Mixin(Gui.class)
public class InGameHudMixin {
    @Inject(method = "extractEffects", at = @At("HEAD"), cancellable = true)
    private void mergeclient$hideVanillaEffects(GuiGraphicsExtractor context, DeltaTracker deltaTracker, CallbackInfo ci) {
        if (MergeClientPvP.enabled("hud.potions", true)) ci.cancel();
    }

    /** Adds a small saturation meter inside each vanilla hunger icon, after the vanilla bar is drawn. */
    @Inject(method = "extractFood", at = @At("TAIL"))
    private void mergeclient$drawSaturationOverlay(GuiGraphicsExtractor context, Player player, int top, int right, CallbackInfo ci) {
        if (!MergeClientPvP.enabled("hud.saturation", true)) return;
        float saturation = Math.max(0.0f, Math.min(20.0f, player.getFoodData().getSaturationLevel()));
        for (int i = 0; i < 10; i++) {
            float iconSaturation = Math.max(0.0f, Math.min(2.0f, saturation - i * 2.0f));
            int meterWidth = (int) Math.ceil(iconSaturation * 2.0f);
            if (meterWidth == 0) continue;
            int left = right - i * 8 - 9;
            context.fill(left + 2, top + 6, left + 2 + meterWidth, top + 8, 0xFFFFD84A);
        }
    }
}
