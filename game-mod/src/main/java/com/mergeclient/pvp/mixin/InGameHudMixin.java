package com.mergeclient.pvp.mixin;

import com.mergeclient.pvp.MergeClientPvP;
import com.mergeclient.pvp.PvPHud;
import com.mergeclient.pvp.SaturationMeter;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hides the vanilla effect icons while the MergeClient potion grid is shown. */
@Mixin(InGameHud.class)
public class InGameHudMixin {
    private static boolean mergeclient$saturationInjectionReported;

    @Inject(method = "renderStatusEffectOverlay", require = 0, at = @At("HEAD"), cancellable = true)
    private void mergeclient$hideVanillaEffects(CallbackInfo ci) {
        if (MergeClientPvP.enabled("hud.potions", true)) ci.cancel();
    }

    @Inject(method = "renderFood", at = @At("TAIL"), require = 1)
    private void mergeclient$drawSaturationOverlay(DrawContext context, PlayerEntity player, int top, int right, CallbackInfo ci) {
        if (!mergeclient$saturationInjectionReported) {
            mergeclient$saturationInjectionReported = true;
            System.out.println("[MergeClient PvP] Saturation HUD render injection executing (" + MergeClientPvP.VERSION + ").");
        }
        if (!MergeClientPvP.enabled("hud.saturation", true)) return;
        float saturation = Math.max(0.0f, Math.min(20.0f, player.getHungerManager().getSaturationLevel()));
        float predicted = saturation;
        // AppleSkin-style prediction: preview the saturation gained by the food currently
        // held in either hand. Reflection keeps this compatible with minor Yarn accessor changes.
        ItemStack foodStack = player.getMainHandStack();
        if (foodStack.get(DataComponentTypes.FOOD) == null) foodStack = player.getOffHandStack();
        var food = foodStack.get(DataComponentTypes.FOOD);
        if (food != null) {
            try {
                float nutrition = ((Number) food.getClass().getMethod("nutrition").invoke(food)).floatValue();
                boolean canAlwaysEat = false;
                try { canAlwaysEat = (boolean) food.getClass().getMethod("canAlwaysEat").invoke(food); }
                catch (NoSuchMethodException ignored) { /* Older component mappings do not expose this accessor. */ }
                if (player.getHungerManager().getFoodLevel() < 20 || canAlwaysEat) {
                float modifier;
                try { modifier = ((Number) food.getClass().getMethod("saturation").invoke(food)).floatValue(); }
                catch (NoSuchMethodException missing) {
                    modifier = ((Number) food.getClass().getMethod("saturationModifier").invoke(food)).floatValue();
                }
                predicted = SaturationMeter.predictSaturation(saturation, player.getHungerManager().getFoodLevel(),
                        Math.round(nutrition), modifier, canAlwaysEat);
                }
            } catch (ReflectiveOperationException ignored) {
                // If an accessor differs on a target version, retain the live saturation overlay.
            }
        }
        for (int i = 0; i < 10; i++) {
            int currentWidth = SaturationMeter.indicatorWidth(saturation, i);
            int predictedWidth = SaturationMeter.indicatorWidth(predicted, i);
            int width = predictedWidth;
            int left = right - i * 8 - 9;
            for (int y = 0; y < 7; y++) {
                for (int x = 0; x < 7; x++) {
                    if (!SaturationMeter.isFoodPixel(x, y, width)) continue;
                    int pixelColor = SaturationMeter.isOutlinePixel(x, y, width)
                            ? 0xD8E9B84B : 0x52D8A83A;
                    if (SaturationMeter.isFoodPixel(x, y, currentWidth)) pixelColor = 0xD8E9B84B;
                    context.fill(left + 1 + x, top + 1 + y, left + 2 + x, top + 2 + y, pixelColor);
                }
            }
        }
    }

}
