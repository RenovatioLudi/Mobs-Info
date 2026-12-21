package gtnhqol.mobsinfo.smoketest;

import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.runtime.IJeiRuntime;
//#if >=26.1.2
import net.minecraft.resources.Identifier;
//#else
import net.minecraft.resources.ResourceLocation;
//#endif

/** Test driver only: gives the driver JEI's runtime, to set the item list's search text. */
@JeiPlugin
public final class SmokeJei implements IModPlugin {
    static volatile IJeiRuntime runtime;

    @Override
    //#if >=26.1.2
    public Identifier getPluginUid() {
    //#else
    public ResourceLocation getPluginUid() {
    //#endif
        return gtnhqol.mobsinfo.MobsInfo.id("smoke_probe");
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime r) {
        runtime = r;
    }

    @Override
    public void onRuntimeUnavailable() {
        runtime = null;
    }
}
