package com.starskyxiii.cgbridgeprobe.mixin;

import com.starskyxiii.cgbridgeprobe.Observation;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class ObservationRenderMixin {
    @Inject(method = "extract", at = @At("HEAD"))
    private void cgbridgeprobe$resetVisualObservations(DeltaTracker delta, boolean renderLevel, CallbackInfo info) {
        Observation.begin();
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void cgbridgeprobe$recordVisualObservations(DeltaTracker delta, boolean renderLevel, CallbackInfo info) {
        Observation.end();
    }
}
