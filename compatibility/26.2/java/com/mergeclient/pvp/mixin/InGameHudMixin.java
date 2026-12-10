package com.mergeclient.pvp.mixin;

import com.mergeclient.pvp.MergeClientPvP;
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
            float points = Math.max(0.0f, Math.min(2.0f, saturation - i * 2.0f));
            if (points <= 0.0f) continue;

            // AppleSkin-style saturation cue: a crisp gold outline around each
            // hunger icon covered by the player's current saturation reserve.
            int alpha = 0x70 + Math.round((points / 2.0f) * 0x70);
            int gold = (alpha << 24) | 0x00FFD34D;
            int left = right - i * 8 - 9;
            int iconTop = top;
            int iconRight = left + 9;
            int iconBottom = iconTop + 9;
            context.fill(left + 1, iconTop + 1, iconRight - 1, iconTop + 2, gold);
            context.fill(left + 1, iconBottom - 2, iconRight - 1, iconBottom - 1, gold);
            context.fill(left + 1, iconTop + 2, left + 2, iconBottom - 2, gold);
            context.fill(iconRight - 2, iconTop + 2, iconRight - 1, iconBottom - 2, gold);
        }
    }

}
