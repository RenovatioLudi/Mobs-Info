package gtnhqol.mobsinfo.smoketest;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

/** NeoForge entry of MobsInfo's test driver ({@link MobsInfoSmoke}). */
@Mod(value = "mobsinfo_smoketest", dist = Dist.CLIENT)
public final class MobsInfoSmokeNeoForge {
    public MobsInfoSmokeNeoForge() {
        MobsInfoSmoke core = new MobsInfoSmoke();
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> core.tick());
    }
}
