package com.starskyxiii.cgbridgeprobe;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;

@Mod("cgbridgeprobe")
public final class ProbeMod {
    public ProbeMod() {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> Probe::register);
    }
}
