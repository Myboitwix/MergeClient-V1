package com.mergeclient.pvp.mixin;

import com.mergeclient.pvp.MergeClientPvP;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.state.LightmapRenderState;
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LightmapRenderStateExtractor.class)
public class LightmapExtractorMixin {
    @Inject(method = "extract", at = @At("TAIL"))
    private void mergeclient$applyFullbright(LightmapRenderState state, float tickDelta, CallbackInfo ci) {
        if (Minecraft.getInstance().level != null && MergeClientPvP.enabled("visual.fullbright", false)) {
            state.brightness = 16.0F;
        }
    }
}
