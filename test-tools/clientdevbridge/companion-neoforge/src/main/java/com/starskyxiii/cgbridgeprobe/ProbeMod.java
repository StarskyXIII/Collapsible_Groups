package com.starskyxiii.cgbridgeprobe;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
@Mod(value = "cgbridgeprobe", dist = Dist.CLIENT)
public final class ProbeMod {
    public ProbeMod() {
        Probe.register();
    }
}
