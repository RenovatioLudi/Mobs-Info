package gtnhqol.mobsinfo.smoketest;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLEnvironment;

/** Forge entry of MobsInfo's test driver ({@link MobsInfoSmoke}). */
@Mod("mobsinfo_smoketest")
public final class MobsInfoSmokeForge {
    public MobsInfoSmokeForge() {
        if (FMLEnvironment.dist != Dist.CLIENT) return;
        MobsInfoSmoke core = new MobsInfoSmoke();
        MinecraftForge.EVENT_BUS.addListener((TickEvent.ClientTickEvent e) -> {
            if (e.phase == TickEvent.Phase.END) core.tick();
        });
    }
}
