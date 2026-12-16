package com.starskyxiii.cgbridgeprobe;

import net.fabricmc.api.ClientModInitializer;

public final class ProbeClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        Probe.register();
    }
}
