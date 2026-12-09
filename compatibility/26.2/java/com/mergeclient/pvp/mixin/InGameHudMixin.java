package com.mergeclient.pvp.mixin;

import com.mergeclient.pvp.MergeClientPvP;
import com.mergeclient.pvp.SaturationMeter;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.DeltaTracker;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hides the vanilla effect icons while the MergeClient potion grid is shown. */
@Mixin(Hud.class)
public class InGameHudMixin {
    private static boolean mergeclient$saturationInjectionReported;

    @Inject(method = "extractEffects", at = @At("HEAD"), cancellable = true)
    private void mergeclient$hideVanillaEffects(GuiGraphicsExtractor context, DeltaTracker deltaTracker, CallbackInfo ci) {
        if (MergeClientPvP.enabled("hud.potions", true)) ci.cancel();
    }

    /** Runs after vanilla food sprites are extracted so the gold marker stays visible and outside their pixels. */
    @Inject(method = "extractFood", at = @At("TAIL"), require = 1)
    private void mergeclient$drawSaturationOverlay(GuiGraphicsExtractor context, Player player, int top, int right, CallbackInfo ci) {
        if (!mergeclient$saturationInjectionReported) {
            mergeclient$saturationInjectionReported = true;
            System.out.println("[MergeClient PvP] Saturation HUD render injection executing (" + MergeClientPvP.VERSION + ").");
        }
        if (!MergeClientPvP.enabled("hud.saturation", true)) return;
        float saturation = Math.max(0.0f, Math.min(20.0f, player.getFoodData().getSaturationLevel()));
        for (int i = 0; i < 10; i++) {
            int indicatorWidth = SaturationMeter.indicatorWidth(saturation, i);
            if (indicatorWidth <= 0) continue;
            int left = right - i * 8 - 9;
            int indicatorY = top + 9;
            context.fill(left + 1, indicatorY, left + 1 + indicatorWidth, indicatorY + 1, 0xFFFFD84A);
        }
    }

}
