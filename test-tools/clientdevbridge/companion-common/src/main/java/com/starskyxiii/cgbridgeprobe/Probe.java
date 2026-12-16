package com.starskyxiii.cgbridgeprobe;

import org.cyclops.clientdevbridge.BridgeExtensions;
import org.cyclops.clientdevbridge.mcadapter.ClientThread;

public final class Probe {
    public static void initialize() {
        if (!Boolean.getBoolean("cgbridgeprobe.enabled")) return;
        BridgeExtensions.register(dispatcher -> {
            dispatcher.register("cgtest.observe", params -> ClientThread.submitAfterFrame(Observation::snapshot));
            dispatcher.register("cgtest.history", params -> ClientThread.submit(
                    () -> PublicationObservation.since(params.get("afterFrame").getAsLong())));
        });
    }
}
