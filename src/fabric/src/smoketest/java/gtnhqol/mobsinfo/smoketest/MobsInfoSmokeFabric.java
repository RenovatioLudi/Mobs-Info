package gtnhqol.mobsinfo.smoketest;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

/** Fabric entry of MobsInfo's test driver ({@link MobsInfoSmoke}). */
public final class MobsInfoSmokeFabric implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        MobsInfoSmoke core = new MobsInfoSmoke();
        ClientTickEvents.END_CLIENT_TICK.register(mc -> core.tick());
    }
}
