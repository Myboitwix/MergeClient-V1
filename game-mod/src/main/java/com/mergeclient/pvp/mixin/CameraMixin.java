package com.mergeclient.pvp.mixin;

import com.mergeclient.pvp.MergeClientPvP;
import net.minecraft.client.render.Camera;
import net.minecraft.entity.Entity;
import net.minecraft.world.BlockView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow protected abstract void setRotation(float yaw, float pitch);

    /** Applied right after vanilla sets the rotation, so the third person camera orbits with the new angles. */
    @Inject(method = "update", require = 0, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/Camera;setRotation(FF)V", shift = At.Shift.AFTER))
    private void mergeclient$freelook(BlockView area, Entity focused, boolean thirdPerson, boolean inverseView, float tickDelta, CallbackInfo ci) {
        if (MergeClientPvP.freelookActive()) setRotation(MergeClientPvP.freelookYaw(), MergeClientPvP.freelookPitch());
    }
}
