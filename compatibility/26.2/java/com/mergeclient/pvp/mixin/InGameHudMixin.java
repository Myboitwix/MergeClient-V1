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
    @Inject(method = "extractEffects", at = @At("HEAD"), cancellable = true)
    private void mergeclient$hideVanillaEffects(GuiGraphicsExtractor context, DeltaTracker deltaTracker, CallbackInfo ci) {
        if (MergeClientPvP.enabled("hud.potions", true)) ci.cancel();
    }

    /** AppleSkin-style saturation tint, clipped to the vanilla hunger-icon interior. */
    @Inject(method = "extractFood", at = @At("TAIL"))
    private void mergeclient$drawSaturationOverlay(GuiGraphicsExtractor context, Player player, int top, int right, CallbackInfo ci) {
        if (!MergeClientPvP.enabled("hud.saturation", true)) return;
        float saturation = Math.max(0.0f, Math.min(20.0f, player.getFoodData().getSaturationLevel()));
        for (int i = 0; i < 10; i++) {
            float points = Math.max(0.0f, Math.min(2.0f, saturation - i * 2.0f));
            int indicatorWidth = Math.round(points * 3.5f);
            if (indicatorWidth <= 0) continue;
            int left = right - i * 8 - 9;
            int bottom = top + 8;
            context.fill(left + 1, bottom - 1, left + 1 + indicatorWidth, bottom, 0xD9FFD34D);
        }
    }

}
