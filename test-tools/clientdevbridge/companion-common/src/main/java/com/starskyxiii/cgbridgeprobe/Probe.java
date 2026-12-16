package com.starskyxiii.cgbridgeprobe;

import org.cyclops.clientdevbridge.BridgeExtensions;
import org.cyclops.clientdevbridge.mcadapter.ClientThread;

public final class Probe {
    static void register() {
        if (!Boolean.getBoolean("cgbridgeprobe.enabled") || !Boolean.getBoolean("clientdevbridge.enabled")) {
            return;
        }
        BridgeExtensions.register(dispatcher -> {
            dispatcher.register("cgtest.observe", params -> ClientThread.submit(Observation::snapshot));
            dispatcher.register("cgtest.history", params ->
                    ClientThread.submit(() -> PublicationObservation.since(params.get("afterFrame").getAsLong())));
        });
    }
}
