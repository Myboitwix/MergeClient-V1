package com.mergeclient.pvp.mixin;

import com.mergeclient.pvp.MergeClientPvP;
import net.minecraft.client.render.LightmapTextureManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Marks the light map rebuild, the only place where full bright overrides the brightness option. */
@Mixin(LightmapTextureManager.class)
public class LightmapMixin {
    @Inject(method = "update", require = 0, at = @At("HEAD"))
    private void mergeclient$begin(float delta, CallbackInfo ci) { MergeClientPvP.buildingLightmap = true; }

    @Inject(method = "update", require = 0, at = @At("RETURN"))
    private void mergeclient$end(float delta, CallbackInfo ci) { MergeClientPvP.buildingLightmap = false; }
}
