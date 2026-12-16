package com.starskyxiii.cgbridgeprobe;

import net.fabricmc.api.ClientModInitializer;

public final class FabricProbe implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        Probe.initialize();
    }
}
