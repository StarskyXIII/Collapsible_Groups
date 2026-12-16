package com.starskyxiii.cgbridgeprobe.mixin;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import com.starskyxiii.cgbridgeprobe.Observation;
import net.minecraft.client.renderer.GameRenderer;
@Mixin(GameRenderer.class)
public abstract class ObservationMixin {
 @Inject(method="render",at=@At("HEAD")) private void cg$begin(CallbackInfo c) { Observation.begin(); }
 @Inject(method="render",at=@At("TAIL")) private void cg$end(CallbackInfo c) { Observation.end(); }
}
